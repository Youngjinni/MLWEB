package com.ml_app.rfanalysis.controller;

import com.ml_app.commonmodule.entity.RfEntity;
import com.ml_app.commonmodule.util.JwtUtil;
import com.ml_app.rfanalysis.dto.RfAnalysisRequest;
import com.ml_app.rfanalysis.service.RfAnalysisService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 브라우저에서 돌린 Random Forest 분석 결과 저장·조회 API */
@RestController
@RequestMapping("/api/analysis")
@RequiredArgsConstructor
public class RfAnalysisController {

    private final RfAnalysisService rfAnalysisService;

    // JwtUtil은 Bean으로 공유하지 않고 직접 생성 (communityservice PostController와 같은 방식)
    @Value("${jwt.secret}")
    private String jwtSecret;

    private JwtUtil jwtUtil() {
        return new JwtUtil(jwtSecret);
    }

    /**
     * 분석 결과 저장. userId는 JWT에서 꺼냄 (CORS는 게이트웨이에서 처리).
     * 이 서비스엔 Spring Security가 없어 email 기반 메서드 대신 userId 기반 saveRfResult를 씀.
     */
    @PostMapping("/rf")
    public ResponseEntity<String> saveRf(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody RfAnalysisRequest request) {
        Long userId = jwtUtil().getUserIdFromHeader(authHeader);
        rfAnalysisService.saveRfResult(request, userId);
        return ResponseEntity.ok("Random Forest 분석 결과 저장 성공");
    }

    /** 내 RF 분석 기록 (최신순) */
    @GetMapping("/rf/history")
    public ResponseEntity<List<RfEntity>> getUserHistory(
            @RequestHeader("Authorization") String authHeader) {
        Long userId = jwtUtil().getUserIdFromHeader(authHeader);
        List<RfEntity> history = rfAnalysisService.getHistoryByUserId(userId);
        return ResponseEntity.ok(history);
    }
}
