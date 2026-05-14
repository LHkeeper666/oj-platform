package com.oj.platform.common.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

public class UserContext {

    public static Long getUserId() {
        return (Long) getRequest().getAttribute("userId");
    }

    public static String getUsername() {
        return (String) getRequest().getAttribute("username");
    }

    public static String getRole() {
        return (String) getRequest().getAttribute("role");
    }

    private static HttpServletRequest getRequest() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            throw new IllegalStateException("Not in a web request context");
        }
        return attrs.getRequest();
    }
}
