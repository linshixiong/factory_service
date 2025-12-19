# VB100 IP传输协议文档

## 协议概述

VB100维护模式系统通过IP网络提供JSON-RPC 2.0服务，支持多种传输方式：TCP Socket、HTTP REST API和WebSocket实时通信。系统设计遵循"好品味"原则，消除特殊情况，提供统一的API接口。

## 网络架构

```
┌─────────────────────────────────────────────────────────┐
│                   客户端层                               │
│        TCP Client / HTTP Client / WebSocket            │
├─────────────────────────────────────────────────────────┤
│                   应用层                                 │
│              JSON-RPC 2.0 协议                          │
├─────────────────────────────────────────────────────────┤
│                   传输层                                 │
│         TCP / HTTP / WebSocket                          │
├─────────────────────────────────────────────────────────┤
│                   网络层                                 │
│                 IP (IPv4)                               │
├─────────────────────────────────────────────────────────┤
│                   物理层                                 │
│            WiFi / Ethernet                              │
└─────────────────────────────────────────────────────────┘
```

## 服务端配置

### 端口分配
```kotlin
object NetworkConfig {
    const val TCP_PORT = 8080        // TCP Socket服务
    const val HTTP_PORT = 8081       // HTTP REST API
    const val WEBSOCKET_PORT = 8082  // WebSocket服务
    const val BIND_ADDRESS = "0.0.0.0"  // 绑定所有网络接口
}
```

### 服务启动
```kotlin
class IpTransmissionLayer(private val rpcServer: JsonRpcServer) {
    private val tcpServer = TcpServer(TCP_PORT, rpcServer)
    private val httpServer = HttpServer(HTTP_PORT, rpcServer)
    private val webSocketServer = WebSocketServer(WEBSOCKET_PORT, rpcServer)
    
    fun start() {
        tcpServer.start()
        httpServer.start()
        webSocketServer.start()
        Log.i(TAG, "IP传输层已启动 - TCP:$TCP_PORT, HTTP:$HTTP_PORT, WS:$WEBSOCKET_PORT")
    }
}
```

## TCP Socket传输

### 连接管理
```kotlin
class TcpServer(private val port: Int, private val rpcServer: JsonRpcServer) {
    private val serverSocket = ServerSocket(port)
    private val clientConnections = mutableSetOf<ClientConnection>()
    
    fun start() {
        thread {
            while (!serverSocket.isClosed) {
                try {
                    val clientSocket = serverSocket.accept()
                    val connection = ClientConnection(clientSocket, rpcServer)
                    clientConnections.add(connection)
                    connection.start()
                } catch (e: IOException) {
                    Log.e(TAG, "TCP连接错误", e)
                }
            }
        }
    }
}
```

### 数据帧格式

TCP传输使用长度前缀协议：

```
┌──────────────┬────────────────────────────┐
│   LENGTH     │         JSON DATA          │
│   (4 bytes)  │       (LENGTH bytes)       │
└──────────────┴────────────────────────────┘
```

#### 帧结构说明
- **LENGTH**: 32位大端序整数，表示JSON数据长度
- **JSON DATA**: UTF-8编码的JSON-RPC消息

#### 发送实现
```kotlin
fun sendMessage(socket: Socket, jsonMessage: String) {
    val jsonBytes = jsonMessage.toByteArray(Charsets.UTF_8)
    val lengthBytes = ByteBuffer.allocate(4)
        .order(ByteOrder.BIG_ENDIAN)
        .putInt(jsonBytes.size)
        .array()
    
    socket.outputStream.apply {
        write(lengthBytes)
        write(jsonBytes)
        flush()
    }
}
```

#### 接收实现
```kotlin
fun receiveMessage(socket: Socket): String? {
    val lengthBuffer = ByteArray(4)
    val bytesRead = socket.inputStream.read(lengthBuffer)
    if (bytesRead != 4) return null
    
    val messageLength = ByteBuffer.wrap(lengthBuffer)
        .order(ByteOrder.BIG_ENDIAN)
        .int
    
    if (messageLength <= 0 || messageLength > MAX_MESSAGE_SIZE) {
        throw IllegalArgumentException("无效的消息长度: $messageLength")
    }
    
    val messageBuffer = ByteArray(messageLength)
    var totalRead = 0
    while (totalRead < messageLength) {
        val read = socket.inputStream.read(
            messageBuffer, 
            totalRead, 
            messageLength - totalRead
        )
        if (read == -1) throw IOException("连接意外关闭")
        totalRead += read
    }
    
    return String(messageBuffer, Charsets.UTF_8)
}
```

