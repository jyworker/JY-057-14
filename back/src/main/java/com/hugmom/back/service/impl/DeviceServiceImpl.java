package com.hugmom.back.service.impl;

import cn.hutool.core.util.IdUtil;
import com.alibaba.fastjson2.JSON;
import com.hugmom.back.common.BusinessException;
import com.hugmom.back.entity.DeviceInfo;
import com.hugmom.back.entity.LoginAlert;
import com.hugmom.back.service.DeviceService;
import com.hugmom.back.service.TokenBlacklistService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
public class DeviceServiceImpl implements DeviceService {

    private static final String USER_DEVICES_PREFIX = "user:devices:";
    private static final String USER_ALERTS_PREFIX = "user:alerts:";
    private static final String USER_LAST_IP_PREFIX = "user:last_ip:";

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private TokenBlacklistService tokenBlacklistService;

    @Value("${hugmom.device.max-devices-per-user:10}")
    private int maxDevicesPerUser;

    @Value("${hugmom.token.expire-time:604800000}")
    private long tokenExpireTime;

    @Override
    public DeviceInfo registerDevice(String userId, String deviceName, String deviceType,
                                     String ipAddress, String userAgent, String tokenId) {
        String deviceId = IdUtil.simpleUUID();
        long now = System.currentTimeMillis();

        DeviceInfo deviceInfo = DeviceInfo.builder()
                .deviceId(deviceId)
                .userId(userId)
                .deviceName(deviceName != null ? deviceName : "未知设备")
                .deviceType(deviceType != null ? deviceType : "unknown")
                .ipAddress(ipAddress)
                .location(getLocationByIp(ipAddress))
                .userAgent(userAgent)
                .loginTime(now)
                .lastActiveTime(now)
                .tokenId(tokenId)
                .build();

        String key = USER_DEVICES_PREFIX + userId;
        cleanupExpiredDevices(userId);

        Long deviceCount = redisTemplate.opsForHash().size(key);
        if (deviceCount >= maxDevicesPerUser) {
            removeOldestDevice(userId);
        }

        redisTemplate.opsForHash().put(key, deviceId, deviceInfo);
        redisTemplate.expire(key, tokenExpireTime, TimeUnit.MILLISECONDS);

        log.info("设备注册成功: userId={}, deviceId={}, deviceName={}", userId, deviceId, deviceInfo.getDeviceName());
        return deviceInfo;
    }

    @Override
    public List<DeviceInfo> getDeviceList(String userId, String currentDeviceId) {
        String key = USER_DEVICES_PREFIX + userId;
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);

        List<DeviceInfo> devices = new ArrayList<>();
        for (Map.Entry<Object, Object> entry : entries.entrySet()) {
            DeviceInfo device = toDeviceInfo(entry.getValue());
            if (device != null) {
                if (currentDeviceId != null && device.getDeviceId().equals(currentDeviceId)) {
                    device.setIsCurrentDevice(true);
                } else {
                    device.setIsCurrentDevice(false);
                }
                devices.add(device);
            }
        }

