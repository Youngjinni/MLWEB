package com.ml_app.communityservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

// commonmodule(엔티티·저장소)까지 읽으려고 com.ml_app 전체를 스캔함
@SpringBootApplication(scanBasePackages = "com.ml_app")
@EnableJpaRepositories(basePackages = "com.ml_app")
@EntityScan(basePackages = "com.ml_app")
public class CommunityServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CommunityServiceApplication.class, args);
    }

}
