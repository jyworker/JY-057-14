package com.hugmom.back.common;

import cn.hutool.core.util.IdUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * JWT 工具类
 * 
 * @author HugMom Team
 */
@Slf4j
@Component
public class JwtUtil {

    @Value("${hugmom.token.secret}")
    private String secret;

    @Value("${hugmom.token.expire-time}")
    private Long expireTime;

    /** HS256 要求密钥至少 256 位（32 字节），将配置的 secret 转为合法密钥 */
    private SecretKey getSigningKey() {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                bytes = md.digest(bytes);
            } catch (Exception e) {
                throw new IllegalStateException("JWT 密钥派生失败", e);
            }
        }
        return Keys.hmacShaKeyFor(bytes);
    }

    /**
     * 生成 JWT Token（带设备信息）
     * 
     * @param userId 用户ID
     * @param deviceId 设备ID
     * @return Token字符串
     */
    public String generateToken(String userId, String deviceId) {
        String tokenId = IdUtil.simpleUUID();
        Date now = new Date();
        Date expireDate = new Date(now.getTime() + expireTime);

        SecretKey key = getSigningKey();

        Map<String, Object> claims = new HashMap<>();
        claims.put("deviceId", deviceId);
        claims.put("tokenId", tokenId);

        return Jwts.builder()
                .setClaims(claims)
                .setSubject(userId)
                .setId(tokenId)
                .setIssuedAt(now)
                .setExpiration(expireDate)
                .signWith(key)
                .compact();
    }

    /**
     * 生成 JWT Token（兼容旧接口）
     * 
     * @param userId 用户ID
     * @return Token字符串
     */
    public String generateToken(String userId) {
        return generateToken(userId, null);
    }

    /**
     * 从 Token 中解析用户ID
     * 
     * @param token Token字符串
     * @return 用户ID
     */
    public String getUserIdFromToken(String token) {
        try {
            SecretKey key = getSigningKey();
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return claims.getSubject();
        } catch (Exception e) {
            log.error("解析Token失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 从 Token 中解析设备ID
     * 
     * @param token Token字符串
     * @return 设备ID
     */
    public String getDeviceIdFromToken(String token) {
        try {
            SecretKey key = getSigningKey();
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return claims.get("deviceId", String.class);
        } catch (Exception e) {
            log.error("解析设备ID失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 从 Token 中解析TokenID（jti）
     * 
     * @param token Token字符串
     * @return TokenID
     */
    public String getTokenIdFromToken(String token) {
        try {
            SecretKey key = getSigningKey();
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return claims.getId();
        } catch (Exception e) {
            log.error("解析TokenID失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 获取Token过期时间
     * 
     * @param token Token字符串
     * @return 过期时间戳
     */
    public Long getExpirationFromToken(String token) {
        try {
            SecretKey key = getSigningKey();
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return claims.getExpiration().getTime();
        } catch (Exception e) {
            log.error("解析过期时间失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 验证 Token 是否有效
     * 
     * @param token Token字符串
     * @return true-有效 false-无效
     */
    public boolean validateToken(String token) {
        try {
            SecretKey key = getSigningKey();
            Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token);
            return true;
        } catch (Exception e) {
            log.error("Token验证失败: {}", e.getMessage());
            return false;
        }
    }

    public Long getExpireTime() {
        return expireTime;
    }
}
