# VB100 系统维护模式

## 项目概述

VB100系统维护模式是一个Android系统级应用，为VeriFone VB100设备提供远程维护和管理功能。该应用通过IP网络和串口两种传输方式，使用JSON-RPC 2.0协议提供统一的远程调用接口。

## 核心特性

### 🚀 系统级功能
- **设备重启** - 支持软重启和硬重启
- **网络管理** - WiFi配置、网络状态查询
- **蓝牙管理** - 蓝牙开关、设备配对
- **存储管理** - 文件系统操作、存储清理
- **系统信息** - 硬件信息、软件版本查询
- **维护模式** - 进入/退出维护模式状态

### 🌐 双传输层支持
- **IP传输** - 基于TCP的JSON-RPC 2.0服务器
- **串口传输** - STX/ETX/LRC/DLE协议栈

### 🔧 开机自启
- 系统启动后自动运行后台服务
- 支持维护模式按键触发

## 系统架构

```
┌─────────────────────────────────────────────────────────┐
│                    VB100 维护模式系统                      │
├─────────────────────────────────────────────────────────┤
│  MaintenanceService (后台服务)                           │
│  ├── MaintenanceModeManager (维护模式管理)                │
│  ├── JsonRpcServer (IP传输层)                           │
│  ├── SerialListener (串口传输层)                         │
│  ├── RpcMethodRegistry (RPC方法注册)                     │
│  └── NativeFunctions (业务逻辑)                          │
├─────────────────────────────────────────────────────────┤
│  传输层协议                                              │
│  ├── IP: JSON-RPC 2.0 over TCP                         │
│  └── 串口: STX/ETX/LRC/DLE + JSON-RPC                   │
├─────────────────────────────────────────────────────────┤
│  系统权限                                               │
│  ├── 网络管理权限                                        │
│  ├── 蓝牙管理权限                                        │
│  ├── 存储访问权限                                        │
│  ├── USB设备权限                                        │
│  └── 系统级权限 (需要平台签名)                            │
└─────────────────────────────────────────────────────────┘
```

## 快速开始

### 环境要求
- Android SDK 21+ (Android 5.0+)
- 目标SDK 33 (Android 13)
- Kotlin 1.8.10+
- Gradle 8.0+

### 编译构建

```bash
# 克隆项目
git clone <repository-url>
cd sysMntcMode

# 编译Debug版本
./gradlew assembleDebug

# 编译Release版本
./gradlew assembleRelease
```

### 安装部署

#### 开发环境
```bash
# 安装Debug版本
adb install app/build/outputs/apk/debug/app-debug.apk
```

#### 生产环境
```bash
# 1. 使用平台签名重新签名APK
jarsigner -verbose -sigalg SHA1withRSA -digestalg SHA1 \
    -keystore platform.keystore \
    -storepass platform \
    app-release.apk platform

# 2. 推送到系统分区
adb push app-release-signed.apk /system/priv-app/sysMntcMode/
adb shell chmod 644 /system/priv-app/sysMntcMode/sysMntcMode.apk

# 3. 重启设备
adb reboot
```

## 使用方法

### IP方式连接
```bash
# 默认监听端口: 8080
telnet <device-ip> 8080

# 发送JSON-RPC请求
{"jsonrpc":"2.0","method":"getSystemInfo","id":1}
```

### 串口方式连接
```bash
# 连接串口设备 (波特率: 115200)
# 发送格式: STX + JSON-RPC + ETX + LRC
```

## API文档

### 系统信息
```json
// 获取系统信息
{"jsonrpc":"2.0","method":"getSystemInfo","id":1}

// 响应
{
  "jsonrpc":"2.0",
  "result":{
    "deviceModel":"VB100",
    "androidVersion":"13",
    "kernelVersion":"5.4.0",
    "buildNumber":"VB100-1.0.0"
  },
  "id":1
}
```

### 网络管理
```json
// 获取网络状态
{"jsonrpc":"2.0","method":"getNetworkStatus","id":2}

// 配置WiFi
{
  "jsonrpc":"2.0",
  "method":"configureWifi",
  "params":{
    "ssid":"MyWiFi",
    "password":"password123",
    "security":"WPA2"
  },
  "id":3
}
```

### 设备控制
```json
// 重启设备
{"jsonrpc":"2.0","method":"rebootDevice","params":{"type":"soft"},"id":4}

// 进入维护模式
{"jsonrpc":"2.0","method":"enterMaintenanceMode","id":5}
```

## 项目结构

```
sysMntcMode/
├── app/
│   ├── src/main/java/com/verifone/sysmntcmode/
│   │   ├── service/
│   │   │   └── MaintenanceService.kt          # 主服务
│   │   ├── rpc/
│   │   │   ├── JsonRpcServer.kt               # JSON-RPC服务器
│   │   │   └── RpcMethodRegistry.kt           # RPC方法注册
│   │   ├── transport/
│   │   │   └── SerialListener.kt              # 串口监听器
│   │   ├── maintenance/
│   │   │   └── MaintenanceModeManager.kt      # 维护模式管理
│   │   ├── native/
│   │   │   └── NativeFunctions.kt             # 业务逻辑
│   │   ├── receiver/
│   │   │   ├── BootReceiver.kt                # 开机接收器
│   │   │   └── MaintenanceModeReceiver.kt     # 维护模式接收器
│   │   └── MainActivity.kt                    # 主活动
│   ├── src/main/res/                          # 资源文件
│   └── src/main/AndroidManifest.xml           # 清单文件
├── docs/
│   ├── README.md                              # 项目说明
│   ├── SERIAL_PROTOCOL.md                     # 串口协议文档
│   └── IP_TRANSPORT.md                        # IP传输文档
├── SYSTEM_PERMISSIONS.md                      # 系统权限说明
└── build.gradle                               # 构建配置
```

## 开发指南

### 添加新的RPC方法
1. 在 `NativeFunctions.kt` 中实现业务逻辑
2. 在 `RpcMethodRegistry.kt` 中注册方法
3. 更新API文档

### 调试技巧
```bash
# 查看服务状态
adb shell dumpsys activity services com.verifone.sysmntcmode

# 查看日志
adb logcat -s MaintenanceService

# 检查权限
adb shell dumpsys package com.verifone.sysmntcmode | grep permission
```

## 安全注意事项

⚠️ **重要提醒**
- 本应用需要系统级权限，仅适用于受信任的环境
- 生产环境必须使用平台签名
- 所有远程操作都会记录详细日志
- 建议在防火墙保护的网络环境中使用

## 故障排除

### 常见问题
1. **服务无法启动** - 检查系统权限和签名
2. **IP连接失败** - 确认防火墙设置和端口占用
3. **串口通信异常** - 检查USB权限和设备连接
4. **维护模式无响应** - 查看系统日志排查问题

### 日志分析
```bash
# 查看详细日志
adb logcat -s MaintenanceService JsonRpcServer SerialListener

# 导出日志文件
adb logcat -d > maintenance_log.txt
```

## 版本历史

### v1.0.0 (2024-01-19)
- ✅ 实现基础维护模式功能
- ✅ 支持IP和串口双传输层
- ✅ 完整的JSON-RPC 2.0协议支持
- ✅ 系统级权限配置
- ✅ 开机自启功能

## 许可证

本项目为VeriFone内部项目，版权所有。

## 联系方式

如有技术问题，请联系开发团队。