package com.oj.platform.module.user.dto;

import com.oj.platform.module.user.entity.UserStat;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UserProfileResp {
    private Long id;
    private String username;
    private String email;
    private String role;
    private String avatarUrl;
    private LocalDateTime createdAt;
    private UserStat stat;
}
