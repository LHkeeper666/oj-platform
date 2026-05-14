package com.oj.platform.module.user.controller;

import com.oj.platform.common.Result;
import com.oj.platform.common.annotation.NoAuth;
import com.oj.platform.common.util.UserContext;
import com.oj.platform.module.user.dto.LoginReq;
import com.oj.platform.module.user.dto.LoginResp;
import com.oj.platform.module.user.dto.RegisterReq;
import com.oj.platform.module.user.dto.UserProfileResp;
import com.oj.platform.module.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
@Tag(name = "用户模块")
public class UserController {

    private final UserService userService;

    @NoAuth
    @PostMapping("/register")
    @Operation(summary = "用户注册")
    public Result<?> register(@Valid @RequestBody RegisterReq req) {
        userService.register(req);
        return Result.ok();
    }

    @NoAuth
    @PostMapping("/login")
    @Operation(summary = "用户登录")
    public Result<LoginResp> login(@Valid @RequestBody LoginReq req) {
        return Result.ok(userService.login(req));
    }

    @GetMapping("/profile")
    @Operation(summary = "获取个人信息")
    public Result<UserProfileResp> profile() {
        return Result.ok(userService.getProfile(UserContext.getUserId()));
    }
}
