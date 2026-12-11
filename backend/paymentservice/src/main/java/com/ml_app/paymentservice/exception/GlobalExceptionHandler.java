package com.ml_app.paymentservice.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/** 예외를 상태 코드 + {"message": ...} 응답으로 변환 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    // commonmodule JwtUtil이 헤더·토큰 오류를 IllegalArgumentException으로 던지므로 401
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgument(IllegalArgumentException e) {
        return ResponseEntity
            .status(HttpStatus.UNAUTHORIZED)
            .body(Map.of("message", e.getMessage()));
    }

    // 구독 중이 아닌 사용자의 취소처럼 현재 상태와 맞지 않는 요청은 409
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> handleIllegalState(IllegalStateException e) {
        return ResponseEntity
            .status(HttpStatus.CONFLICT)
            .body(Map.of("message", e.getMessage()));
    }

    // 토스(외부 결제사) 요청 실패는 502
    @ExceptionHandler(PaymentGatewayException.class)
    public ResponseEntity<Map<String, String>> handlePaymentGateway(PaymentGatewayException e) {
        return ResponseEntity
            .status(HttpStatus.BAD_GATEWAY)
            .body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handleRuntime(RuntimeException e) {
        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(Map.of("message", e.getMessage()));
    }
}
