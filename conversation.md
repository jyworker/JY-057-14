# JWT 增强功能开发对话记录

## 日期
2026-06-07

## 需求
当前 JWT 验证仅校验 token 有效性。请新增：支持同一账号多设备同时登录、设备列表管理（设备名/登录时间/最后活跃）、远程踢出指定设备、异常登录检测（异地登录告警）、以及 token 主动吊销的 Redis 黑名单机制。

## 实现内容

### 1. 项目探索
- 项目结构：Spring Boot + MyBatis 后端项目
- 现有 JWT 实现：[JwtUtil.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-14/back/src/main/java/com/hugmom/back/common/JwtUtil.java)
- Token 拦截器：[TokenInterceptor.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-14/back/src/main/java/com/hugmom/back/config/TokenInterceptor.java)

### 2. 新增和修改的文件

#### 配置和依赖
- **pom.xml** - 添加 Spring Data Redis 依赖
- **application.yml** - 添加 Redis 和设备管理配置
- **RedisConfig.java** - Redis 序列化配置（使用 FastJSON2 自定义序列化器）

#### 实体类
- **DeviceInfo.java** - 设备信息实体（deviceId, userId, deviceName, deviceType, ipAddress, location, userAgent, loginTime, lastActiveTime, tokenId, isCurrentDevice）
- **LoginAlert.java** - 登录告警实体（alertId, userId, alertType, message, ipAddress, location, deviceName, alertTime, isRead）

#### 服务层
- **TokenBlacklistService.java + TokenBlacklistServiceImpl.java** - Token 黑名单服务
  - addToBlacklist() - 添加 token 到黑名单
  - isBlacklisted() - 检查 token 是否在黑名单
  - removeFromBlacklist() - 从黑名单移除 token

- **DeviceService.java + DeviceServiceImpl.java** - 设备管理服务
  - registerDevice() - 注册设备
  - getDeviceList() - 获取设备列表
  - kickDevice() - 踢出指定设备
  - kickAllDevices() - 踢出所有设备（可排除当前设备）
  - updateDeviceLastActive() - 更新设备最后活跃时间
  - getLoginAlerts() - 获取登录告警列表
  - markAlertAsRead() - 标记告警为已读
  - checkAbnormalLogin() - 异常登录检测
  - updateDeviceTokenId() - 更新设备关联的 tokenId

#### 控制器
- **DeviceController.java** - 设备管理接口
  - GET /api/device/list - 获取设备列表
  - POST /api/device/kick/{deviceId} - 踢出指定设备
  - POST /api/device/kick-all - 踢出所有其他设备
  - POST /api/device/logout - 当前设备登出
  - GET /api/device/alerts - 获取登录告警列表
  - POST /api/device/alerts/{alertId}/read - 标记告警为已读

#### 修改的核心文件
- **JwtUtil.java** - 新增功能：
  - generateToken(userId, deviceId) - 生成带设备信息的 token
  - getDeviceIdFromToken() - 从 token 解析设备ID
  - getTokenIdFromToken() - 从 token 解析 tokenId（jti）
  - getExpirationFromToken() - 获取 token 过期时间
  - getExpireTime() - 获取配置的过期时间

- **TokenInterceptor.java** - 集成：
  - Token 黑名单检查
  - 设备 ID 和 Token ID 解析并存入 request 属性
  - 自动更新设备最后活跃时间

- **AuthController.java** - 登录时：
  - 记录设备信息（IP、User-Agent、设备名、设备类型）
  - 注册设备到 Redis
  - 检测异常登录（异地登录）
  - 返回 deviceId 给客户端

### 3. 技术实现细节

#### Redis Key 设计
- `user:devices:{userId}` - Hash 结构，存储用户的所有设备
- `user:alerts:{userId}` - Hash 结构，存储用户的登录告警
- `user:last_ip:{userId}` - String 结构，存储用户上次登录 IP
- `token:blacklist:{tokenId}` - String 结构，黑名单 token

#### 配置参数（application.yml）
```yaml
hugmom:
  device:
    max-devices-per-user: 10  # 单用户最大设备数
    active-timeout: 1800000   # 设备活跃超时时间（30分钟）
  token:
    expire-time: 604800000    # 7天
```

### 4. 编译验证
- 编译成功，无错误

## 功能总结
✅ 多设备同时登录支持（最多10个设备/用户）  
✅ 设备列表管理（设备名、登录时间、最后活跃时间、IP、位置）  
✅ 远程踢出指定设备  
✅ 批量踢出所有其他设备  
✅ Token 主动吊销的 Redis 黑名单机制  
✅ 异常登录检测（异地登录告警）  
✅ 用户主动登出功能  
✅ 设备最后活跃时间自动更新  
