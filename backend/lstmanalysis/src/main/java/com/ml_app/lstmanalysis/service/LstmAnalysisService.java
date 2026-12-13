package com.ml_app.lstmanalysis.service;


import com.ml_app.commonmodule.entity.LstmEntity;
import com.ml_app.commonmodule.repository.LstmRepository;
import lombok.RequiredArgsConstructor;
import com.ml_app.lstmanalysis.dto.LstmAnalysisRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LstmAnalysisService {

    private final LstmRepository lstmRepository;

    /** 분석 결과 저장 */
    @Transactional
    public void saveAnalysisResult(LstmAnalysisRequest dto, Long userId) {
        LstmEntity entity = LstmEntity.builder()
                .analId(System.currentTimeMillis()) // 임시 PK. 같은 밀리초에 요청이 겹치면 중복 가능해 SEQUENCE 등으로 교체 필요
                .userId(userId)
                .inputDataNm(dto.getInputDataNm())
                .windowSize(dto.getWindowSize())
                .hiddenLayers(dto.getHiddenLayers())
                .neurons(dto.getNeurons())
                .epochs(dto.getEpochs())
                .batchSize(dto.getBatchSize())
                .learningRate(dto.getLearningRate())
                .optimizer(dto.getOptimizer())
                .resultJson(dto.getResultJson())
                .lossVal(dto.getLossVal() == null ? 0.0 : dto.getLossVal()) // 값이 없으면 엔티티 기본값과 같은 0.0
                .graphUrl(dto.getGraphUrl())
                .build();

        lstmRepository.save(entity);
    }
}