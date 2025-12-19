# VB100 生物识别模块架构流程图

## 系统架构流程图

```mermaid
flowchart TD
    %% PC端
    subgraph PC ["PC (Windows/Linux)"]
        User["用户输入命令"]
        CLI["vfiblomgr.py\n命令行工具"]
        ArgParser["参数解析"]
        JSONBuilder["JSON-RPC\n请求构建"]
    end

    %% 传输层
    subgraph Transport ["传输层"]
        IPTransport["IP传输\nTCP:22222"]
        SerialTransport["串口传输\n数据封装/解包"]
    end

    %% Android设备端
    subgraph Android ["Biometric Module (Android)"]
        subgraph APK ["sysMntcMode.apk"]
            MainService["MaintenanceService\n后台服务"]
            ModeManager["维护模式\n状态管理"]
            IPListener["IP监听线程"]
            SerialListener["串口监听线程"]
            RPCServer["JSON-RPC Server\n请求解析"]
            NativeFunctions["NativeFunctions\n业务逻辑"]
        end
        
        subgraph SystemLayer ["系统层"]
            AndroidAPI["Android System APIs"]
            VFIAPI["VFI Internal APIs"]
            Hardware["硬件接口"]
        end
    end

    %% 数据流
    User --> CLI
    CLI --> ArgParser
    ArgParser --> JSONBuilder
    
    JSONBuilder -->|IP连接| IPTransport
    JSONBuilder -->|串口连接| SerialTransport
    
    IPTransport --> IPListener
    SerialTransport --> SerialListener
    
    IPListener --> RPCServer
    SerialListener --> RPCServer
    
    RPCServer --> NativeFunctions
    
    NativeFunctions --> AndroidAPI
    NativeFunctions --> VFIAPI
    NativeFunctions --> Hardware
    
    %% 响应流
    AndroidAPI --> NativeFunctions
    VFIAPI --> NativeFunctions
    Hardware --> NativeFunctions
    
    NativeFunctions --> RPCServer
    RPCServer --> IPListener
    RPCServer --> SerialListener
    
    IPListener --> IPTransport
    SerialListener --> SerialTransport
    
    IPTransport -->|响应| CLI
    SerialTransport -->|响应| CLI
    
    CLI --> User
    
    %% 维护模式控制
    ModeManager -.->|控制| IPListener
    ModeManager -.->|控制| SerialListener
    MainService -.->|管理| ModeManager
    
    %% 样式
    classDef pcStyle fill:#e1f5fe,stroke:#01579b,stroke-width:2px
    classDef transportStyle fill:#f3e5f5,stroke:#4a148c,stroke-width:2px
    classDef androidStyle fill:#e8f5e8,stroke:#1b5e20,stroke-width:2px
    classDef systemStyle fill:#fff3e0,stroke:#e65100,stroke-width:2px
    
    class User,CLI,ArgParser,JSONBuilder pcStyle
    class IPTransport,SerialTransport transportStyle
    class MainService,ModeManager,IPListener,SerialListener,RPCServer,NativeFunctions androidStyle
    class AndroidAPI,VFIAPI,Hardware systemStyle
```

## 详细工作流程

### 1. 命令执行流程

```mermaid
sequenceDiagram
    participant U as 用户
    participant C as CLI工具
    participant T as 传输层
    participant S as RPC服务器
    participant N as 原生功能
    participant A as 系统API
    
    U->>C: 执行vfiblomgr命令
    C->>C: 解析命令行参数
    C->>C: 构建JSON-RPC请求
    C->>T: 发送请求(IP/串口)
    T->>S: 传递JSON请求
    S->>S: 解析JSON-RPC
    S->>N: 调用对应方法
    N->>A: 执行系统调用
    A-->>N: 返回执行结果
    N-->>S: 返回处理结果
    S->>S: 构建JSON-RPC响应
    S-->>T: 发送响应
    T-->>C: 传递响应
    C->>C: 解析响应
    C-->>U: 显示结果
```

### 2. 维护模式状态转换

```mermaid
stateDiagram-v2
    [*] --> Normal : 设备启动
    Normal --> Maintenance : 长按维护按键
    Maintenance --> Normal : 再次按键/重启
    Maintenance --> [*] : 设备关机
    
    state Normal {
        [*] --> BiometricActive
        BiometricActive : 生物识别功能运行
        BiometricActive : LED正常状态
    }
    
    state Maintenance {
        [*] --> ServicesStarted
        ServicesStarted : IP监听启动
        ServicesStarted : 串口监听启动
        ServicesStarted : LED蓝色常亮
        ServicesStarted : 生物识别停止
    }
```

### 3. 数据传输协议

#### IP传输协议
```mermaid
flowchart LR
    subgraph Client ["客户端"]
        JSONReq["JSON-RPC请求"]
    end
    
    subgraph Network ["网络传输"]
        TCP["TCP Socket\n端口:22222"]
    end
    
    subgraph Server ["服务端"]
        JSONResp["JSON-RPC响应"]
    end
    
    JSONReq -->|直接发送| TCP
    TCP -->|直接接收| JSONResp
    JSONResp -->|直接发送| TCP
    TCP -->|直接接收| JSONReq
```

#### 串口传输协议
```mermaid
flowchart LR
    subgraph Client ["客户端"]
        JSON1["JSON-RPC"]
        Escape1["数据转义"]
        Frame1["帧封装\nSTX+数据+ETX+LRC"]
    end
    
    subgraph Serial ["串口传输"]
        UART["UART通信"]
    end
    
    subgraph Server ["服务端"]
        Frame2["帧解析"]
        Unescape2["数据还原"]
        JSON2["JSON-RPC"]
    end
    
    JSON1 --> Escape1
    Escape1 --> Frame1
    Frame1 --> UART
    UART --> Frame2
    Frame2 --> Unescape2
    Unescape2 --> JSON2
```

## 关键组件说明

### PC端组件
- **vfiblomgr.py**: 主命令行工具，负责用户交互和请求发送
- **参数解析**: 处理命令行参数，确定操作类型和连接方式
- **JSON-RPC构建**: 根据操作构建标准的JSON-RPC 2.0请求

### 传输层组件
- **IP传输**: 基于TCP的网络通信，简单直接
- **串口传输**: 基于UART的串行通信，包含数据转义和校验

### Android端组件
- **MaintenanceService**: 核心后台服务，管理整个维护模式
- **维护模式管理**: 处理模式切换和状态控制
- **监听线程**: 分别处理IP和串口的数据接收
- **JSON-RPC服务器**: 解析请求并分发到对应的处理函数
- **原生功能接口**: 实现具体的业务逻辑和系统调用

### 系统层组件
- **Android APIs**: 标准Android系统接口
- **VFI APIs**: Verifone内部专用接口
- **硬件接口**: 直接的硬件控制接口

这个流程图清晰地展示了VB100系统的完整架构和数据流向，便于理解和开发。