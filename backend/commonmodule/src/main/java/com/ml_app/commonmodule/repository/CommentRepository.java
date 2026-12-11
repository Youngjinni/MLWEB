package com.ml_app.commonmodule.repository;

import com.ml_app.commonmodule.entity.CommentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CommentRepository extends JpaRepository<CommentEntity, Long> {

    List<CommentEntity> findByPostIdOrderByCrtrDtAsc(Long postId);

    List<CommentEntity> findByUserIdOrderByCrtrDtDesc(Long userId);

    long countByPostId(Long postId);
}