package com.hugmom.back.service;

import com.hugmom.back.entity.DeviceInfo;
import com.hugmom.back.entity.LoginAlert;

import java.util.List;

public interface DeviceService {

    DeviceInfo registerDevice(String userId, String deviceName, String deviceType, String ipAddress,
                              String userAgent, String tokenId);

    List<DeviceInfo> getDeviceList(String userId, String currentDeviceId);

    void kickDevice(String userId, String deviceId);

    void kickAllDevices(String userId, String excludeDeviceId);

    void updateDeviceLastActive(String deviceId);

    List<LoginAlert> getLoginAlerts(String userId);

    void markAlertAsRead(String userId, String alertId);

    void checkAbnormalLogin(String userId, String ipAddress, String deviceName);

    void updateDeviceTokenId(String userId, String deviceId, String tokenId);
}
