package com.ml_app.commonmodule.repository;

import com.ml_app.commonmodule.entity.CommentLikeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CommentLikeRepository extends JpaRepository<CommentLikeEntity, CommentLikeEntity.CommentLikeId> {
    Optional<CommentLikeEntity> findByUserIdAndCmetId(Long userId, Long cmetId);
}
