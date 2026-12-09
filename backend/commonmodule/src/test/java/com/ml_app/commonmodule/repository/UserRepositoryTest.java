package com.ml_app.commonmodule.repository;

import com.ml_app.commonmodule.entity.UserEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@TestPropertySource(locations = "file:../.env")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional
public class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    @DisplayName("ML_USER 엔티티 저장 후 조회")
    void userEntityFinalTest() {
        // given
        Long testUserId = 10001L;
        String testEmail = "test@mlweb.com";
        String testLoginId = "youngjin77";
        String testNickname = "tester";
        String testPassword = "encrypted_password_here";

        UserEntity user = UserEntity.builder()
                .userId(testUserId)  // PK (Long)
                .email(testEmail)    // 이메일
                .id(testLoginId)     // 로그인 아이디 (String)
                .nm(testNickname)    // 닉네임 (String)
                .pw(testPassword)    // 비밀번호 (String)
                .subscYn(0)          // 미구독 상태
                .build();

        // when
        UserEntity savedUser = userRepository.save(user);

        // then
        Optional<UserEntity> foundUser = userRepository.findById(savedUser.getUserId());

        assertThat(foundUser).isPresent();
        assertThat(foundUser.get().getId()).isEqualTo(testLoginId);
        assertThat(foundUser.get().getNm()).isEqualTo(testNickname);

    }
}