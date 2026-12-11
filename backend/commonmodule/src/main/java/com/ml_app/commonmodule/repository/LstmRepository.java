package com.ml_app.commonmodule.repository;

import com.ml_app.commonmodule.entity.LstmEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LstmRepository extends JpaRepository<LstmEntity, Long> {

    List<LstmEntity> findByUserIdOrderByCrtrDtDesc(Long userId);
}