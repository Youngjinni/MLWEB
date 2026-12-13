package com.ml_app.paymentservice.service;

import com.ml_app.commonmodule.entity.PaymentEntity;
import com.ml_app.commonmodule.entity.UserEntity;
import com.ml_app.commonmodule.repository.PaymentRepository;
import com.ml_app.commonmodule.repository.UserRepository;
import com.ml_app.paymentservice.client.TossPaymentClient;
import com.ml_app.paymentservice.dto.TossBillingKeyResponse;
import com.ml_app.paymentservice.dto.TossPaymentResponse;
import com.ml_app.paymentservice.exception.PaymentGatewayException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 토스 빌링키 발급과 구독 결제·취소 처리 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository   paymentRepository;
    private final UserRepository      userRepository;
    private final TossPaymentClient   tossClient;
    private final TransactionTemplate transactionTemplate;

    @Value("${subscription.amount}")
    private Long subscriptionAmount;

    /**
     * Toss 빌링키 발급 + 첫 달 결제 처리
     * 프론트에서 카드 등록 완료 후 authKey, customerKey를 서버로 전달
     * 메서드 전체를 한 트랜잭션으로 묶지 않음: 결제 실패로 예외가 나도 빌링키·실패 기록이 롤백되지 않게 단계마다 따로 저장
     */
    public void issueBillingKeyAndCharge(Long userId, String authKey, String customerKey) {
        // 0. 이미 구독 중이면 빌링키를 새로 발급하지 않음 (중복 구독·중복 결제 방지)
        UserEntity user = userRepository.findById(userId)
            .orElseThrow(() -> new IllegalStateException("사용자를 찾을 수 없습니다."));
        if (Integer.valueOf(1).equals(user.getSubscYn()))
            throw new IllegalStateException("이미 구독 중입니다.");

        // 1. 빌링키 발급
        TossBillingKeyResponse billingRes;
        try {
            billingRes = tossClient.issueBillingKey(authKey, customerKey);
        } catch (RestClientException e) {
            log.error("빌링키 발급 실패 - userId: {}, error: {}", userId, e.getMessage());
            throw new PaymentGatewayException("카드 등록에 실패했습니다. 잠시 후 다시 시도해 주세요.", e);
        }
        if (billingRes == null || billingRes.getBillingKey() == null) {
            log.error("빌링키 발급 응답이 비어 있음 - userId: {}", userId);
            throw new PaymentGatewayException("카드 등록에 실패했습니다. 잠시 후 다시 시도해 주세요.", null);
        }
        String billingKey = billingRes.getBillingKey();

        // 2. 빌링키 저장 (STATUS = 'BILLING_KEY')
        PaymentEntity billingKeyRecord = PaymentEntity.builder()
            .payId(System.currentTimeMillis())
            .userId(userId)
            .paymentKey(billingKey)
            .orderName("카드 등록 - " + billingRes.getCardCompany())
            .amount(0L)
            .method(billingRes.getMethod())
            .status("BILLING_KEY")
            .build();
        paymentRepository.save(billingKeyRecord);

        // 3. 첫 달 즉시 결제
        chargeUser(userId, billingKey, customerKey);
    }

    /**
     * 실제 결제 실행 (빌링키 필요)
     * 스케줄러와 첫 달 결제에서 공통으로 사용
     * 토스 요청은 트랜잭션 밖에서 하고, 성공 기록·구독 활성화만 한 트랜잭션으로 묶음
     */
    public void chargeUser(Long userId, String billingKey, String customerKey) {
        String orderId = "ML-SUB-" + userId + "-" + System.currentTimeMillis();

        // 1. 토스 결제 요청. 실패하면 실패 기록·구독 해제를 저장한 뒤 예외 (예외로 롤백되지 않음)
        TossPaymentResponse payRes;
        try {
            payRes = tossClient.chargeWithBillingKey(billingKey, customerKey, orderId, subscriptionAmount);
        } catch (RuntimeException e) {
            log.error("결제 실패 - userId: {}, error: {}", userId, e.getMessage());
            recordFailure(userId, "FAILED", "FAILED");
            throw new PaymentGatewayException("결제 처리 중 오류가 발생했습니다.", e);
        }
        if (payRes == null || payRes.getPaymentKey() == null) {
            log.error("결제 응답이 비어 있음 - 토스에서 결제 여부 확인 필요. userId: {}, orderId: {}", userId, orderId);
            recordFailure(userId, "FAILED", "FAILED");
            throw new PaymentGatewayException("결제 처리 중 오류가 발생했습니다.", null);
        }

        // 2. 결제 성공 기록 + 구독 활성화
        try {
            transactionTemplate.executeWithoutResult(status -> {
                LocalDateTime now      = LocalDateTime.now();
                LocalDateTime expireDt = now.plusMonths(1);

                PaymentEntity record = PaymentEntity.builder()
                    .payId(System.currentTimeMillis() + 1)
                    .userId(userId)
                    .paymentKey(payRes.getPaymentKey())
                    .orderName(payRes.getOrderName())
                    .amount(payRes.getTotalAmount())
                    .method(payRes.getMethod())
                    .status("DONE")
                    .paidDt(now)
                    .expireDt(expireDt)
                    .build();
                paymentRepository.save(record);

                UserEntity user = userRepository.findById(userId)
                    .orElseThrow(() -> new RuntimeException("사용자를 찾을 수 없습니다."));
                user.updateSubscription(true);
                userRepository.save(user);
            });
        } catch (RuntimeException e) {
            // 돈은 이미 빠졌으므로 FAILED로 끝내지 않고 토스 결제를 취소함
            log.error("결제 후 DB 저장 실패 - userId: {}, paymentKey: {}, error: {}", userId, payRes.getPaymentKey(), e.getMessage());
            cancelAfterDbFailure(userId, payRes.getPaymentKey(), orderId);
            throw new RuntimeException("결제 처리 중 오류가 발생했습니다.", e);
        }

        log.info("결제 성공 - userId: {}, paymentKey: {}", userId, payRes.getPaymentKey());
    }

    /** 결제 승인 뒤 DB 저장이 실패했을 때: 토스 결제 취소 → 가능하면 취소 기록·구독 해제 */
    private void cancelAfterDbFailure(Long userId, String paymentKey, String orderId) {
        try {
            // 멱등키로 orderId를 써서 재시도해도 한 번만 취소됨
            tossClient.cancelPayment(paymentKey, "결제 기록 저장 실패로 자동 취소", orderId + "-cancel");
        } catch (RuntimeException ce) {
            log.error("결제 자동 취소 실패 - 수동 환불 필요. userId: {}, paymentKey: {}, error: {}", userId, paymentKey, ce.getMessage());
            return;
        }
        log.warn("결제 자동 취소 완료 - userId: {}, paymentKey: {}", userId, paymentKey);
        recordFailure(userId, paymentKey, "CANCELLED");
    }

    /** 실패·취소 기록과 구독 해제를 한 트랜잭션으로 저장. DB 오류는 로그만 남기고 원래 오류를 그대로 알리게 함 */
    private void recordFailure(Long userId, String paymentKey, String status) {
        try {
            transactionTemplate.executeWithoutResult(tx -> {
                PaymentEntity failRecord = PaymentEntity.builder()
                    .payId(System.currentTimeMillis() + 2)
                    .userId(userId)
                    .paymentKey(paymentKey)
                    .orderName("MLWeb Pro 구독")
                    .amount(subscriptionAmount)
                    .status(status)
                    .build();
                paymentRepository.save(failRecord);

                // 결제 실패 시 구독 비활성화
                userRepository.findById(userId).ifPresent(user -> {
                    user.updateSubscription(false);
                    userRepository.save(user);
                });
            });
        } catch (RuntimeException e) {
            log.error("결제 {} 기록 저장 실패 - userId: {}, error: {}", status, userId, e.getMessage());
        }
    }

    /** 구독 취소: 구독 상태 비활성화 + 빌링키 레코드를 모두 CANCELLED로 변경 */
    @Transactional
    public void cancelSubscription(Long userId) {
        UserEntity user = userRepository.findById(userId)
            .orElseThrow(() -> new IllegalStateException("사용자를 찾을 수 없습니다."));
        if (!Integer.valueOf(1).equals(user.getSubscYn()))
            throw new IllegalStateException("구독 중이 아닙니다.");
        user.updateSubscription(false);
        userRepository.save(user);
        // 예전 버그로 빌링키 행이 여러 개 남은 사용자도 있어 최신 1건만이 아니라 전부 바꿈
        paymentRepository.findByUserIdAndStatusOrderByCrtrDtDesc(userId, "BILLING_KEY").forEach(key -> {
            key.updateStatus("CANCELLED");
            paymentRepository.save(key);
        });
        log.info("구독 취소 - userId: {}", userId);
    }

    /** 결제 이력 조회 */
    @Transactional(readOnly = true)
    public List<PaymentEntity> getPaymentHistory(Long userId) {
        return paymentRepository.findByUserIdOrderByCrtrDtDesc(userId);
    }

    /**
     * 월 1일 자동결제 대상 유저 처리 (BillingScheduler에서 호출)
     * @return 결제를 시도했으면 true, 활성 빌링키가 없어 건너뛰었으면 false
     */
    public boolean processMonthlyBilling(UserEntity user) {
        Long userId = user.getUserId();
        String customerKey = "ml-" + userId; // 프론트(Payment.js)와 같은 규칙

        Optional<PaymentEntity> billingKeyRecord = paymentRepository.findActiveBillingKey(userId);
        if (billingKeyRecord.isEmpty()) return false;
        chargeUser(userId, billingKeyRecord.get().getPaymentKey(), customerKey);
        return true;
    }
}
