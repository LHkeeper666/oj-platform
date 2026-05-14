package com.oj.platform.common.interceptor;

import com.oj.platform.common.annotation.RequireRole;
import com.oj.platform.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class RoleInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod hm)) {
            return true;
        }

        RequireRole annotation = hm.getMethodAnnotation(RequireRole.class);
        if (annotation == null) {
            return true;
        }

        String role = (String) request.getAttribute("role");
        if (!annotation.value().equals(role)) {
            throw new BusinessException(403, "权限不足，需要 " + annotation.value() + " 角色");
        }

        return true;
    }
}
