package com.verifone.maintenance.rpc

import android.content.Context
import android.util.Log
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.koushikdutta.async.http.body.AsyncHttpRequestBody
import com.koushikdutta.async.http.server.AsyncHttpServer
import com.koushikdutta.async.http.server.AsyncHttpServerRequest
import com.koushikdutta.async.http.server.AsyncHttpServerResponse
import com.koushikdutta.async.http.server.HttpServerRequestCallback
import com.verifone.dmsagent.api.VfiDmsApi
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean


/**
 * JSON-RPC 2.0 Server with HTTP Support
 *
 * Core Features:
 * 1. TCP JSON-RPC server (port 22222)
 * 2. HTTP JSON-RPC server (port 8081)
 * 3. Parse JSON-RPC 2.0 protocol requests
 * 4. Route requests to corresponding handlers
 * 5. Return standard JSON-RPC 2.0 responses
 *
 * Design Principles:
 * - Simple and focused on core functionality
 * - Thread-safe concurrent connection handling
 * - Comprehensive error handling
 * - Support both TCP and HTTP transports
 */
class JsonRpcServerManager(
    private val port: Int = 22222,
    private val httpPort: Int = 8081,
    private val context: Context,
) {

    companion object {
        private const val TAG = "JsonRpcServer"
        private const val JSON_RPC_VERSION = "2.0"
        private const val USE_JSONRPC4J = true
        private const val MAX_REQUEST_SIZE = 65536  // 64KB limit
        private const val CONTENT_TYPE_JSON = "application/json"
        private const val JSON_RPC_ENDPOINT = "/api/rpc"
    }

    // Core components
    private val objectMapper = ObjectMapper()
    private val methodHandlers = ConcurrentHashMap<String, MethodHandler>()
    private val executor: ExecutorService = Executors.newCachedThreadPool()

    private val mainService = MaintenanceModeImpl(context)
    private val mainJsonRpcServer =
        com.googlecode.jsonrpc4j.JsonRpcServer(mainService, IMaintenanceMode::class.java)

    private val dmsService = DmsJsonRpcMethods(VfiDmsApi(context))
    private val dmsJsonRpcServer =
        com.googlecode.jsonrpc4j.JsonRpcServer(dmsService, IDmsJsonRpcMethods::class.java)

    // Server state
    private val isRunning = AtomicBoolean(false)
    private val isHttpRunning = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var httpServer: AsyncHttpServer? = null

    // Statistics
    @Volatile
    private var activeConnections = 0

    @Volatile
    private var totalRequests = 0L

    // Log callback
    private var logCallback: ((String) -> Unit)? = null

    /**
     * Method handler interface
     */
    fun interface MethodHandler {
        fun handle(params: JsonNode?): Any?
    }

    /**
     * Start the server (TCP + HTTP)
     * @return true if successful
     */
    fun start(): Boolean {
        if (isRunning.get()) {
            Log.w(TAG, "Server is already running")
            return false
        }

        return try {
            // Start TCP server
            if (!startTcpServer()) {
                return false
            }

            // Start HTTP server
            if (!startHttpServer()) {
                Log.w(TAG, "HTTP server failed to start, but TCP server is running")
                // Continue anyway - TCP is more critical
            }

            val message = "JSON-RPC Server started on TCP port $port and HTTP port $httpPort"
            Log.i(TAG, message)
            logMessage("[START] $message")
            true
        } catch (e: Exception) {
            val errorMsg = "Failed to start server: ${e.message}"
            Log.e(TAG, errorMsg, e)
            logMessage("[ERROR] $errorMsg")
            false
        }
    }

    /**
     * Send a log message
     */
    private fun logMessage(message: String) {
        Log.d(TAG, message)
        logCallback?.invoke(message)
    }

    /**
     * Set log callback
     */
    fun setLogCallback(callback: (String) -> Unit) {
        logCallback = callback
    }

    /**
     * Start TCP JSON-RPC server
     */
    private fun startTcpServer(): Boolean {
        return try {
            serverSocket = ServerSocket()
            serverSocket?.reuseAddress = true
            serverSocket?.bind(java.net.InetSocketAddress("0.0.0.0", port))
            isRunning.set(true)

            executor.submit { acceptConnections() }

            Log.i(TAG, "TCP JSON-RPC Server started on port $port")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start TCP server on port $port", e)
            false
        }
    }

    /**
     * Start HTTP JSON-RPC server
     */
    private fun startHttpServer(): Boolean {
        return try {
            httpServer = AsyncHttpServer()

            // Register JSON-RPC endpoint
            httpServer!!.post(JSON_RPC_ENDPOINT, HttpServerRequestCallback { request, response ->
                handleHttpJsonRpcRequest(request, response)
            })

            // Register health check endpoint
            httpServer!!.get("/api/health", HttpServerRequestCallback { request, response ->
                handleHealthCheck(response)
            })

            httpServer!!.listen(httpPort)
            isHttpRunning.set(true)

            Log.i(TAG, "HTTP JSON-RPC Server started on port $httpPort, endpoint: $JSON_RPC_ENDPOINT")
            logMessage("[HTTP] Server listening on port $httpPort$JSON_RPC_ENDPOINT")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start HTTP server on port $httpPort", e)
            false
        }
    }

    /**
     * Stop the server (TCP + HTTP)
     */
    fun stop() {
        if (!isRunning.get() && !isHttpRunning.get()) {
            return
        }

        try {
            // Stop HTTP server
            if (isHttpRunning.get()) {
                try {
                    httpServer?.stop()
                    isHttpRunning.set(false)
                    Log.i(TAG, "HTTP Server stopped")
                } catch (e: Exception) {
                    Log.e(TAG, "Error stopping HTTP server", e)
                }
            }

            // Stop TCP server
            if (isRunning.get()) {
                try {
                    isRunning.set(false)
                    serverSocket?.close()
                    executor.shutdown()
                    mainService.destroy()
                    Log.i(TAG, "TCP Server stopped")
                } catch (e: Exception) {
                    Log.e(TAG, "Error stopping TCP server", e)
                }
            }

            logMessage("[STOP] JSON-RPC Server stopped")
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping server", e)
        }
    }

    /**
     * Handle HTTP JSON-RPC request
     */
    private fun handleHttpJsonRpcRequest(request: AsyncHttpServerRequest, response: AsyncHttpServerResponse) {
        try {
            // Validate content type
            val contentType = request.headers.get("content-type") ?: ""
            if (!contentType.contains(CONTENT_TYPE_JSON)) {
                Log.w(TAG, "Invalid Content-Type: $contentType")
                sendHttpError(response, 400, "Content-Type must be application/json")
                return
            }

            // Get request body
            val body = request.getBody<AsyncHttpRequestBody<*>>()
            val requestBody = if (body != null && body.get() != null) {
                body.get().toString()
            } else {
                null
            }

            if (requestBody.isNullOrEmpty()) {
                Log.w(TAG, "Empty request body")
                sendHttpError(response, 400, "Request body cannot be empty")
                return
            }

            Log.d(TAG, "HTTP Request received: $requestBody")

            // Process JSON-RPC request
            val responseBody = try {
                processRequest(requestBody)
            } catch (e: Exception) {
                Log.e(TAG, "Error processing JSON-RPC request", e)
                createErrorResponse(null, -32603, "Internal server error: ${e.message}")
            }

            Log.d(TAG, "HTTP Response sending: $responseBody")

            // Send success response
            sendHttpSuccess(response, responseBody)

        } catch (e: Exception) {
            Log.e(TAG, "Error handling HTTP JSON-RPC request", e)
            sendHttpError(response, 500, "Internal server error: ${e.message}")
        }
    }

    /**
     * Handle CORS preflight request (removed - not needed for AsyncHttpServer)
     */
    private fun handleCorsPreFlight(response: AsyncHttpServerResponse) {
        try {
            response.headers.add("Access-Control-Allow-Origin", "*")
            response.headers.add("Access-Control-Allow-Methods", "POST, GET, OPTIONS")
            response.headers.add("Access-Control-Allow-Headers", "Content-Type, Authorization")
            response.headers.add("Access-Control-Max-Age", "3600")
            response.code(204)
            response.end()
            Log.d(TAG, "CORS preflight handled")
        } catch (e: Exception) {
            Log.e(TAG, "Error handling CORS preflight", e)
        }
    }

    /**
     * Handle health check request
     */
    private fun handleHealthCheck(response: AsyncHttpServerResponse) {
        try {
            val healthStatus = mapOf(
                "status" to "ok",
                "service" to "JSON-RPC-Server",
                "tcpRunning" to isRunning.get(),
                "httpRunning" to isHttpRunning.get(),
                "tcpPort" to port,
                "httpPort" to httpPort,
                "activeConnections" to activeConnections,
                "totalRequests" to totalRequests
            )
            val responseBody = objectMapper.writeValueAsString(healthStatus)
            sendHttpSuccess(response, responseBody)
            Log.d(TAG, "Health check handled")
        } catch (e: Exception) {
            Log.e(TAG, "Error handling health check", e)
            sendHttpError(response, 500, "Health check failed")
        }
    }

    /**
     * Send HTTP success response
     */
    private fun sendHttpSuccess(response: AsyncHttpServerResponse, body: String) {
        try {
            response.headers.add("Content-Type", "$CONTENT_TYPE_JSON; charset=UTF-8")
            response.headers.add("Access-Control-Allow-Origin", "*")
            response.code(200)
            response.send(body)
        } catch (e: Exception) {
            Log.e(TAG, "Error sending HTTP success response", e)
        }
    }

    /**
     * Send HTTP error response
     */
    private fun sendHttpError(response: AsyncHttpServerResponse, statusCode: Int, message: String) {
        try {
            val errorBody = mapOf(
                "error" to message,
                "code" to statusCode
            )
            val responseBody = objectMapper.writeValueAsString(errorBody)
            response.headers.add("Content-Type", "$CONTENT_TYPE_JSON; charset=UTF-8")
            response.headers.add("Access-Control-Allow-Origin", "*")
            response.code(statusCode)
            response.send(responseBody)
        } catch (e: Exception) {
            Log.e(TAG, "Error sending HTTP error response", e)
        }
    }

    /**
     * Main connection acceptance loop
     */

    private fun acceptConnections() {
        while (isRunning.get()) {
            try {
                val clientSocket = serverSocket?.accept()
                if (clientSocket != null && isRunning.get()) {
                    activeConnections++
                    val clientAddr = clientSocket.remoteSocketAddress.toString()
                    Log.d(TAG, "Client connected: $clientAddr")
                    logMessage("[CONNECT] Client connected: $clientAddr (active: $activeConnections)")

                    executor.submit {
                        handleClient(clientSocket)
                        activeConnections--
                        Log.d(TAG, "Client disconnected: $clientAddr")
                        logMessage("[DISCONNECT] Client disconnected: $clientAddr (active: $activeConnections)")
                    }
                }
            } catch (e: Exception) {
                if (isRunning.get()) {
                    Log.e(TAG, "Error accepting connection", e)
                    logMessage("[ERROR] Failed to accept connection: ${e.message}")
                }
            }
        }
    }

    /**
     * Handle a single client connection
     * Supports length-prefixed protocol: 4-byte big-endian length + JSON data
     */
    private fun handleClient(socket: Socket) {
        try {
            socket.use { clientSocket ->
                val inputStream = clientSocket.getInputStream()
                val outputStream = clientSocket.getOutputStream()
                val outputStreamLock = Object()  // Lock for thread-safe output

                while (isRunning.get()) {
                    // Read 4-byte length prefix (big-endian)
                    val lengthBytes = ByteArray(4)
                    var bytesRead = 0
                    while (bytesRead < 4) {
                        val read = inputStream.read(lengthBytes, bytesRead, 4 - bytesRead)
                        if (read == -1) {
                            return  // Connection closed
                        }
                        bytesRead += read
                    }

                    // Parse length (big-endian)
                    val length = ((lengthBytes[0].toInt() and 0xFF) shl 24) or
                            ((lengthBytes[1].toInt() and 0xFF) shl 16) or
                            ((lengthBytes[2].toInt() and 0xFF) shl 8) or
                            (lengthBytes[3].toInt() and 0xFF)

                    if (length <= 0 || length > 65536) { // 64KB limit
                        Log.w(TAG, "Invalid request length: $length")
                        break
                    }

                    // Read JSON data
                    val jsonBytes = ByteArray(length)
                    bytesRead = 0
                    while (bytesRead < length) {
                        val read = inputStream.read(jsonBytes, bytesRead, length - bytesRead)
                        if (read == -1) {
                            return  // Connection closed
                        }
                        bytesRead += read
                    }

                    val request = String(jsonBytes, Charsets.UTF_8)
                    Log.d(TAG, "Received request: $request")

                    // Parse request for method name and ID for logging
                    executor.submit {
                        try {
                            val requestNode = objectMapper.readTree(request)
                            val method = requestNode.get("method")?.asText() ?: "unknown"
                            val id = requestNode.get("id")

                            totalRequests++
                            Log.d(TAG, "Processing RPC request: $method (ID: $id)")
                            logMessage("[请求] 方法: $method, ID: $id (总请求数: $totalRequests)")

                            // Process request
                            val response = processRequest(request)

                            // Send response (using length prefix)
                            val responseBytes = response.toByteArray(Charsets.UTF_8)
                            val responseLength = responseBytes.size

                            // Write length prefix (big-endian)
                            val responseLengthBytes = byteArrayOf(
                                (responseLength shr 24).toByte(),
                                (responseLength shr 16).toByte(),
                                (responseLength shr 8).toByte(),
                                responseLength.toByte()
                            )

                            // Thread-safe output
                            synchronized(outputStreamLock) {
                                outputStream.write(responseLengthBytes)
                                outputStream.write(responseBytes)
                                outputStream.flush()
                            }
                            logMessage("[响应] 方法: $method 处理完成, 响应长度: ${responseBytes.size} 字节")
                        } catch (e: Exception) {
                            totalRequests++
                            Log.e(TAG, "Error processing request", e)
                            try {
                                // Send error response
                                val errorResponse = createErrorResponse(null, -32603, "Internal error: ${e.message}")
                                val errorBytes = errorResponse.toByteArray(Charsets.UTF_8)
                                val errorLength = errorBytes.size

                                val errorLengthBytes = byteArrayOf(
                                    (errorLength shr 24).toByte(),
                                    (errorLength shr 16).toByte(),
                                    (errorLength shr 8).toByte(),
                                    errorLength.toByte()
                                )

                                synchronized(outputStreamLock) {
                                    outputStream.write(errorLengthBytes)
                                    outputStream.write(errorBytes)
                                    outputStream.flush()
                                }
                            } catch (sendError: Exception) {
                                Log.e(TAG, "Failed to send error response", sendError)
                            }
                        }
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
     * Process JSON-RPC request
     * @param requestJson Raw JSON-RPC request string
     * @return JSON-RPC response string
     */
    fun processRequest(requestJson: String): String {
        if (USE_JSONRPC4J) {
            Log.d(TAG, "processRequest request=$requestJson")
            val byteArrayOutputStream = ByteArrayOutputStream()
            try {
                val inputStream =
                    ByteArrayInputStream(requestJson.toByteArray(StandardCharsets.UTF_8))

                // Route DMS requests to DMS server, others to main server
                if (requestJson.contains("dms_")) {
                    dmsJsonRpcServer.handleRequest(inputStream, byteArrayOutputStream)
                } else {
                    mainJsonRpcServer.handleRequest(inputStream, byteArrayOutputStream)
                }
                val response = byteArrayOutputStream.toString(StandardCharsets.UTF_8)
                Log.d(TAG, "processRequest response=$response")
                return response
            } catch (e: IOException) {
                throw RuntimeException(e)
            }
        } else {
            return try {
                val requestNode = objectMapper.readTree(requestJson)

                // Validate JSON-RPC format
                if (!isValidJsonRpcRequest(requestNode)) {
                    return createErrorResponse(null, -32600, "Invalid Request")
                }

                val method = requestNode.get("method").asText()
                val params = requestNode.get("params")
                val id = requestNode.get("id")

                // Find method handler
                val handler = methodHandlers[method]
                if (handler == null) {
                    return createErrorResponse(id, -32601, "Method not found")
                }

                // Execute method
                val result = handler.handle(params)
                createSuccessResponse(id, result)

            } catch (e: Exception) {
                Log.e(TAG, "Error processing request: $requestJson", e)
                createErrorResponse(null, -32603, "Internal error: ${e.message ?: "Unknown error"}")
            }
        }
    }

    /**
     * Validate JSON-RPC 2.0 request format
     * @param node JSON node to validate
     * @return True if valid JSON-RPC 2.0 request
     */
    private fun isValidJsonRpcRequest(node: JsonNode): Boolean {
        return node.isObject &&
                node.has("jsonrpc") &&
                node.get("jsonrpc").asText() == JSON_RPC_VERSION &&
                node.has("method") &&
                node.get("method").isTextual
    }

    /**
     * Create successful response
     * @param id Request ID
     * @param result Result object
     * @return JSON-RPC response string
     */
    private fun createSuccessResponse(id: JsonNode?, result: Any?): String {
        val response = objectMapper.createObjectNode()
        response.put("jsonrpc", JSON_RPC_VERSION)
        response.set<JsonNode>("id", id)
        response.set<JsonNode>("result", objectMapper.valueToTree(result))
        return objectMapper.writeValueAsString(response)
    }

    /**
     * Create error response
     * @param id Request ID
     * @param code Error code
     * @param message Error message
     * @return JSON-RPC error response string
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