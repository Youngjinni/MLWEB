package com.ml_app.paymentservice.client;

import com.ml_app.paymentservice.dto.TossBillingKeyResponse;
import com.ml_app.paymentservice.dto.TossPaymentResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Toss Payments REST API 클라이언트.
 * Authorization: Basic Base64({secretKey}:)
 */
@Component
@RequiredArgsConstructor
public class TossPaymentClient {

    @Value("${toss.secret-key}")
    private String secretKey;

    @Value("${toss.api-url}")
    private String apiUrl;

    @Value("${subscription.amount}")
    private Long amount;

    @Value("${subscription.order-name}")
    private String orderName;

    private final RestTemplate restTemplate = new RestTemplate();

    private HttpHeaders authHeaders() {
        String encoded = Base64.getEncoder()
            .encodeToString((secretKey + ":").getBytes(StandardCharsets.UTF_8));
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Basic " + encoded);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    /**
     * 빌링키 발급
     * authKey + customerKey → billingKey (카드 재입력 없이 결제 가능)
     */
    public TossBillingKeyResponse issueBillingKey(String authKey, String customerKey) {
        Map<String, String> body = new HashMap<>();
        body.put("authKey", authKey);
        body.put("customerKey", customerKey);

        ResponseEntity<TossBillingKeyResponse> response = restTemplate.exchange(
            apiUrl + "/billing/authorizations/issue",
            HttpMethod.POST,
            new HttpEntity<>(body, authHeaders()),
            TossBillingKeyResponse.class
        );
        return response.getBody();
    }

    /**
     * 빌링키로 결제 실행
     * 첫 달 결제와 월 1일 스케줄러에서 사용 (카드 재입력·로그인 불필요)
     */
    public TossPaymentResponse chargeWithBillingKey(String billingKey, String customerKey,
                                                     String orderId, Long chargeAmount) {
        Map<String, Object> body = new HashMap<>();
        body.put("customerKey", customerKey);
        body.put("amount",      chargeAmount != null ? chargeAmount : amount);
        body.put("orderId",     orderId);
        body.put("orderName",   orderName);

        ResponseEntity<TossPaymentResponse> response = restTemplate.exchange(
            apiUrl + "/billing/" + billingKey,
            HttpMethod.POST,
            new HttpEntity<>(body, authHeaders()),
            TossPaymentResponse.class
        );
        return response.getBody();
    }

    /**
     * 결제 취소 (전액). 결제 승인 뒤 DB 저장이 실패했을 때 환불용
     * Idempotency-Key 헤더를 넣어 같은 요청을 다시 보내도 한 번만 취소됨
     */
    public void cancelPayment(String paymentKey, String cancelReason, String idempotencyKey) {
        Map<String, String> body = new HashMap<>();
        body.put("cancelReason", cancelReason);

        HttpHeaders headers = authHeaders();
        headers.set("Idempotency-Key", idempotencyKey);

        restTemplate.exchange(
            apiUrl + "/payments/" + paymentKey + "/cancel",
            HttpMethod.POST,
            new HttpEntity<>(body, headers),
            String.class
        );
    }
}
