package com.ml_app.commonmodule.repository;

import com.ml_app.commonmodule.entity.PayHistoryEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PayHistoryRepository extends JpaRepository<PayHistoryEntity, Long> {

    List<PayHistoryEntity> findByUserIdOrderByPaidDtDesc(Long userId);

    Optional<PayHistoryEntity> findByPaymentKey(String paymentKey);

    boolean existsByUserIdAndStatus(Long userId, String status);
}