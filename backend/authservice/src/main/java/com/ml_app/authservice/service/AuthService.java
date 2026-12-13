package com.ml_app.authservice.service;

import com.ml_app.authservice.dto.SignupRequest;
import com.ml_app.authservice.dto.TokenResponse;
import com.ml_app.authservice.dto.UserResponseDto;
import com.ml_app.authservice.util.JwtUtil;
import com.ml_app.commonmodule.entity.UserEntity;
import com.ml_app.commonmodule.repository.UserRepository;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;

/** 회원가입·로그인·토큰 재발급·로그아웃 처리 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository        userRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtUtil               jwtUtil;
    private final RedisTokenService     redisTokenService;

    @Value("${jwt.access-token-expiry}")
    private long accessTokenExpiry;

    @Value("${jwt.refresh-token-expiry}")
    private long refreshTokenExpiry;

    @Transactional
    public void signup(SignupRequest request) {
        if (userRepository.countByLoginId(request.getId()) > 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 존재하는 아이디입니다.");

        try {
            // 바로 flush해 유일 제약 위반(동시 가입으로 같은 아이디, 이미 쓰는 이메일)을 여기서 잡아 409로 응답
            userRepository.saveAndFlush(UserEntity.builder()
                    .userId(System.currentTimeMillis())
                    .id(request.getId())
                    .email(request.getEmail())
                    .nm(request.getNm())
                    .pw(passwordEncoder.encode(request.getPw()))
                    .subscYn(0)
                    .build());
        } catch (DataIntegrityViolationException e) {
            if (isUniqueViolation(e))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 사용 중인 아이디 또는 이메일입니다.");
            throw e; // NOT NULL 위반 등 중복이 아닌 오류는 409로 바꾸지 않음
        }
    }

    /** Oracle 유일 제약 위반(ORA-00001)인지 원인 SQLException의 오류 코드로 판단 */
    private static boolean isUniqueViolation(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getErrorCode() == 1) return true;
        }
        return false;
    }

    @Transactional
    public TokenResponse login(String id, String pw) {
        // 로그인 실패는 401로 응답하고, 아이디·비밀번호 중 무엇이 틀렸는지는 알려 주지 않음
        UserEntity user = userRepository.findUserById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 일치하지 않습니다."));
        if (!passwordEncoder.matches(pw, user.getPw()))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 일치하지 않습니다.");

        // subscYn을 토큰에 포함 → mlservice가 DB 조회 없이 구독 여부 판단
        String accessToken  = jwtUtil.createAccessToken(user.getUserId(), "ROLE_USER", user.getSubscYn());
        String refreshToken = jwtUtil.createRefreshToken(user.getUserId());
        redisTokenService.saveRefreshToken(user.getUserId(), refreshToken, refreshTokenExpiry);

        return TokenResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .accessTokenExpiresIn(accessTokenExpiry)
                .refreshTokenExpiresIn(refreshTokenExpiry)
                .build();
    }

    // 재발급 실패는 모두 401로 응답해 프런트가 로그인 화면으로 보내게 함 (예전에는 500)
    @Transactional
    public TokenResponse refresh(String refreshToken) {
        Long userId;
        try {
            if (jwtUtil.isExpired(refreshToken))
                throw unauthorized("Refresh Token이 만료되었습니다. 다시 로그인해주세요.");
            if (!"refresh".equals(jwtUtil.getTokenType(refreshToken)))
                throw unauthorized("잘못된 토큰 타입입니다.");
            userId = jwtUtil.getUserIdFromToken(refreshToken);
        } catch (JwtException | IllegalArgumentException e) { // 서명 오류·형식 오류, sub가 숫자가 아님
            throw unauthorized("유효하지 않은 Refresh Token입니다. 재로그인이 필요합니다.");
        }
        // Redis 저장값과 다르면(이미 교체됐거나 로그아웃된 토큰) 저장된 토큰까지 삭제해 재로그인을 요구함
        if (!redisTokenService.isValid(userId, refreshToken)) {
            redisTokenService.deleteRefreshToken(userId);
            throw unauthorized("유효하지 않은 Refresh Token입니다. 재로그인이 필요합니다.");
        }

        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> unauthorized("사용자를 찾을 수 없습니다."));

        // 재발급 시에도 최신 subscYn 반영
        String newAccessToken  = jwtUtil.createAccessToken(userId, "ROLE_USER", user.getSubscYn());
        String newRefreshToken = jwtUtil.createRefreshToken(userId);
        redisTokenService.saveRefreshToken(userId, newRefreshToken, refreshTokenExpiry);

        return TokenResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(newRefreshToken)
                .accessTokenExpiresIn(accessTokenExpiry)
                .refreshTokenExpiresIn(refreshTokenExpiry)
                .build();
    }

    private static ResponseStatusException unauthorized(String message) {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, message);
    }

    @Transactional
    public void logout(Long userId) {
        redisTokenService.deleteRefreshToken(userId);
    }

    @Transactional(readOnly = true)
    public UserResponseDto getMyInfo(Long userId) {
        return UserResponseDto.from(userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("사용자를 찾을 수 없습니다.")));
    }
}
