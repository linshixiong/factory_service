# VB100 CLI 管理工具 (vfiblomgr)

## 概述

`vfiblomgr` 是一个 Python 命令行工具，用于与 VB100 生物识别模块的维护模式 APK 进行交互。该工具支持串口和 IP 网络连接，使用 JSON-RPC 2.0 协议进行通信。

## 安装依赖

```bash
pip install -r requirements.txt
```

## 使用方法

### 基本语法

```bash
python vfiblomgr.py [选项]
```

### 连接选项

#### 串口连接
```bash
# 使用默认串口和波特率
python vfiblomgr.py --serial

# 指定串口和波特率
python vfiblomgr.py --serial COM3 115200
```

#### IP 连接
```bash
# TCP 连接
python vfiblomgr.py --ip 192.168.1.100:8080

# HTTP 连接
python vfiblomgr.py --ip 192.168.1.100:8081

# WebSocket 连接
python vfiblomgr.py --ip 192.168.1.100:8082
```

### 基本命令

#### 系统信息
```bash
# 获取系统信息
python vfiblomgr.py --serial --info

# 详细模式
python vfiblomgr.py --serial --info --verbose
```

#### 系统控制
```bash
# 恢复出厂设置
python vfiblomgr.py --serial --factory_reset

# 重启设备
python vfiblomgr.py --serial --reboot
```

#### 密钥管理
```bash
# 开始授权密钥加载
python vfiblomgr.py --serial --wkload

# 列出已安装的授权密钥
python vfiblomgr.py --serial --wklist
```

### 网络配置

#### 获取网络信息
```bash
# 获取所有网络接口信息
python vfiblomgr.py --ip 192.168.1.100:8081 --network
```

#### 以太网配置
```bash
# 启用 DHCP
python vfiblomgr.py --serial --eth dhcp yes

# 设置静态 IP
python vfiblomgr.py --serial --eth dhcp no
python vfiblomgr.py --serial --eth ipaddr 192.168.1.100
python vfiblomgr.py --serial --eth gwaddr 192.168.1.1
python vfiblomgr.py --serial --eth netmask 255.255.255.0
python vfiblomgr.py --serial --eth dns1 8.8.8.8
```

#### Wi-Fi 配置
```bash
# 扫描 Wi-Fi 网络
python vfiblomgr.py --serial --wifi scan

# 连接到 Wi-Fi 网络
python vfiblomgr.py --serial --wifi wpa-ssid "MyNetwork"
python vfiblomgr.py --serial --wifi wpa-psk "MyPassword"
python vfiblomgr.py --serial --wifi connect "MyNetwork"

# 配置 Wi-Fi IP 设置
python vfiblomgr.py --serial --wifi dhcp no
python vfiblomgr.py --serial --wifi ipaddr 192.168.1.101
```

#### 蓝牙管理
```bash
# 扫描蓝牙设备
python vfiblomgr.py --serial --bt scan

# 列出已配对设备
python vfiblomgr.py --serial --bt list

# 取消所有配对
python vfiblomgr.py --serial --bt unpair
```

### 诊断功能

#### LED 控制
```bash
# 控制 LED（位掩码：led1=1, led2=2, led3=4, led4=8）
python vfiblomgr.py --serial --diag leds 15  # 全部开启
python vfiblomgr.py --serial --diag leds 0   # 全部关闭

# 控制照明 LED
python vfiblomgr.py --serial --diag illumination 3  # 两个照明 LED 都开启
```

#### 摄像头测试
```bash
# RGB 摄像头测试
python vfiblomgr.py --serial --diag rgbcamera

# 红外摄像头测试
python vfiblomgr.py --serial --diag ircamera
```

### 其他功能

#### USB 信息
```bash
# 获取 USB 角色信息
python vfiblomgr.py --serial --usb
```

#### 日志转储
```bash
# 转储设备日志
python vfiblomgr.py --serial --dumpLogs
```

#### Netloader 控制
```bash
# 启用 netloader
python vfiblomgr.py --serial --netloader start

# 禁用 netloader
python vfiblomgr.py --serial --netloader stop
```

#### VHQ 命令
```bash
# 执行 VHQ 命令
python vfiblomgr.py --serial --vhq "custom_command"
```

## 协议支持

### 串口协议
- 使用 STX/ETX/LRC/DLE 协议
- 默认波特率：115200
- 支持数据转义和校验

### IP 协议
- **TCP Socket**: 长度前缀 + JSON 数据
- **HTTP REST**: POST 到 `/api/rpc` 端点
- **WebSocket**: 实时双向通信

### JSON-RPC 2.0
所有通信都使用标准的 JSON-RPC 2.0 协议格式：

```json
{
  "jsonrpc": "2.0",
  "method": "getSystemInfo",
  "params": {},
  "id": 1
}
```

## 错误处理

工具包含完整的错误处理机制：
- 连接超时检测
- 协议错误恢复
- 详细的错误信息输出
- 自动重连机制（适用时）

## 日志记录

使用 `--verbose` 选项启用详细日志：
- 通信数据包跟踪
- 协议状态信息
- 错误诊断信息

## 示例脚本

### 完整配置示例
```bash
#!/bin/bash
# 配置设备网络
python vfiblomgr.py --serial COM3 --eth dhcp no
python vfiblomgr.py --serial COM3 --eth ipaddr 192.168.1.100
python vfiblomgr.py --serial COM3 --eth gwaddr 192.168.1.1
python vfiblomgr.py --serial COM3 --eth netmask 255.255.255.0
python vfiblomgr.py --serial COM3 --eth dns1 8.8.8.8

# 验证配置
python vfiblomgr.py --ip 192.168.1.100:8081 --network --verbose
```

## 注意事项

1. 确保设备处于维护模式
2. 串口连接时确保没有其他程序占用端口
3. IP 连接时确保网络连通性
4. 某些命令可能需要设备重启才能生效
5. 使用 `--verbose` 选项进行故障排除

## 故障排除

### 连接问题
- 检查串口是否被其他程序占用
- 验证 IP 地址和端口是否正确
- 确认防火墙设置

### 协议问题
- 使用 `--verbose` 查看详细通信日志
- 检查设备是否处于维护模式
- 验证 JSON-RPC 请求格式

### 性能问题
- 调整超时设置
- 检查网络延迟
- 监控设备资源使用情况