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
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
public class PostService {

    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final PostLikeRepository postLikeRepository;

    /** 게시글 저장 */
    @Transactional
    public PostEntity createPost(PostDto postDto, Long currentUserId) {
        PostEntity post = PostEntity.builder()
                .postId(System.currentTimeMillis()) // 임시 PK. 같은 밀리초에 요청이 겹치면 중복 가능해 SEQUENCE 등으로 교체 필요
                .userId(currentUserId)
                .postNm(postDto.getPostNm())
                .cont(postDto.getCont())
                .imgUrl(postDto.getImgUrl())
                .build();

        return postRepository.save(post);
    }
    /** 좋아요 토글. 계정당 1회만 반영되고 다시 누르면 취소됨. 누른 기록은 ML_COMM_POST_LIKE에 남김 */
    @Transactional
    public Map<String, Object> togglePostLike(Long postId, Long userId) {
        // 게시글 행을 잠가 같은 글의 동시 요청을 한 번에 하나씩 처리함
        PostEntity post = postRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new NoSuchElementException("게시글을 찾을 수 없습니다.")); // 404

        PostLikeEntity like = postLikeRepository.findByUserIdAndPostId(userId, postId).orElse(null);
        boolean liked;
        if (like == null) {
            postLikeRepository.save(PostLikeEntity.builder().userId(userId).postId(postId).build());
            liked = true;
        } else {
            liked = !Integer.valueOf(1).equals(like.getLikeYn());
            like.toggleLike(liked);
        }
        // +1/-1 대신 기록 수로 다시 셈 (예전 버그로 부풀려진 값도 바로잡힘). flush는 방금 바꾼 기록까지 세기 위함
        postLikeRepository.flush();
        post.syncLikeCount(postLikeRepository.countByPostIdAndLikeYn(postId, 1));

        return Map.of("likeCnt", post.getLikeCnt(), "liked", liked);
    }

    /** 현재 사용자의 좋아요 여부 */
    public boolean isPostLiked(Long postId, Long userId) {
        return postLikeRepository.findByUserIdAndPostId(userId, postId)
                .map(like -> Integer.valueOf(1).equals(like.getLikeYn()))
                .orElse(false);
    }

    /** 댓글 저장 */
    @Transactional
    public CommentEntity addComment(Long postId, Long userId, String content) {
        CommentEntity comment = CommentEntity.builder()
                .cmetId(System.currentTimeMillis()) // 임시 PK (createPost와 같은 방식)
                .postId(postId)
                .userId(userId)
                .cont(content)
                .likeCnt(0L)
                .build();

        return commentRepository.save(comment);
    }

    /** 게시글의 댓글을 작성순으로 조회 */
    public List<CommentEntity> getComments(Long postId) {
        return commentRepository.findByPostIdOrderByCrtrDtAsc(postId);
    }
}
