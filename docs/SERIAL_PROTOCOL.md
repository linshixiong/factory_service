# VB100 串口传输协议文档

## 协议概述

VB100维护模式系统通过串口提供JSON-RPC 2.0服务，使用STX/ETX/LRC/DLE协议进行数据帧封装和传输。该协议确保数据完整性和可靠传输。

## 协议栈结构

```
┌─────────────────────────────────────────────────────────┐
│                   应用层                                 │
│              JSON-RPC 2.0 协议                          │
├─────────────────────────────────────────────────────────┤
│                   传输层                                 │
│            STX/ETX/LRC/DLE 协议                         │
├─────────────────────────────────────────────────────────┤
│                   物理层                                 │
│              UART 串口通信                              │
│           波特率: 115200, 8N1                           │
└─────────────────────────────────────────────────────────┘
```

## 物理层规范

### 串口参数
- **波特率**: 115200 bps
- **数据位**: 8 bits
- **停止位**: 1 bit
- **校验位**: None
- **流控制**: None

### 连接方式
- **USB转串口**: 通过USB-Serial适配器连接
- **设备检测**: 自动检测可用的串口设备
- **权限要求**: 需要USB_PERMISSION权限

## 数据链路层协议

### 协议字符定义
```kotlin
const val STX: Byte = 0x02    // Start of Text - 数据开始标志
const val ETX: Byte = 0x03    // End of Text - 数据结束标志  
const val DLE: Byte = 0x10    // Data Link Escape - 数据转义字符
```

### 数据帧格式
```
┌─────┬──────────────┬─────┬─────┐
│ STX │     DATA     │ ETX │ LRC │
└─────┴──────────────┴─────┴─────┘
  1字节   可变长度      1字节  1字节
```

#### 字段说明
- **STX (0x02)**: 数据帧开始标志
- **DATA**: 实际数据内容（JSON-RPC消息）
- **ETX (0x03)**: 数据帧结束标志
- **LRC**: 纵向冗余校验码

### 数据转义规则

为避免数据中的控制字符与协议字符冲突，使用DLE转义：

| 原始字节 | 转义后 | 说明 |
|---------|--------|------|
| 0x02 (STX) | 0x10 0x12 | DLE + (STX + 0x10) |
| 0x03 (ETX) | 0x10 0x13 | DLE + (ETX + 0x10) |
| 0x10 (DLE) | 0x10 0x20 | DLE + (DLE + 0x10) |

#### 转义算法
```kotlin
fun stuffData(data: ByteArray): ByteArray {
    val stuffed = mutableListOf<Byte>()
    for (byte in data) {
        when (byte) {
            STX -> {
                stuffed.add(DLE)
                stuffed.add((STX + 0x10).toByte())
            }
            ETX -> {
                stuffed.add(DLE)
                stuffed.add((ETX + 0x10).toByte())
            }
            DLE -> {
                stuffed.add(DLE)
                stuffed.add((DLE + 0x10).toByte())
            }
            else -> stuffed.add(byte)
        }
    }
    return stuffed.toByteArray()
}
```

### LRC校验算法

纵向冗余校验(LRC)用于检测传输错误：

```kotlin
fun calculateLRC(data: ByteArray): Byte {
    var lrc: Byte = 0
    for (byte in data) {
        lrc = (lrc xor byte).toByte()
    }
    return lrc
}
```

**校验范围**: STX + 转义后的DATA + ETX

## 状态机实现

### 接收状态定义
```kotlin
enum class ReceiveState {
    WAITING_STX,    // 等待STX
    RECEIVING_DATA, // 接收数据
    ESCAPE_NEXT,    // 处理转义字符
    WAITING_LRC     // 等待LRC校验
}
```

### 状态转换图
```
    ┌─────────────┐
    │ WAITING_STX │◄─────────────────┐
    └─────────────┘                  │
           │ 收到STX                  │
           ▼                         │
    ┌─────────────┐                  │
    │RECEIVING_   │                  │
    │    DATA     │                  │
    └─────────────┘                  │
           │ 收到DLE                  │
           ▼                         │
    ┌─────────────┐                  │
    │ ESCAPE_NEXT │                  │
    └─────────────┘                  │
           │ 收到转义数据               │
           ▼                         │
    ┌─────────────┐                  │
    │RECEIVING_   │                  │
    │    DATA     │ 收到ETX           │
    └─────────────┘─────────────────┐ │
                                   ▼ │
                            ┌─────────────┐
                            │ WAITING_LRC │
                            └─────────────┘
                                   │ 校验成功
                                   └──────────┘
```

### 数据处理流程
```kotlin
fun processByte(byte: Byte) {
    when (currentState) {
        ReceiveState.WAITING_STX -> {
            if (byte == STX) {
                currentState = ReceiveState.RECEIVING_DATA
                dataBuffer.clear()
                dataBuffer.add(STX)
            }
        }
        
        ReceiveState.RECEIVING_DATA -> {
            dataBuffer.add(byte)
            when (byte) {
                ETX -> currentState = ReceiveState.WAITING_LRC
                DLE -> currentState = ReceiveState.ESCAPE_NEXT
            }
        }
        
        ReceiveState.ESCAPE_NEXT -> {
            val unescapedByte = (byte - 0x10).toByte()
            receivedData.add(unescapedByte)
            dataBuffer.add(byte)
            currentState = ReceiveState.RECEIVING_DATA
        }
        
        ReceiveState.WAITING_LRC -> {
            val expectedLRC = calculateLRC(dataBuffer.toByteArray())
            if (byte == expectedLRC) {
                processCompleteFrame(receivedData.toByteArray())
            }
            resetReceiver()
        }
    }
}
```

