package com.ml_app.commonmodule.repository;

import com.ml_app.commonmodule.entity.PostEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PostRepository extends JpaRepository<PostEntity, Long> {

    // 1. 최신순으로 게시글 목록 가져오기 (페이징 처리)
    Page<PostEntity> findAllByOrderByCrtrDtDesc(Pageable pageable);

    // 2. 특정 유저가 쓴 글 모아보기
    List<PostEntity> findByUserIdOrderByCrtrDtDesc(Long userId);

    // 3. 제목으로 검색하기
    Page<PostEntity> findByPostNmContaining(String keyword, Pageable pageable);

    // 4. 좋아요 처리용: 게시글 행을 잠가 같은 글의 좋아요 요청을 한 번에 하나씩 처리
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PostEntity p where p.postId = :postId")
    Optional<PostEntity> findByIdForUpdate(@Param("postId") Long postId);
}