package com.ml_app.lstmanalysis.controller;

import com.ml_app.commonmodule.util.JwtUtil;
import com.ml_app.lstmanalysis.dto.LstmAnalysisRequest;
import com.ml_app.lstmanalysis.service.LstmAnalysisService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** 브라우저에서 돌린 LSTM 분석 결과 저장 API */
@RestController
@RequestMapping("/api/analysis")
@RequiredArgsConstructor
public class LstmAnalysisController {

    private final LstmAnalysisService lstmAnalysisService;

    // JwtUtil은 Bean으로 공유하지 않고 직접 생성 (communityservice PostController와 같은 방식)
    @Value("${jwt.secret}")
    private String jwtSecret;

    private JwtUtil jwtUtil() {
        return new JwtUtil(jwtSecret);
    }

    /** 분석 결과 저장. userId는 JWT에서 꺼냄 (CORS는 게이트웨이에서 처리) */
    @PostMapping("/lstm")
    public ResponseEntity<String> saveLstm(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody LstmAnalysisRequest request) {
        Long currentUserId = jwtUtil().getUserIdFromHeader(authHeader);
        lstmAnalysisService.saveAnalysisResult(request, currentUserId);
        return ResponseEntity.ok("LSTM 분석 결과 저장 성공");
    }
}
