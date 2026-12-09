package com.ml_app.authservice.dto;

import com.ml_app.commonmodule.entity.UserEntity;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * /auth/me 응답용 DTO. UserEntity를 그대로 내보내면 pw(해시)까지 노출되므로 필요한 필드만 담는다.
 */
@Getter
@Builder
public class UserResponseDto {

    private Long   userId;
    private String id;       // 로그인 아이디
    private String nm;
    private String email;
    private Integer subscYn;
    private LocalDateTime subscDt;
    private LocalDateTime crtrDt;

    public static UserResponseDto from(UserEntity user) {
        return UserResponseDto.builder()
                .userId(user.getUserId())
                .id(user.getId())
                .nm(user.getNm())
                .email(user.getEmail())
                .subscYn(user.getSubscYn())
                .subscDt(user.getSubscDt())
                .crtrDt(user.getCrtrDt())
                .build();
    }
}
