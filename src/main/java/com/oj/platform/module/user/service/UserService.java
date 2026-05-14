package com.oj.platform.module.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.oj.platform.common.exception.BusinessException;
import com.oj.platform.common.interceptor.JwtUtil;
import com.oj.platform.module.user.dto.LoginReq;
import com.oj.platform.module.user.dto.LoginResp;
import com.oj.platform.module.user.dto.RegisterReq;
import com.oj.platform.module.user.dto.UserProfileResp;
import com.oj.platform.module.user.entity.User;
import com.oj.platform.module.user.entity.UserStat;
import com.oj.platform.module.user.mapper.UserMapper;
import com.oj.platform.module.user.mapper.UserStatMapper;
import lombok.RequiredArgsConstructor;
import org.mindrot.jbcrypt.BCrypt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService extends ServiceImpl<UserMapper, User> {

    private final UserStatMapper userStatMapper;
    private final JwtUtil jwtUtil;

    @Transactional
    public void register(RegisterReq req) {
        // Check duplicate username
        Long count = lambdaQuery().eq(User::getUsername, req.getUsername()).count();
        if (count > 0) {
            throw new BusinessException("用户名已存在");
        }

        User user = new User();
        user.setUsername(req.getUsername());
        user.setPasswordHash(BCrypt.hashpw(req.getPassword(), BCrypt.gensalt()));
        user.setEmail(req.getEmail());
        user.setRole("USER");
        save(user);

        // Create user stats
        UserStat stat = new UserStat();
        stat.setUserId(user.getId());
        userStatMapper.insert(stat);
    }

    public LoginResp login(LoginReq req) {
        User user = lambdaQuery().eq(User::getUsername, req.getUsername()).one();
        if (user == null || !BCrypt.checkpw(req.getPassword(), user.getPasswordHash())) {
            throw new BusinessException("用户名或密码错误");
        }

        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), user.getRole());
        return new LoginResp(user.getId(), user.getUsername(), token);
    }

    public UserProfileResp getProfile(Long userId) {
        User user = getById(userId);
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }

        UserStat stat = userStatMapper.selectOne(
                new LambdaQueryWrapper<UserStat>().eq(UserStat::getUserId, userId));

        UserProfileResp resp = new UserProfileResp();
        resp.setId(user.getId());
        resp.setUsername(user.getUsername());
        resp.setEmail(user.getEmail());
        resp.setRole(user.getRole());
        resp.setAvatarUrl(user.getAvatarUrl());
        resp.setCreatedAt(user.getCreatedAt());
        resp.setStat(stat);
        return resp;
    }
}
