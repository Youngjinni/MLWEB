package com.ml_app.commonmodule.entity;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/** 커뮤니티 게시글 (ML_COMM_POST) */
@Entity
@Table(name = "ML_COMM_POST")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class PostEntity {

    @Id
    @Column(name = "POST_ID")
    private Long postId; // 게시글 고유 ID

    @Column(name = "USER_ID", nullable = false)
    private Long userId; // 작성자 ID

    @Builder.Default
    @Column(name = "POST_NM")
    private String postNm = "제목 없음";

    @Builder.Default
    @Column(name = "LIKE_CNT")
    private Long likeCnt = 0L;

    @CreatedDate
    @Column(name = "CRTR_DT", updatable = false)
    private LocalDateTime crtrDt = LocalDateTime.now();

    @Lob // 긴 URL이나 인코딩된 이미지 데이터를 담으려고 CLOB으로 매핑
    @Column(name = "IMG_URL")
    private String imgUrl;

    @Builder.Default
    @Column(name = "CONT")
    private String cont = "내용 없음";

    @Builder.Default
    @Column(name = "VIEW_CNT")
    private Long viewCnt = 0L;

    // --- 비즈니스 로직 ---

    /** 조회수 증가 */
    public void incrementViewCount() {
        this.viewCnt++;
    }

    /** 좋아요 수 증감 (0 아래로 내려가지 않음) */
    public void updateLikeCount(boolean isPlus) {
        long current = this.likeCnt == null ? 0L : this.likeCnt; // DB 값이 NULL이어도 0으로 처리
        this.likeCnt = isPlus ? current + 1 : Math.max(0, current - 1);
    }

    /** 좋아요 수를 ML_COMM_POST_LIKE 기록 수로 맞춤 */
    public void syncLikeCount(long count) {
        this.likeCnt = count;
    }

    /** 게시글 수정 */
    public void updatePost(String title, String content, String imgUrl) {
        this.postNm = title;
        this.cont = content;
        this.imgUrl = imgUrl;
    }
}