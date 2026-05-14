package com.oj.platform.module.user.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class LoginResp {
    private Long userId;
    private String username;
    private String token;
}