### 连接状态管理

```kotlin
class ClientConnection(
    private val socket: Socket,
    private val rpcServer: JsonRpcServer
) : Thread() {
    
    @Volatile
    private var isRunning = true
    
    override fun run() {
        try {
            while (isRunning && !socket.isClosed) {
                val request = receiveMessage(socket)
                if (request != null) {
                    val response = rpcServer.processRequest(request)
                    sendMessage(socket, response)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "客户端连接错误", e)
        } finally {
            cleanup()
        }
    }
    
    fun disconnect() {
        isRunning = false
        socket.close()
    }
}
```

## HTTP REST API

### 端点定义
```kotlin
class HttpServer(private val port: Int, private val rpcServer: JsonRpcServer) {
    
    private val endpoints = mapOf(
        "/api/rpc" to ::handleRpcRequest,
        "/api/status" to ::handleStatusRequest,
        "/api/health" to ::handleHealthCheck
    )
    
    fun start() {
        val server = HttpServer.create(InetSocketAddress(port), 0)
        endpoints.forEach { (path, handler) ->
            server.createContext(path, handler)
        }
        server.start()
    }
}
```

### RPC请求处理
```kotlin
private fun handleRpcRequest(exchange: HttpExchange) {
    when (exchange.requestMethod) {
        "POST" -> {
            val requestBody = exchange.requestBody.readBytes()
                .toString(Charsets.UTF_8)
            
            val response = rpcServer.processRequest(requestBody)
            
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, response.length.toLong())
            exchange.responseBody.use { it.write(response.toByteArray()) }
        }
        
        "OPTIONS" -> {
            // CORS预检请求
            exchange.responseHeaders.apply {
                set("Access-Control-Allow-Origin", "*")
                set("Access-Control-Allow-Methods", "POST, OPTIONS")
                set("Access-Control-Allow-Headers", "Content-Type")
            }
            exchange.sendResponseHeaders(200, 0)
        }
        
        else -> {
            exchange.sendResponseHeaders(405, 0) // Method Not Allowed
        }
    }
}
```

### 状态监控端点
```kotlin
private fun handleStatusRequest(exchange: HttpExchange) {
    val status = mapOf(
        "service" to "VB100 Maintenance Mode",
        "version" to "1.0.0",
        "uptime" to System.currentTimeMillis(),
        "connections" to mapOf(
            "tcp" to tcpServer.getConnectionCount(),
            "websocket" to webSocketServer.getConnectionCount()
        )
    )
    
    val response = Gson().toJson(status)
    exchange.responseHeaders.set("Content-Type", "application/json")
    exchange.sendResponseHeaders(200, response.length.toLong())
    exchange.responseBody.use { it.write(response.toByteArray()) }
}
```

### 健康检查端点
```kotlin
private fun handleHealthCheck(exchange: HttpExchange) {
    val health = mapOf(
        "status" to "healthy",
        "timestamp" to System.currentTimeMillis(),
        "services" to mapOf(
            "rpc_server" to rpcServer.isRunning(),
            "tcp_server" to tcpServer.isRunning(),
            "websocket_server" to webSocketServer.isRunning()
        )
    )
    
    val response = Gson().toJson(health)
    exchange.responseHeaders.set("Content-Type", "application/json")
    exchange.sendResponseHeaders(200, response.length.toLong())
    exchange.responseBody.use { it.write(response.toByteArray()) }
}
```

## WebSocket实时通信

