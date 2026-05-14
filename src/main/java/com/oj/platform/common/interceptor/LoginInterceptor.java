package com.oj.platform.common.interceptor;

import com.oj.platform.common.annotation.NoAuth;
import com.oj.platform.common.exception.BusinessException;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@RequiredArgsConstructor
public class LoginInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod hm)) {
            return true;
        }

        // Skip auth for @NoAuth methods
        if (hm.hasMethodAnnotation(NoAuth.class) || hm.getBeanType().isAnnotationPresent(NoAuth.class)) {
            return true;
        }

        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new BusinessException(401, "未登录");
        }

        String token = authHeader.substring(7);
        try {
            Claims claims = jwtUtil.parseToken(token);
            // Store user info in request attributes for downstream use
            request.setAttribute("userId", jwtUtil.getUserId(claims));
            request.setAttribute("username", jwtUtil.getUsername(claims));
            request.setAttribute("role", jwtUtil.getRole(claims));
        } catch (Exception e) {
            throw new BusinessException(401, "Token 无效或已过期");
        }

        return true;
    }
}
