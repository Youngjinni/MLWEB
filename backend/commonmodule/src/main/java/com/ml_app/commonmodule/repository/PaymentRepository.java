package com.ml_app.commonmodule.repository;

import com.ml_app.commonmodule.entity.PaymentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<PaymentEntity, Long> {

    /** 사용자의 최신 빌링키 행 1건 (STATUS='BILLING_KEY'). 빌링키 행이 여러 개여도 오류 없이 가장 최근 것만 돌려줌 */
    default Optional<PaymentEntity> findActiveBillingKey(Long userId) {
        return findFirstByUserIdAndStatusOrderByCrtrDtDescPayIdDesc(userId, "BILLING_KEY");
    }

    Optional<PaymentEntity> findFirstByUserIdAndStatusOrderByCrtrDtDescPayIdDesc(Long userId, String status);

    List<PaymentEntity> findByUserIdAndStatusOrderByCrtrDtDesc(Long userId, String status);

    List<PaymentEntity> findByUserIdOrderByCrtrDtDesc(Long userId);
}
