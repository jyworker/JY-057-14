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
public class LoginAlert implements Serializable {

    private static final long serialVersionUID = 1L;

    private String alertId;

    private String userId;

    private String alertType;

    private String message;

    private String ipAddress;

    private String location;

    private String deviceName;

    private Long alertTime;

    private Boolean isRead;
}
