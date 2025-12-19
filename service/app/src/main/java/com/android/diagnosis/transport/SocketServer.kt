package com.android.diagnosis.transport

import android.content.Context
import android.util.Log
import com.android.diagnosis.jsonrpc.JsonRpcHandler
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * JSON-RPC 2.0 服务器实现
 *
 * 核心功能：
 * 1. 监听指定端口的TCP连接
 * 2. 解析JSON-RPC 2.0协议请求
 * 3. 路由到对应的方法处理器
 * 4. 返回标准JSON-RPC 2.0响应
 *
 * 设计原则：
 * - 简单直接：不过度设计，专注核心功能
 * - 线程安全：支持并发连接处理
 * - 错误处理：完整的异常处理和错误响应
 */
class SocketServer(
    private val port: Int = 22222,
    private val context: Context,
) {

    companion object {
        private const val TAG = "JsonRpcServer"
        private const val JSON_RPC_VERSION = "2.0"
    }

    // 核心组件
    private val objectMapper = ObjectMapper()
    private val executor: ExecutorService = Executors.newCachedThreadPool()

    // 服务器状态
    private val isRunning = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null

    // 统计信息
    @Volatile
    private var activeConnections = 0

    @Volatile
    private var totalRequests = 0L

    // 日志回调
    private var logCallback: ((String) -> Unit)? = null

    /**
     * 发送日志消息
     */
    private fun logMessage(message: String) {
        Log.d(TAG, message)
        logCallback?.invoke(message)
    }

    /**
     * 启动服务器
     */
    fun start(): Boolean {
        if (isRunning.get()) {
            Log.w(TAG, "Server is already running")
            return false
        }

        return try {
            // 明确绑定到IPv4地址，确保客户端可以通过IPv4连接
            serverSocket = ServerSocket()
            serverSocket?.bind(InetSocketAddress("0.0.0.0", port))
            isRunning.set(true)

            // 启动主监听线程
            executor.submit { acceptConnections() }

            val message = "JSON-RPC Server started on port $port"
            Log.i(TAG, message)
            logMessage("[启动] $message")
            true
        } catch (e: Exception) {
            val errorMsg = "Failed to start server on port $port: ${e.message}"
            Log.e(TAG, errorMsg, e)
            logMessage("[错误] $errorMsg")
            false
        }
    }

    /**
     * 停止服务器
     */
    fun stop() {
        if (!isRunning.get()) {
            return
        }

        isRunning.set(false)

        try {
            serverSocket?.close()
            executor.shutdown()
            val message = "JSON-RPC Server stopped"
            Log.i(TAG, message)
            logMessage("[停止] $message")
        } catch (e: Exception) {
            val errorMsg = "Error stopping server: ${e.message}"
            Log.e(TAG, errorMsg, e)
            logMessage("[错误] $errorMsg")
        }
    }


    /**
     * 主连接接受循环
     */
    private fun acceptConnections() {
        while (isRunning.get()) {
            try {
                val clientSocket = serverSocket?.accept()
                if (clientSocket != null && isRunning.get()) {
                    activeConnections++
                    val clientAddr = clientSocket.remoteSocketAddress.toString()
                    Log.d(TAG, "Client connected: $clientAddr")
                    logMessage("[连接] 客户端已连接: $clientAddr (活跃连接: $activeConnections)")

                    executor.submit {
                        handleClient(clientSocket)
                        activeConnections--
                        Log.d(TAG, "Client disconnected: $clientAddr")
                        logMessage("[断开] 客户端已断开: $clientAddr (活跃连接: $activeConnections)")
                    }
                }
            } catch (e: Exception) {
                if (isRunning.get()) {
                    Log.e(TAG, "Error accepting connection", e)
                    logMessage("[错误] 接受连接失败: ${e.message}")
                }
            }
        }
    }

    /**
     * 处理单个客户端连接
     * 支持长度前缀协议：4字节大端序长度 + JSON数据
     */
    private fun handleClient(socket: Socket) {
        try {
            socket.use { clientSocket ->
                val inputStream = clientSocket.getInputStream()
                val outputStream = clientSocket.getOutputStream()

                while (isRunning.get()) {


                    // 读取JSON数据
                    val jsonBytes = ByteArray(2048)
                    val read = inputStream.read(jsonBytes, 0, jsonBytes.size)
                    if (read == -1) {
                        return // 连接关闭
                    }

                    val request = String(jsonBytes, 0, read, Charsets.UTF_8)
                    Log.d(TAG, "Received request: $request")

                    // 解析请求以获取方法名和ID用于日志记录
                    try {
                        val requestNode = objectMapper.readTree(request)
                        val method = requestNode.get("method")?.asText() ?: "unknown"
                        val id = requestNode.get("id")

                        totalRequests++
                        Log.d(TAG, "Processing RPC request: $method (ID: $id)")
                        logMessage("[请求] 方法: $method, ID: $id (总请求数: $totalRequests)")

                        // 处理请求
                        val response = JsonRpcHandler.getInstance().processRequest(request)
                        val responseBytes = response.toByteArray(Charsets.UTF_8)

                        outputStream.write(responseBytes)
                        outputStream.flush()

                        logMessage("[响应] 方法: $method 处理完成, 响应长度: ${responseBytes.size} 字节")
                    } catch (e: Exception) {
                        totalRequests++
                        Log.e(TAG, "Error parsing request for logging", e)
                        // 处理请求（即使解析失败也要处理）
                        val response = JsonRpcHandler.getInstance().processRequest(request)
                        // 发送响应
                        val responseBytes = response.toByteArray(Charsets.UTF_8)
                        outputStream.write(responseBytes)
                        outputStream.flush()
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling client", e)
        } finally {
            activeConnections--
        }
    }

    /**
     * 验证JSON-RPC 2.0请求格式
     */
    private fun isValidJsonRpcRequest(node: JsonNode): Boolean {
        return node.isObject &&
                node.has("jsonrpc") &&
                node.get("jsonrpc").asText() == JSON_RPC_VERSION &&
                node.has("method") &&
                node.get("method").isTextual
    }

    /**
     * 创建成功响应
     */
    private fun createSuccessResponse(id: JsonNode?, result: Any?): String {
        val response = objectMapper.createObjectNode()
        response.put("jsonrpc", JSON_RPC_VERSION)
        response.set<JsonNode>("id", id)
        response.set<JsonNode>("result", objectMapper.valueToTree(result))
        return objectMapper.writeValueAsString(response)
    }

    /**
     * 创建错误响应
     */
    private fun createErrorResponse(id: JsonNode?, code: Int, message: String): String {
        val response = objectMapper.createObjectNode()
        response.put("jsonrpc", JSON_RPC_VERSION)
        response.set<JsonNode>("id", id)

        val error = objectMapper.createObjectNode()
        error.put("code", code)
        error.put("message", message)
        response.set<ObjectNode>("error", error)

        return objectMapper.writeValueAsString(response)
    }
}