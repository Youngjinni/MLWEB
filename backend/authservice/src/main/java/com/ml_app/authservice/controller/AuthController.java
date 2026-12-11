package com.ml_app.authservice.controller;

import com.ml_app.authservice.dto.LoginRequest;
import com.ml_app.authservice.dto.SignupRequest;
import com.ml_app.authservice.dto.TokenResponse;
import com.ml_app.authservice.dto.UserResponseDto;
import com.ml_app.authservice.service.AuthService;
import com.ml_app.authservice.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 회원가입·로그인·토큰 재발급·로그아웃·내 정보 API */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final JwtUtil     jwtUtil;

    /** 회원가입 */
    @PostMapping("/signup")
    public ResponseEntity<String> signup(@RequestBody SignupRequest request) {
        authService.signup(request);
        return ResponseEntity.ok("회원가입이 완료되었습니다.");
    }

    /** 로그인. Access Token과 Refresh Token을 응답 바디로 반환 */
    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@RequestBody LoginRequest request) {
        TokenResponse tokens = authService.login(request.getId(), request.getPw());
        return ResponseEntity.ok(tokens);
    }

    /** 토큰 재발급(Refresh Token도 새로 발급). 요청 바디: { "refreshToken": "..." } */
    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(@RequestBody Map<String, String> body) {
        String refreshToken = body.get("refreshToken");
        if (refreshToken == null || refreshToken.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        TokenResponse tokens = authService.refresh(refreshToken);
        return ResponseEntity.ok(tokens);
    }

    /** 로그아웃. Access Token의 userId로 Redis의 Refresh Token 삭제 */
    @PostMapping("/logout")
    public ResponseEntity<String> logout(
            @RequestHeader("Authorization") String authHeader) {
        String jwt    = authHeader.substring(7);
        Long   userId = jwtUtil.getUserIdFromToken(jwt);
        authService.logout(userId);
        return ResponseEntity.ok("로그아웃 되었습니다.");
    }

    /** 내 정보 조회 (pw 제외) */
    @GetMapping("/me")
    public ResponseEntity<UserResponseDto> getMyInfo(
            @RequestHeader("Authorization") String authHeader) {
        Long userId = jwtUtil.getUserIdFromToken(authHeader.substring(7));
        return ResponseEntity.ok(authService.getMyInfo(userId));
    }
}
