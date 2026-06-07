package com.hugmom.back.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeviceInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private String deviceId;

    private String userId;

    private String deviceName;

    private String deviceType;

    private String ipAddress;

    private String location;

    private String userAgent;

    private Long loginTime;

    private Long lastActiveTime;

    private String tokenId;

    private Boolean isCurrentDevice;
}
