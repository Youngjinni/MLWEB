package com.ml_app.commonmodule.repository;

import com.ml_app.commonmodule.entity.PostLikeEntity;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

@Repository
public interface PostLikeRepository extends JpaRepository<PostLikeEntity, PostLikeEntity.PostLikeId> {
    Optional<PostLikeEntity> findByUserIdAndPostId(Long userId, Long postId);

    // 좋아요 수 재계산용 (likeYn=1로 호출)
    long countByPostIdAndLikeYn(Long postId, Integer likeYn);
}
