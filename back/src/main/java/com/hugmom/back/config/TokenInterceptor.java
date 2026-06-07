package com.hugmom.back.config;

import com.alibaba.fastjson2.JSON;
import com.hugmom.back.common.JwtUtil;
import com.hugmom.back.common.Result;
import com.hugmom.back.common.ResultCode;
import com.hugmom.back.service.DeviceService;
import com.hugmom.back.service.TokenBlacklistService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.PrintWriter;

/**
 * Token 拦截器
 * 用于验证请求中的 Token 是否有效
 * 
 * @author HugMom Team
 */
@Slf4j
@Component
public class TokenInterceptor implements HandlerInterceptor {

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private TokenBlacklistService tokenBlacklistService;

    @Autowired
    private DeviceService deviceService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        System.out.println("正在进行请求头检验");
        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            responseUnauthorized(response, "请先登录");
            return false;
        }

        String token = authHeader.substring(7);

        if (!jwtUtil.validateToken(token)) {
            responseUnauthorized(response, "Token无效或已过期，请重新登录");
            return false;
        }

        String tokenId = jwtUtil.getTokenIdFromToken(token);
        if (tokenId != null && tokenBlacklistService.isBlacklisted(tokenId)) {
            responseUnauthorized(response, "Token已被吊销，请重新登录");
            return false;
        }

        String userId = jwtUtil.getUserIdFromToken(token);
        String deviceId = jwtUtil.getDeviceIdFromToken(token);

        request.setAttribute("userId", userId);
        request.setAttribute("deviceId", deviceId);
        request.setAttribute("tokenId", tokenId);

        if (deviceId != null) {
            try {
                deviceService.updateDeviceLastActive(deviceId);
            } catch (Exception e) {
                log.warn("更新设备活跃时间失败: {}", e.getMessage());
            }
        }

        log.debug("Token验证通过: userId={}, deviceId={}", userId, deviceId);
        return true;
    }

    /**
     * 返回未授权响应
     */
    private void responseUnauthorized(HttpServletResponse response, String message) throws Exception {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        
        Result<Void> result = Result.fail(ResultCode.UNAUTHORIZED.getCode(), message);
        
        PrintWriter writer = response.getWriter();
        writer.write(JSON.toJSONString(result));
        writer.flush();
    }
}
