package com.ml_app.rfanalysis.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/** Random Forest 분석 결과 저장 요청 */
@Getter
@Setter
@ToString // 로그 확인용
public class RfAnalysisRequest {

    @JsonProperty("inputDataNm")
    private String inputDataNm;

    @JsonProperty("nEstimators") // Lombok getter 이름(getNEstimators) 때문에 JSON 키를 명시
    private Integer nEstimators;

    @JsonProperty("maxDepth")
    private Integer maxDepth;

    @JsonProperty("minSamplesSplit")
    private Integer minSamplesSplit;

    private String criterion;
    private Double accuracy;
    private String resultJson;
    private String graphUrl;
}