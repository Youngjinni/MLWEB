package com.ml_app.paymentservice.exception;

/** 토스 등 결제사 요청이 실패했을 때. 원문 오류는 로그에만 남기고 사용자에게는 일반 메시지로 응답한다. */
public class PaymentGatewayException extends RuntimeException {
    public PaymentGatewayException(String message, Throwable cause) {
        super(message, cause);
    }
}
