package com.hugmom.back.controller;

import com.hugmom.back.common.JwtUtil;
import com.hugmom.back.common.Result;
import com.hugmom.back.entity.DeviceInfo;
import com.hugmom.back.entity.LoginAlert;
import com.hugmom.back.service.DeviceService;
import com.hugmom.back.service.TokenBlacklistService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/device")
public class DeviceController {

    @Autowired
    private DeviceService deviceService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private TokenBlacklistService tokenBlacklistService;

    @GetMapping("/list")
    public Result<Map<String, Object>> getDeviceList(HttpServletRequest request) {
        String userId = (String) request.getAttribute("userId");
        String currentDeviceId = (String) request.getAttribute("deviceId");

        List<DeviceInfo> devices = deviceService.getDeviceList(userId, currentDeviceId);

        Map<String, Object> data = new HashMap<>();
        data.put("devices", devices);
        data.put("total", devices.size());

        return Result.success("获取设备列表成功", data);
    }

    @PostMapping("/kick/{deviceId}")
    public Result<Void> kickDevice(@PathVariable String deviceId, HttpServletRequest request) {
        String userId = (String) request.getAttribute("userId");
        String currentDeviceId = (String) request.getAttribute("deviceId");

        if (deviceId.equals(currentDeviceId)) {
            return Result.fail(400, "不能踢出当前登录设备");
        }

        deviceService.kickDevice(userId, deviceId);
        log.info("设备已被踢出: userId={}, deviceId={}", userId, deviceId);

        return Result.success();
    }

    @PostMapping("/kick-all")
    public Result<Void> kickAllDevices(HttpServletRequest request) {
        String userId = (String) request.getAttribute("userId");
        String currentDeviceId = (String) request.getAttribute("deviceId");

        deviceService.kickAllDevices(userId, currentDeviceId);
        log.info("已踢出所有其他设备: userId={}", userId);

        return Result.success();
    }

    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request) {
        String userId = (String) request.getAttribute("userId");
        String deviceId = (String) request.getAttribute("deviceId");
        String tokenId = (String) request.getAttribute("tokenId");

        if (tokenId != null) {
            Long expireTime = jwtUtil.getExpireTime();
            tokenBlacklistService.addToBlacklist(tokenId, expireTime);
        }

        if (deviceId != null) {
            deviceService.kickDevice(userId, deviceId);
        }

        log.info("用户登出: userId={}, deviceId={}", userId, deviceId);

        return Result.success();
    }

    @GetMapping("/alerts")
    public Result<Map<String, Object>> getLoginAlerts(HttpServletRequest request) {
        String userId = (String) request.getAttribute("userId");

        List<LoginAlert> alerts = deviceService.getLoginAlerts(userId);
        long unreadCount = alerts.stream().filter(a -> !a.getIsRead()).count();

        Map<String, Object> data = new HashMap<>();
        data.put("alerts", alerts);
        data.put("unreadCount", unreadCount);
        data.put("total", alerts.size());

        return Result.success("获取告警列表成功", data);
    }

    @PostMapping("/alerts/{alertId}/read")
    public Result<Void> markAlertAsRead(@PathVariable String alertId, HttpServletRequest request) {
        String userId = (String) request.getAttribute("userId");

        deviceService.markAlertAsRead(userId, alertId);

        return Result.success();
    }
}
