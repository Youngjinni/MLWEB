package com.ml_app.commonmodule.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * community / lstm / rf 서비스의 Access Token 검증용 공통 유틸.
 * Spring Bean이 아니므로 new JwtUtil(secret)으로 직접 생성함.
 */
public class JwtUtil {

    private final SecretKey key;

    public JwtUtil(String secret) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Authorization 헤더({@code Bearer <token>})에서 userId 추출.
     * 실패 시 InvalidTokenException을 던지고, 각 서비스의 GlobalExceptionHandler가 401로 바꿈.
     */
    public Long getUserIdFromHeader(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new InvalidTokenException("Authorization 헤더가 없거나 형식이 잘못되었습니다.");
        }
        String token = authorizationHeader.substring(7);

        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            throw new InvalidTokenException("Access Token이 만료되었습니다.");
        } catch (JwtException | IllegalArgumentException e) { // 서명 불일치·형식 오류 (예전에는 500으로 나감)
            throw new InvalidTokenException("유효하지 않은 토큰입니다.");
        }

        // Refresh Token으로 API를 직접 호출하는 시도 차단
        String tokenType = (String) claims.get("type");
        if (!"access".equals(tokenType)) {
            throw new InvalidTokenException("Access Token만 사용 가능합니다.");
        }

        try {
            return Long.parseLong(claims.getSubject());
        } catch (NumberFormatException e) {
            throw new InvalidTokenException("유효하지 않은 토큰입니다.");
        }
    }
}