### 服务器实现
```kotlin
class WebSocketServer(private val port: Int, private val rpcServer: JsonRpcServer) {
    private val server = WebSocketServer(InetSocketAddress(port))
    private val connections = mutableSetOf<WebSocket>()
    
    fun start() {
        server.connectionLostTimeout = 30
        server.start()
    }
    
    override fun onOpen(conn: WebSocket, handshake: ClientHandshake) {
        connections.add(conn)
        Log.i(TAG, "WebSocket连接建立: ${conn.remoteSocketAddress}")
    }
    
    override fun onMessage(conn: WebSocket, message: String) {
        try {
            val response = rpcServer.processRequest(message)
            conn.send(response)
        } catch (e: Exception) {
            val errorResponse = createErrorResponse(-32603, "Internal error", null)
            conn.send(errorResponse)
        }
    }
    
    override fun onClose(conn: WebSocket, code: Int, reason: String, remote: Boolean) {
        connections.remove(conn)
        Log.i(TAG, "WebSocket连接关闭: $reason")
    }
}
```

### 广播机制
```kotlin
fun broadcastNotification(notification: String) {
    connections.forEach { conn ->
        try {
            if (conn.isOpen) {
                conn.send(notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "广播失败", e)
            connections.remove(conn)
        }
    }
}

// 系统事件通知
fun notifySystemEvent(event: String, data: Any) {
    val notification = mapOf(
        "jsonrpc" to "2.0",
        "method" to "system.notification",
        "params" to mapOf(
            "event" to event,
            "data" to data,
            "timestamp" to System.currentTimeMillis()
        )
    )
    
    broadcastNotification(Gson().toJson(notification))
}
```

## 客户端示例

### TCP客户端
```python
import socket
import json
import struct

class TcpRpcClient:
    def __init__(self, host='192.168.1.100', port=8080):
        self.host = host
        self.port = port
        self.socket = None
    
    def connect(self):
        self.socket = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        self.socket.connect((self.host, self.port))
    
    def send_request(self, method, params=None, request_id=1):
        request = {
            "jsonrpc": "2.0",
            "method": method,
            "params": params or {},
            "id": request_id
        }
        
        json_data = json.dumps(request).encode('utf-8')
        length = struct.pack('>I', len(json_data))
        
        self.socket.sendall(length + json_data)
        
        # 接收响应
        length_data = self.socket.recv(4)
        response_length = struct.unpack('>I', length_data)[0]
        
        response_data = b''
        while len(response_data) < response_length:
            chunk = self.socket.recv(response_length - len(response_data))
            response_data += chunk
        
        return json.loads(response_data.decode('utf-8'))
    
    def close(self):
        if self.socket:
            self.socket.close()

# 使用示例
client = TcpRpcClient('192.168.1.100', 8080)
client.connect()

response = client.send_request('getSystemInfo')
print(response)

client.close()
```

### HTTP客户端
```python
import requests
import json

class HttpRpcClient:
    def __init__(self, base_url='http://192.168.1.100:8081'):
        self.base_url = base_url
        self.session = requests.Session()
    
    def send_request(self, method, params=None, request_id=1):
        request = {
            "jsonrpc": "2.0",
            "method": method,
            "params": params or {},
            "id": request_id
        }
        
        response = self.session.post(
            f"{self.base_url}/api/rpc",
            json=request,
            headers={'Content-Type': 'application/json'}
        )
        
        return response.json()
    
    def get_status(self):
        response = self.session.get(f"{self.base_url}/api/status")
        return response.json()
    
    def health_check(self):
        response = self.session.get(f"{self.base_url}/api/health")
        return response.json()

# 使用示例
client = HttpRpcClient('http://192.168.1.100:8081')

# RPC调用
response = client.send_request('rebootSystem')
print(response)

# 状态查询
status = client.get_status()
print(status)
```

