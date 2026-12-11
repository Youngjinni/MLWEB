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
                .lossVal(0.0) // TODO: 요청의 lossVal을 쓰지 않고 0.0 고정 (graphUrl도 저장하지 않음)
                .build();

        lstmRepository.save(entity);
    }
}