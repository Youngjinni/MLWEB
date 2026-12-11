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

    Page<PostEntity> findAllByOrderByCrtrDtDesc(Pageable pageable);

    List<PostEntity> findByUserIdOrderByCrtrDtDesc(Long userId);

    Page<PostEntity> findByPostNmContaining(String keyword, Pageable pageable);

    /** 좋아요 처리용. 행을 잠가(SELECT ... FOR UPDATE) 같은 글의 동시 요청을 하나씩 처리함 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PostEntity p where p.postId = :postId")
    Optional<PostEntity> findByIdForUpdate(@Param("postId") Long postId);
}