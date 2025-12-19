# 系统权限和签名要求

## 概述

本应用需要系统级权限来执行维护模式操作，包括设备重启、网络配置、蓝牙管理等功能。

## 权限列表

### 标准权限
- `REBOOT` - 设备重启
- `ACCESS_WIFI_STATE` / `CHANGE_WIFI_STATE` - WiFi状态管理
- `ACCESS_NETWORK_STATE` / `CHANGE_NETWORK_STATE` - 网络状态管理
- `BLUETOOTH` / `BLUETOOTH_ADMIN` / `BLUETOOTH_CONNECT` - 蓝牙管理
- `INTERNET` - 网络访问
- `POST_NOTIFICATIONS` - 通知权限
- `RECEIVE_BOOT_COMPLETED` - 开机自启
- `FOREGROUND_SERVICE` - 前台服务
- `WAKE_LOCK` - 保持唤醒
- `WRITE_EXTERNAL_STORAGE` / `READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` - 存储访问
- `WRITE_SETTINGS` - 系统设置修改
- `SYSTEM_ALERT_WINDOW` - 系统窗口显示

### USB权限
- `USB_PERMISSION` - USB设备访问
- `android.hardware.usb.host` - USB主机模式

### 系统级权限（需要平台签名）
- `DEVICE_POWER` - 设备电源管理
- `SHUTDOWN` - 系统关机
- `MASTER_CLEAR` - 恢复出厂设置

## 签名配置

### 开发环境
- 使用 `debug.keystore` 进行调试签名
- 密钥库密码: `android`
- 密钥别名: `androiddebugkey`
- 密钥密码: `android`

### 生产环境
- 需要使用平台签名 (`platform.keystore`)
- 必须与系统ROM使用相同的签名密钥
- 只有系统级应用才能获得受保护的权限

## 部署要求

### 系统应用安装
1. 将APK推送到 `/system/app/` 或 `/system/priv-app/` 目录
2. 设置正确的权限: `chmod 644`
3. 重启设备使权限生效

### 平台签名
```bash
# 使用平台密钥重新签名APK
jarsigner -verbose -sigalg SHA1withRSA -digestalg SHA1 \
    -keystore platform.keystore \
    -storepass platform \
    app-release-unsigned.apk platform

# 对齐APK
zipalign -v 4 app-release-unsigned.apk app-release-signed.apk
```

## 安全注意事项

1. **平台密钥保护**: 平台签名密钥必须严格保密，只能在受信任的构建环境中使用
2. **权限最小化**: 虽然申请了多项系统权限，但代码中应遵循最小权限原则
3. **审计日志**: 所有系统级操作都应记录详细日志用于审计
4. **版本控制**: 不要将签名密钥提交到版本控制系统

## 测试验证

### 权限检查
```bash
# 检查应用权限
adb shell dumpsys package com.verifone.sysmntcmode | grep permission

# 检查系统应用状态
adb shell pm list packages -s | grep sysmntcmode
```

### 功能测试
1. 验证开机自启功能
2. 测试维护模式进入/退出
3. 验证网络配置修改
4. 测试设备重启功能
5. 验证串口通信功能