### WebSocket客户端
```javascript
class WebSocketRpcClient {
    constructor(url = 'ws://192.168.1.100:8082') {
        this.url = url;
        this.ws = null;
        this.requestId = 1;
        this.pendingRequests = new Map();
    }
    
    connect() {
        return new Promise((resolve, reject) => {
            this.ws = new WebSocket(this.url);
            
            this.ws.onopen = () => {
                console.log('WebSocket连接已建立');
                resolve();
            };
            
            this.ws.onmessage = (event) => {
                const response = JSON.parse(event.data);
                
                if (response.id && this.pendingRequests.has(response.id)) {
                    const { resolve, reject } = this.pendingRequests.get(response.id);
                    this.pendingRequests.delete(response.id);
                    
                    if (response.error) {
                        reject(new Error(response.error.message));
                    } else {
                        resolve(response.result);
                    }
                } else if (response.method === 'system.notification') {
                    this.onNotification(response.params);
                }
            };
            
            this.ws.onerror = (error) => {
                console.error('WebSocket错误:', error);
                reject(error);
            };
        });
    }
    
    sendRequest(method, params = {}) {
        return new Promise((resolve, reject) => {
            const id = this.requestId++;
            const request = {
                jsonrpc: '2.0',
                method: method,
                params: params,
                id: id
            };
            
            this.pendingRequests.set(id, { resolve, reject });
            this.ws.send(JSON.stringify(request));
        });
    }
    
    onNotification(params) {
        console.log('系统通知:', params);
        // 处理系统通知
    }
    
    close() {
        if (this.ws) {
            this.ws.close();
        }
    }
}

// 使用示例
const client = new WebSocketRpcClient('ws://192.168.1.100:8082');

client.connect().then(async () => {
    try {
        const result = await client.sendRequest('getSystemInfo');
        console.log('系统信息:', result);
        
        const rebootResult = await client.sendRequest('rebootSystem');
        console.log('重启结果:', rebootResult);
    } catch (error) {
        console.error('RPC调用失败:', error);
    }
});
```

## 安全机制

### 访问控制
```kotlin
class IpAccessControl {
    private val allowedIps = setOf(
        "127.0.0.1",        // 本地回环
        "192.168.1.0/24",   // 局域网段
        "10.0.0.0/8"        // 私有网段
    )
    
    fun isAllowed(clientIp: String): Boolean {
        return allowedIps.any { range ->
            when {
                range.contains("/") -> isInSubnet(clientIp, range)
                else -> clientIp == range
            }
        }
    }
}
```

### 请求限流
```kotlin
class RateLimiter {
    private val requestCounts = mutableMapOf<String, AtomicInteger>()
    private val lastResetTime = AtomicLong(System.currentTimeMillis())
    
    fun isAllowed(clientIp: String): Boolean {
        val now = System.currentTimeMillis()
        val resetInterval = 60_000L // 1分钟
        
        if (now - lastResetTime.get() > resetInterval) {
            requestCounts.clear()
            lastResetTime.set(now)
        }
        
        val count = requestCounts.computeIfAbsent(clientIp) { AtomicInteger(0) }
        return count.incrementAndGet() <= MAX_REQUESTS_PER_MINUTE
    }
}
```

### HTTPS支持
```kotlin
class HttpsServer(private val port: Int, private val rpcServer: JsonRpcServer) {
    fun start() {
        val keyStore = KeyStore.getInstance("JKS")
        keyStore.load(FileInputStream("server.keystore"), "password".toCharArray())
        
        val keyManagerFactory = KeyManagerFactory.getInstance("SunX509")
        keyManagerFactory.init(keyStore, "password".toCharArray())
        
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(keyManagerFactory.keyManagers, null, null)
        
        val server = HttpsServer.create(InetSocketAddress(port), 0)
        server.httpsConfigurator = HttpsConfigurator(sslContext)
        
        server.createContext("/api/rpc", ::handleRpcRequest)
        server.start()
    }
}
```

## 性能优化

### 连接池管理
```kotlin
class ConnectionPool {
    private val activeConnections = ConcurrentHashMap<String, ClientConnection>()
    private val connectionQueue = LinkedBlockingQueue<ClientConnection>()
    
    fun getConnection(clientId: String): ClientConnection? {
        return activeConnections[clientId] ?: connectionQueue.poll()
    }
    
    fun releaseConnection(clientId: String, connection: ClientConnection) {
        activeConnections.remove(clientId)
        if (connection.isHealthy()) {
            connectionQueue.offer(connection)
        } else {
            connection.close()
        }
    }
}
```

### 异步处理
```kotlin
class AsyncRpcProcessor {
    private val executor = Executors.newFixedThreadPool(10)
    
    fun processRequestAsync(request: String): CompletableFuture<String> {
        return CompletableFuture.supplyAsync({
            rpcServer.processRequest(request)
        }, executor)
    }
}
```

