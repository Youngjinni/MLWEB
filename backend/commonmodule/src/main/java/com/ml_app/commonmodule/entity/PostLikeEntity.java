package com.ml_app.commonmodule.entity;

import jakarta.persistence.*;
import lombok.*;
import java.io.Serializable;

/** 게시글 좋아요 기록 (사용자·게시글 복합키). 계정당 한 행에 토글 상태를 저장함 */
@Entity
@Table(name = "ML_COMM_POST_LIKE")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@IdClass(PostLikeEntity.PostLikeId.class)
public class PostLikeEntity {

    @Id
    @Column(name = "USER_ID")
    private Long userId;

    @Id
    @Column(name = "POST_ID")
    private Long postId;

    @Builder.Default
    @Column(name = "LIKE_YN")
    private Integer likeYn = 1; // 1: 좋아요, 0: 취소

    // 복합키 식별자 클래스
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PostLikeId implements Serializable {
        private Long userId;
        private Long postId;
    }

    public void toggleLike(boolean status) {
        this.likeYn = status ? 1 : 0;
    }
}