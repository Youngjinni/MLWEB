package com.ml_app.authservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = "com.ml_app.authservice") // 빈 스캔은 authservice 패키지만
@EnableJpaRepositories(basePackages = "com.ml_app")     // commonmodule 레포지토리 포함
@EntityScan(basePackages = "com.ml_app")               // commonmodule 엔티티 포함
public class AuthServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