        return devices.stream()
                .sorted(Comparator.comparingLong(DeviceInfo::getLoginTime).reversed())
                .collect(Collectors.toList());
    }

    @Override
    public void kickDevice(String userId, String deviceId) {
        String key = USER_DEVICES_PREFIX + userId;
        DeviceInfo device = toDeviceInfo(redisTemplate.opsForHash().get(key, deviceId));

        if (device == null) {
            throw new BusinessException("设备不存在");
        }

        if (device.getTokenId() != null) {
            long remainingTime = device.getLoginTime() + tokenExpireTime - System.currentTimeMillis();
            if (remainingTime > 0) {
                tokenBlacklistService.addToBlacklist(device.getTokenId(), remainingTime);
            }
        }

        redisTemplate.opsForHash().delete(key, deviceId);
        log.info("设备已被踢出: userId={}, deviceId={}", userId, deviceId);
    }

    @Override
    public void kickAllDevices(String userId, String excludeDeviceId) {
        String key = USER_DEVICES_PREFIX + userId;
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);

        for (Map.Entry<Object, Object> entry : entries.entrySet()) {
            DeviceInfo device = toDeviceInfo(entry.getValue());
            if (device != null && (excludeDeviceId == null || !device.getDeviceId().equals(excludeDeviceId))) {
                if (device.getTokenId() != null) {
                    long remainingTime = device.getLoginTime() + tokenExpireTime - System.currentTimeMillis();
                    if (remainingTime > 0) {
                        tokenBlacklistService.addToBlacklist(device.getTokenId(), remainingTime);
                    }
                }
                redisTemplate.opsForHash().delete(key, entry.getKey());
                log.info("批量踢出设备: userId={}, deviceId={}", userId, device.getDeviceId());
            }
        }
    }

    @Override
    public void updateDeviceLastActive(String deviceId) {
        Set<String> keys = redisTemplate.keys(USER_DEVICES_PREFIX + "*");
        if (keys == null || keys.isEmpty()) {
            return;
        }

        for (String key : keys) {
            DeviceInfo device = toDeviceInfo(redisTemplate.opsForHash().get(key, deviceId));
            if (device != null) {
                device.setLastActiveTime(System.currentTimeMillis());
                redisTemplate.opsForHash().put(key, deviceId, device);
                redisTemplate.expire(key, tokenExpireTime, TimeUnit.MILLISECONDS);
                break;
            }
        }
    }

    @Override
    public List<LoginAlert> getLoginAlerts(String userId) {
        String key = USER_ALERTS_PREFIX + userId;
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);

        List<LoginAlert> alerts = new ArrayList<>();
        for (Map.Entry<Object, Object> entry : entries.entrySet()) {
            LoginAlert alert = toLoginAlert(entry.getValue());
            if (alert != null) {
                alerts.add(alert);
            }
        }

        return alerts.stream()
                .sorted(Comparator.comparingLong(LoginAlert::getAlertTime).reversed())
                .collect(Collectors.toList());
    }

    @Override
    public void markAlertAsRead(String userId, String alertId) {
        String key = USER_ALERTS_PREFIX + userId;
        LoginAlert alert = toLoginAlert(redisTemplate.opsForHash().get(key, alertId));
        if (alert != null) {
            alert.setIsRead(true);
            redisTemplate.opsForHash().put(key, alertId, alert);
        }
    }

    @Override
    public void checkAbnormalLogin(String userId, String ipAddress, String deviceName) {
        String lastIpKey = USER_LAST_IP_PREFIX + userId;
        String lastIp = (String) redisTemplate.opsForValue().get(lastIpKey);

        if (lastIp != null && !lastIp.equals(ipAddress)) {
            String lastLocation = getLocationByIp(lastIp);
            String currentLocation = getLocationByIp(ipAddress);

            if (!isSameCity(lastLocation, currentLocation)) {
                LoginAlert alert = LoginAlert.builder()
                        .alertId(IdUtil.simpleUUID())
                        .userId(userId)
                        .alertType("ABNORMAL_LOCATION")
                        .message("检测到异地登录")
                        .ipAddress(ipAddress)
                        .location(currentLocation)
                        .deviceName(deviceName)
                        .alertTime(System.currentTimeMillis())
                        .isRead(false)
                        .build();

                String alertsKey = USER_ALERTS_PREFIX + userId;
                redisTemplate.opsForHash().put(alertsKey, alert.getAlertId(), alert);
                redisTemplate.expire(alertsKey, 7, TimeUnit.DAYS);

                log.warn("异地登录告警: userId={}, ip={}, location={}", userId, ipAddress, currentLocation);
            }
        }

        redisTemplate.opsForValue().set(lastIpKey, ipAddress, 30, TimeUnit.DAYS);
    }

    @Override
    public void updateDeviceTokenId(String userId, String deviceId, String tokenId) {
        String key = USER_DEVICES_PREFIX + userId;
        DeviceInfo device = toDeviceInfo(redisTemplate.opsForHash().get(key, deviceId));
        if (device != null) {
            device.setTokenId(tokenId);
            redisTemplate.opsForHash().put(key, deviceId, device);
            log.info("更新设备TokenId成功: userId={}, deviceId={}, tokenId={}", userId, deviceId, tokenId);
        }
    }

    private String getLocationByIp(String ipAddress) {
        if (ipAddress == null || ipAddress.isEmpty() || "127.0.0.1".equals(ipAddress) || "localhost".equals(ipAddress)) {
            return "本地";
        }
        return "未知地区";
    }

    private boolean isSameCity(String location1, String location2) {
        if (location1 == null || location2 == null) {
            return true;
        }
        return location1.equals(location2);
    }

    private void cleanupExpiredDevices(String userId) {
        String key = USER_DEVICES_PREFIX + userId;
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);
        long now = System.currentTimeMillis();

        for (Map.Entry<Object, Object> entry : entries.entrySet()) {
            DeviceInfo device = toDeviceInfo(entry.getValue());
            if (device != null && device.getLoginTime() + tokenExpireTime < now) {
                redisTemplate.opsForHash().delete(key, entry.getKey());
                log.debug("清理过期设备: userId={}, deviceId={}", userId, device.getDeviceId());
            }
        }
    }

    private void removeOldestDevice(String userId) {
        String key = USER_DEVICES_PREFIX + userId;
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);

        if (entries.isEmpty()) {
            return;
        }

        DeviceInfo oldestDevice = null;
        for (Map.Entry<Object, Object> entry : entries.entrySet()) {
            DeviceInfo device = toDeviceInfo(entry.getValue());
            if (device != null && (oldestDevice == null || device.getLoginTime() < oldestDevice.getLoginTime())) {
                oldestDevice = device;
            }
        }

        if (oldestDevice != null) {
            kickDevice(userId, oldestDevice.getDeviceId());
            log.info("设备数超限，移除最早登录设备: userId={}, deviceId={}", userId, oldestDevice.getDeviceId());
        }
    }

    private DeviceInfo toDeviceInfo(Object obj) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof DeviceInfo) {
            return (DeviceInfo) obj;
        }
        return JSON.parseObject(JSON.toJSONString(obj), DeviceInfo.class);
    }

    private LoginAlert toLoginAlert(Object obj) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof LoginAlert) {
            return (LoginAlert) obj;
        }
        return JSON.parseObject(JSON.toJSONString(obj), LoginAlert.class);
    }
}
