package com.ml_app.lstmanalysis;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = {"com.ml_app.lstmanalysis", "com.ml_app.commonmodule"})
@EnableJpaRepositories(basePackages = "com.ml_app.commonmodule.repository") // 저장소·엔티티는 commonmodule에 있음
@EntityScan(basePackages = "com.ml_app.commonmodule.entity")
public class LstmAnalysisApplication {
    public static void main(String[] args) {
        SpringApplication.run(LstmAnalysisApplication.class, args);
    }
}