## JSON-RPC消息格式

### 请求消息
```json
{
    "jsonrpc": "2.0",
    "method": "methodName",
    "params": {
        "param1": "value1",
        "param2": "value2"
    },
    "id": 1
}
```

### 响应消息
```json
{
    "jsonrpc": "2.0",
    "result": {
        "data": "response_data"
    },
    "id": 1
}
```

### 错误响应
```json
{
    "jsonrpc": "2.0",
    "error": {
        "code": -32600,
        "message": "Invalid Request"
    },
    "id": 1
}
```

## 传输示例

### 发送请求
```
原始JSON: {"jsonrpc":"2.0","method":"getSystemInfo","id":1}

1. 转义处理: (无需转义)
2. 计算LRC: STX + DATA + ETX = 0x02 + JSON + 0x03
3. 组装帧: 0x02 + JSON + 0x03 + LRC

实际发送:
02 7B 22 6A 73 6F 6E 72 70 63 22 3A 22 32 2E 30 22 2C 22 6D 65 74 68 6F 64 22 3A 22 67 65 74 53 79 73 74 65 6D 49 6E 66 6F 22 2C 22 69 64 22 3A 31 7D 03 XX
```

### 接收响应
```
接收数据:
02 7B 22 6A 73 6F 6E 72 70 63 22 3A 22 32 2E 30 22 2C 22 72 65 73 75 6C 74 22 3A 7B 22 64 65 76 69 63 65 4D 6F 64 65 6C 22 3A 22 56 42 31 30 30 22 7D 2C 22 69 64 22 3A 31 7D 03 XX

1. 检测STX (0x02)
2. 接收数据直到ETX (0x03)
3. 验证LRC校验码
4. 解析JSON响应
```

## 错误处理

### 校验失败
```kotlin
if (receivedLRC != expectedLRC) {
    Log.e(TAG, "LRC校验失败: 期望=$expectedLRC, 实际=$receivedLRC")
    sendErrorResponse(-32700, "Parse error")
    return
}
```

### 超时处理
```kotlin
// 接收超时: 5秒
private val RECEIVE_TIMEOUT = 5000L

// 如果在超时时间内未收到完整帧，重置接收器
if (System.currentTimeMillis() - lastByteTime > RECEIVE_TIMEOUT) {
    resetReceiver()
}
```

### 缓冲区溢出
```kotlin
// 最大帧长度: 4KB
private val MAX_FRAME_SIZE = 4096

if (dataBuffer.size > MAX_FRAME_SIZE) {
    Log.e(TAG, "数据帧过长，重置接收器")
    resetReceiver()
}
```

## 性能优化

### 缓冲区管理
- 使用循环缓冲区减少内存分配
- 预分配固定大小的字节数组
- 及时清理已处理的数据

### 并发处理
- 接收线程专门处理串口数据
- 处理线程负责JSON-RPC解析
- 使用队列进行线程间通信

### 流控制
- 监控发送队列长度
- 实现背压机制防止缓冲区溢出
- 支持暂停/恢复数据接收

## 调试工具

### 日志输出
```kotlin
// 启用详细日志
private val DEBUG_PROTOCOL = true

if (DEBUG_PROTOCOL) {
    Log.d(TAG, "发送帧: ${data.toHexString()}")
    Log.d(TAG, "接收帧: ${frame.toHexString()}")
    Log.d(TAG, "LRC校验: 期望=$expected, 实际=$actual")
}
```

### 协议分析器
```bash
# 使用串口监控工具
minicom -D /dev/ttyUSB0 -b 115200

# 十六进制查看器
hexdump -C serial_data.bin
```

## 兼容性说明

### 硬件兼容性
- 支持标准USB转串口适配器
- 兼容FTDI、CP2102、CH340等芯片
- 自动检测串口设备

### 软件兼容性
- Android 5.0+ (API Level 21+)
- 需要USB Host模式支持
- 需要USB_PERMISSION权限

## 安全考虑

### 数据完整性
- LRC校验确保数据传输正确性
- 超时机制防止死锁
- 缓冲区溢出保护

### 访问控制
- USB权限验证
- 设备白名单机制
- 操作日志记录

## 故障排除

### 常见问题

1. **串口无法打开**
   - 检查USB权限
   - 确认设备连接
   - 验证驱动程序

2. **数据传输错误**
   - 检查波特率设置
   - 验证线缆连接
   - 查看LRC校验日志

3. **JSON解析失败**
   - 检查数据转义
   - 验证帧完整性
   - 查看原始数据日志

### 诊断命令
```bash
# 查看USB设备
adb shell lsusb

# 检查串口权限
adb shell ls -l /dev/ttyUSB*

# 查看应用日志
adb logcat -s SerialListener
```