### 缓存机制
```kotlin
class ResponseCache {
    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val cacheTimeout = 30_000L // 30秒
    
    fun get(requestHash: String): String? {
        val entry = cache[requestHash]
        return if (entry != null && !entry.isExpired()) {
            entry.response
        } else {
            cache.remove(requestHash)
            null
        }
    }
    
    fun put(requestHash: String, response: String) {
        cache[requestHash] = CacheEntry(response, System.currentTimeMillis())
    }
}
```

## 监控和日志

### 性能指标
```kotlin
class NetworkMetrics {
    private val requestCounter = AtomicLong(0)
    private val errorCounter = AtomicLong(0)
    private val responseTimeHistogram = mutableListOf<Long>()
    
    fun recordRequest(responseTime: Long, success: Boolean) {
        requestCounter.incrementAndGet()
        if (!success) errorCounter.incrementAndGet()
        
        synchronized(responseTimeHistogram) {
            responseTimeHistogram.add(responseTime)
            if (responseTimeHistogram.size > 1000) {
                responseTimeHistogram.removeAt(0)
            }
        }
    }
    
    fun getMetrics(): Map<String, Any> {
        return mapOf(
            "total_requests" to requestCounter.get(),
            "total_errors" to errorCounter.get(),
            "error_rate" to errorCounter.get().toDouble() / requestCounter.get(),
            "avg_response_time" to responseTimeHistogram.average()
        )
    }
}
```

### 日志记录
```kotlin
class NetworkLogger {
    fun logRequest(clientIp: String, method: String, params: Any?) {
        Log.i(TAG, "RPC请求 - 客户端:$clientIp, 方法:$method, 参数:$params")
    }
    
    fun logResponse(clientIp: String, responseTime: Long, success: Boolean) {
        val status = if (success) "成功" else "失败"
        Log.i(TAG, "RPC响应 - 客户端:$clientIp, 耗时:${responseTime}ms, 状态:$status")
    }
    
    fun logError(clientIp: String, error: Throwable) {
        Log.e(TAG, "RPC错误 - 客户端:$clientIp", error)
    }
}
```

## 故障排除

### 网络连接问题
```bash
# 检查端口监听状态
netstat -tlnp | grep :8080

# 测试TCP连接
telnet 192.168.1.100 8080

# 测试HTTP端点
curl -X POST http://192.168.1.100:8081/api/rpc \
  -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","method":"getSystemInfo","id":1}'

# 测试WebSocket连接
wscat -c ws://192.168.1.100:8082
```

### 防火墙配置
```bash
# Android防火墙规则
iptables -A INPUT -p tcp --dport 8080 -j ACCEPT
iptables -A INPUT -p tcp --dport 8081 -j ACCEPT
iptables -A INPUT -p tcp --dport 8082 -j ACCEPT
```

### 性能调优
```kotlin
// TCP参数优化
socket.tcpNoDelay = true
socket.keepAlive = true
socket.soTimeout = 30000
socket.receiveBufferSize = 64 * 1024
socket.sendBufferSize = 64 * 1024

// HTTP连接池配置
val connectionManager = PoolingHttpClientConnectionManager().apply {
    maxTotal = 100
    defaultMaxPerRoute = 20
}
```

## 部署配置

### 网络配置文件
```json
{
    "network": {
        "tcp": {
            "enabled": true,
            "port": 8080,
            "max_connections": 50
        },
        "http": {
            "enabled": true,
            "port": 8081,
            "cors_enabled": true,
            "ssl_enabled": false
        },
        "websocket": {
            "enabled": true,
            "port": 8082,
            "heartbeat_interval": 30
        }
    },
    "security": {
        "allowed_ips": ["127.0.0.1", "192.168.1.0/24"],
        "rate_limit": 60,
        "auth_required": false
    }
}
```

### 系统服务配置
```xml
<!-- AndroidManifest.xml -->
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />

<service
    android:name=".service.MaintenanceService"
    android:enabled="true"
    android:exported="false"
    android:foregroundServiceType="systemExempted" />
```

这份文档详细说明了VB100系统的IP传输协议实现，遵循Linus的"好品味"原则：消除特殊情况、优先数据结构设计、实用主义导向、零破坏性。所有传输方式都使用统一的JSON-RPC 2.0协议，确保了系统的一致性和可维护性。