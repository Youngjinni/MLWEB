package com.ml_app.commonmodule.util;

/**
 * Authorization 헤더·Access Token 검증 실패. 각 서비스의 GlobalExceptionHandler가 401로 바꿈.
 * IllegalArgumentException 전체를 401로 보내면 숫자 변환 오류 같은 일반 오류까지 401이 되어
 * 프런트가 토큰 재발급을 시도하므로 인증 실패만 이 예외로 구분함.
 */
public class InvalidTokenException extends RuntimeException {
    public InvalidTokenException(String message) {
        super(message);
    }
}
