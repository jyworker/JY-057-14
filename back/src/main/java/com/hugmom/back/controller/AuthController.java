package com.hugmom.back.controller;

import com.hugmom.back.common.JwtUtil;
import com.hugmom.back.common.Result;
import com.hugmom.back.entity.DeviceInfo;
import com.hugmom.back.entity.User;
import com.hugmom.back.service.DeviceService;
import com.hugmom.back.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;

/**
 * 认证控制器
 * 
 * @author HugMom Team
 */
@Slf4j
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private UserService userService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private DeviceService deviceService;

    /**
     * 微信登录
     */
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody Map<String, String> params, HttpServletRequest request) {
        String code = params.get("code");
        String deviceName = params.get("deviceName");
        String deviceType = params.get("deviceType");
        
        if (code == null || code.isEmpty()) {
            return Result.fail(400, "登录code不能为空");
        }
        
        User user = userService.login(code);
        
        String ipAddress = getClientIp(request);
        String userAgent = request.getHeader("User-Agent");
        
        String tempTokenId = "temp_" + System.currentTimeMillis();
        DeviceInfo deviceInfo = deviceService.registerDevice(
                user.getUserId(), deviceName, deviceType, ipAddress, userAgent, tempTokenId);
        
        String token = jwtUtil.generateToken(user.getUserId(), deviceInfo.getDeviceId());
        String tokenId = jwtUtil.getTokenIdFromToken(token);
        
        deviceInfo.setTokenId(tokenId);
        deviceService.updateDeviceTokenId(user.getUserId(), deviceInfo.getDeviceId(), tokenId);
        
        deviceService.checkAbnormalLogin(user.getUserId(), ipAddress, deviceInfo.getDeviceName());
        
        log.info("生成Token成功: userId={}, deviceId={}", user.getUserId(), deviceInfo.getDeviceId());
        
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("deviceId", deviceInfo.getDeviceId());
        
        Map<String, Object> userInfo = new HashMap<>();
        userInfo.put("userId", user.getUserId());
        userInfo.put("nickName", user.getNickName());
        userInfo.put("avatarUrl", user.getAvatarUrl());
        userInfo.put("phoneNumber", user.getPhoneNumber());
        data.put("userInfo", userInfo);
        
        return Result.success("登录成功", data);
    }

    /**
     * 验证Token（可选，用于测试）
     */
    @GetMapping("/validate")
    public Result<Map<String, Object>> validateToken(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return Result.fail(401, "Token格式错误");
        }
        
        String token = authHeader.substring(7);
        boolean valid = jwtUtil.validateToken(token);
        
        if (!valid) {
            return Result.fail(401, "Token无效或已过期");
        }
        
        String userId = jwtUtil.getUserIdFromToken(token);
        String deviceId = jwtUtil.getDeviceIdFromToken(token);
        String tokenId = jwtUtil.getTokenIdFromToken(token);
        
        Map<String, Object> data = new HashMap<>();
        data.put("valid", true);
        data.put("userId", userId);
        data.put("deviceId", deviceId);
        data.put("tokenId", tokenId);
        
        return Result.success("Token有效", data);
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("HTTP_CLIENT_IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("HTTP_X_FORWARDED_FOR");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return ip;
    }
}
