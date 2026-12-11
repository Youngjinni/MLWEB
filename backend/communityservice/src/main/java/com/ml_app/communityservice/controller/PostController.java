package com.ml_app.communityservice.controller;

import com.ml_app.commonmodule.entity.CommentEntity;
import com.ml_app.commonmodule.entity.PostEntity;
import com.ml_app.commonmodule.repository.PostRepository;
import com.ml_app.commonmodule.util.JwtUtil;
import com.ml_app.communityservice.dto.PostDto;
import com.ml_app.communityservice.service.PostService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 게시판 API (글·댓글·좋아요). 글·댓글 조회는 인증 없이, 쓰기와 내 좋아요 조회는 Authorization 헤더의 JWT로 사용자 확인 */
@RestController
@RequestMapping("/api/community")
@RequiredArgsConstructor
public class PostController {

    private final PostRepository postRepository;
    private final PostService postService;

    // JwtUtil을 Bean으로 공유하지 않고 직접 생성 (서비스 간 의존성을 줄이려고)
    @Value("${jwt.secret}")
    private String jwtSecret;

    private JwtUtil jwtUtil() {
        return new JwtUtil(jwtSecret);
    }

    // 1. 목록 조회 (인증 불필요)
    @GetMapping("/posts")
    public List<PostEntity> getPosts() {
        return postRepository.findAllByOrderByCrtrDtDesc(Pageable.ofSize(20)).getContent();
    }

    // 2. 상세 조회 (인증 불필요)
    @GetMapping("/posts/{id}")
    public ResponseEntity<PostEntity> getPostById(@PathVariable("id") Long id) {
        return postRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // 3. 좋아요 클릭 (인증 필요): 처음 누르면 좋아요, 다시 누르면 취소
    @PostMapping("/posts/{id}/like")
    public ResponseEntity<Map<String, Object>> likePost(
            @PathVariable("id") Long id,
            @RequestHeader("Authorization") String authHeader) {
        Long userId = jwtUtil().getUserIdFromHeader(authHeader);
        return ResponseEntity.ok(postService.togglePostLike(id, userId));
    }

    // 3-1. 내 좋아요 여부 조회 (인증 필요)
    @GetMapping("/posts/{id}/like")
    public ResponseEntity<Map<String, Boolean>> getLikeStatus(
            @PathVariable("id") Long id,
            @RequestHeader("Authorization") String authHeader) {
        Long userId = jwtUtil().getUserIdFromHeader(authHeader);
        return ResponseEntity.ok(Map.of("liked", postService.isPostLiked(id, userId)));
    }

    // 4. 댓글 목록 조회 (인증 불필요)
    @GetMapping("/posts/{id}/comments")
    public ResponseEntity<List<CommentEntity>> getComments(@PathVariable("id") Long id) {
        return ResponseEntity.ok(postService.getComments(id));
    }

    // 5. 댓글 등록 (인증 필요, userId는 JWT에서 꺼냄)
    @PostMapping("/posts/{id}/comments")
    public ResponseEntity<CommentEntity> addComment(
            @PathVariable("id") Long id,
            @RequestHeader("Authorization") String authHeader,
            @RequestBody Map<String, String> request) {
        Long userId = jwtUtil().getUserIdFromHeader(authHeader);
        String content = request.get("cont");
        return ResponseEntity.ok(postService.addComment(id, userId, content));
    }

    // 6. 게시글 등록 (인증 필요, userId는 JWT에서 꺼냄)
    @PostMapping("/posts")
    public ResponseEntity<PostEntity> savePost(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody PostDto postDto) {
        Long userId = jwtUtil().getUserIdFromHeader(authHeader);
        PostEntity savedPost = postService.createPost(postDto, userId);
        return ResponseEntity.ok(savedPost);
    }
}
