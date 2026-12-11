package com.ml_app.communityservice.service;

import com.ml_app.commonmodule.entity.PostEntity;
import com.ml_app.commonmodule.entity.CommentEntity;
import com.ml_app.commonmodule.entity.PostLikeEntity;
import com.ml_app.commonmodule.repository.PostRepository;
import com.ml_app.commonmodule.repository.CommentRepository;
import com.ml_app.commonmodule.repository.PostLikeRepository;
import com.ml_app.communityservice.dto.PostDto;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PostService {

    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final PostLikeRepository postLikeRepository;

    @Transactional
    public PostEntity createPost(PostDto postDto, Long currentUserId) {
        // 엔티티의 @Builder를 활용합니다.
        // @Builder.Default 덕분에 viewCnt, likeCnt 등은 선언하지 않아도 0L로 들어갑니다.
        PostEntity post = PostEntity.builder()
                .postId(System.currentTimeMillis()) // @GeneratedValue가 없으므로 임시 ID 생성 (추후 시퀀스 권장)
                .userId(currentUserId)              // 필수값인 작성자 ID 설정
                .postNm(postDto.getPostNm())
                .cont(postDto.getCont())
                .imgUrl(postDto.getImgUrl())
                .build();

        return postRepository.save(post);
    }
    // 좋아요 토글: 한 계정당 한 번만 +1, 다시 누르면 취소(-1)
    // 누가 눌렀는지는 ML_COMM_POST_LIKE(USER_ID, POST_ID 복합키)에 기록
    @Transactional
    public Map<String, Object> togglePostLike(Long postId, Long userId) {
        // 게시글 행을 잠가 같은 글에 동시에 들어온 요청이 순서대로 처리되게 함
        PostEntity post = postRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new RuntimeException("게시글을 찾을 수 없습니다."));

        PostLikeEntity like = postLikeRepository.findByUserIdAndPostId(userId, postId).orElse(null);
        boolean liked;
        if (like == null) {
            postLikeRepository.save(PostLikeEntity.builder().userId(userId).postId(postId).build());
            liked = true;
        } else {
            liked = !Integer.valueOf(1).equals(like.getLikeYn());
            like.toggleLike(liked);
        }
        // +1/-1 대신 기록 수로 다시 세어, 예전 버그로 부풀려진 개수도 실제 값으로 맞춤
        postLikeRepository.flush();
        post.syncLikeCount(postLikeRepository.countByPostIdAndLikeYn(postId, 1));

        return Map.of("likeCnt", post.getLikeCnt(), "liked", liked);
    }

    // 현재 사용자가 이 글에 좋아요를 누른 상태인지
    public boolean isPostLiked(Long postId, Long userId) {
        return postLikeRepository.findByUserIdAndPostId(userId, postId)
                .map(like -> Integer.valueOf(1).equals(like.getLikeYn()))
                .orElse(false);
    }

    /**
     * 댓글 저장
     */
    @Transactional
    public CommentEntity addComment(Long postId, Long userId, String content) {
        CommentEntity comment = CommentEntity.builder()
                .cmetId(System.currentTimeMillis()) // 임시 ID
                .postId(postId)
                .userId(userId)
                .cont(content)
                .likeCnt(0L)
                .build();

        return commentRepository.save(comment);
    }

    /**
     * 특정 게시글의 모든 댓글 조회
     */
    public List<CommentEntity> getComments(Long postId) {
        return commentRepository.findByPostIdOrderByCrtrDtAsc(postId);
    }
}
