package com.ml_app.rfanalysis.service;

import com.ml_app.commonmodule.entity.RfEntity;
import com.ml_app.commonmodule.entity.UserEntity;
import com.ml_app.commonmodule.repository.RfRepository;
import com.ml_app.commonmodule.repository.UserRepository;
import com.ml_app.rfanalysis.dto.RfAnalysisRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class RfAnalysisService {

    private final RfRepository rfRepository;
    private final UserRepository userRepository;

    /** 분석 결과 저장. nEstimators·criterion이 비면 기본값(100, gini) 사용 */
    @Transactional
    public void saveRfResult(RfAnalysisRequest dto, Long userId) {
        Integer nEstimators = (dto.getNEstimators() == null) ? 100 : dto.getNEstimators();

        RfEntity entity = RfEntity.builder()
                .analId(System.currentTimeMillis()) // TODO: 임시 PK. 동시 요청 시 중복 가능, Oracle SEQUENCE로 교체 예정
                .userId(userId)
                .inputDataNm(dto.getInputDataNm())
                .nEstimators(nEstimators)
                .maxDepth(dto.getMaxDepth())
                .minSamplesSplit(dto.getMinSamplesSplit())
                .criterion(dto.getCriterion() == null ? "gini" : dto.getCriterion())
                .accuracy(dto.getAccuracy())
                .resultJson(dto.getResultJson())
                .graphUrl(dto.getGraphUrl())
                .build();

        rfRepository.save(entity);
    }

    public List<RfEntity> getHistoryByUserId(Long userId) {
        return rfRepository.findByUserIdOrderByCrtrDtDesc(userId);
    }

    /** email로 사용자를 찾아 저장. 없으면 예외 (기본값 1L로 넘기면 다른 사람 이름으로 저장되기 때문) */
    public void saveRfResultWithUsername(RfAnalysisRequest dto, String email) {
        Long userId = userRepository.findByEmail(email)
                .map(UserEntity::getUserId)
                .orElseThrow(() -> new RuntimeException("사용자를 찾을 수 없습니다: " + email));

        this.saveRfResult(dto, userId);
    }

    public List<RfEntity> getHistoryByUsername(String email) {
        Long userId = userRepository.findByEmail(email)
                .map(UserEntity::getUserId)
                .orElseThrow(() -> new RuntimeException("사용자를 찾을 수 없습니다: " + email));

        return rfRepository.findByUserIdOrderByCrtrDtDesc(userId);
    }
}
