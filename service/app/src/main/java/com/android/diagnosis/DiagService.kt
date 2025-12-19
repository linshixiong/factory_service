package com.android.diagnosis

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.Environment
import android.os.IBinder
import android.util.Log
import com.android.diagnosis.factory.FactoryCommandHandler
import com.android.diagnosis.jsonrpc.JsonRpcHandler
import com.android.diagnosis.transport.SerialReceiver
import com.android.diagnosis.transport.SocketServer
import com.koushikdutta.async.http.body.AsyncHttpRequestBody
import com.koushikdutta.async.http.server.AsyncHttpServer
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean


/**
 * 维护服务 - 系统维护模式的核心服务
 *
 * 职责：
 * 1. 管理JSON-RPC服务器的生命周期
 * 2. 提供维护模式状态管理
 * 3. 处理前台服务通知
 * 4. 集成所有核心组件
 *
 * 设计原则：
 * - 单一职责：专注服务管理，业务逻辑委托给其他组件
 * - 生命周期管理：正确处理服务的启动、停止和重启
 * - 错误恢复：服务异常时能够自动恢复
 */
class DiagService : Service() {

    companion object {
        private const val TAG = "FactoryService"
        const val RPC_SERVER_PORT = 22222

        private const val USE_SERIAL_PORT = true
        private const val USE_HTTP_SERVER = true

        @Volatile
        var isServiceRunning = false
            private set
    }

    // 核心组件
    private lateinit var rpcServer: SocketServer
    private lateinit var serialReceiver: SerialReceiver
    private lateinit var httpServer: AsyncHttpServer
    private lateinit var factoryCommandHandler: FactoryCommandHandler

    // 服务状态
    private val isRpcServerRunning = AtomicBoolean(false)

    /**
     * 服务绑定器
     */
    inner class MaintenanceServiceBinder : Binder() {
        fun getService(): DiagService = this@DiagService
    }

    private val binder = MaintenanceServiceBinder()


    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "FactoryService created")

        try {
            // 初始化核心组件
            initializeComponents()

            Log.i(TAG, "FactoryService initialized successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize FactoryService", e)
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "FactoryService start command received")

        try {
            // 启动核心服务
            startCoreServices()

            isServiceRunning = true

            // 更新通知

            Log.i(TAG, "FactoryService started successfully")

            // 返回START_STICKY确保服务被系统重启
            return START_STICKY

        } catch (e: Exception) {
            Log.e(TAG, "Failed to start FactoryService", e)
            stopSelf()
            return START_NOT_STICKY
        }
    }

    override fun onBind(intent: Intent): IBinder {
        Log.d(TAG, "Service bound")
        return binder
    }

    override fun onDestroy() {
        Log.i(TAG, "FactoryService destroying")

        try {
            // 停止核心服务
            stopCoreServices()

            isServiceRunning = false

            Log.i(TAG, "FactoryService destroyed")
        } catch (e: Exception) {
            Log.e(TAG, "Error during service destruction", e)
        }

        super.onDestroy()
    }


    /**
     * 初始化核心组件
     */
    private fun initializeComponents() {
        // 初始化RPC服务器
        rpcServer = SocketServer(RPC_SERVER_PORT, context = this)

        factoryCommandHandler = FactoryCommandHandler(this)

        // 初始化串口监听器
        if (USE_SERIAL_PORT) {
            serialReceiver = SerialReceiver(this)
        }
        // 初始化HTTP服务器
        if (USE_HTTP_SERVER) {
            httpServer = AsyncHttpServer()

            httpServer.get("/file") { request, response ->
                val name = request.query.getString("name")
                val filePath = Environment.getExternalStorageDirectory().toString() + "/" + name
                val file = File(filePath)
                if (file.exists()) {
                    response.sendFile(file)
                } else {
                    response.code(404)
                    response.send("file not found")
                    Log.d(TAG, "file path = " + file.absolutePath + "not exist")
                }
            }

            httpServer.get("/") { request, response ->
                response.send("hello world")
                response.code(200)
            }

            httpServer.get("/jsonrpc") { request, response ->
                Log.d(TAG, "Jsonrpc get request")
                response.send("hello world")
                response.code(200)
            }

            httpServer.post("/jsonrpc") { request, response ->
                val requestBody: String =
                    request.getBody<AsyncHttpRequestBody<*>?>().get().toString()
                Log.d(TAG, "Jsonrpc post request $requestBody")
                val result = JsonRpcHandler.getInstance().processRequest(requestBody)
                response.send(result)
                response.code(200)
            }

        }

        Log.d(TAG, "All components initialized")
    }

    /**
     * 启动核心服务
     */
    private fun startCoreServices() {
        try {
            // 启动RPC服务器（包含IP监听功能）
            if (rpcServer.start()) {
                isRpcServerRunning.set(true)
                Log.i(TAG, "RPC Server with IP listener started on port $RPC_SERVER_PORT")
            } else {
                Log.e(TAG, "Failed to start RPC Server")
            }

            if (USE_HTTP_SERVER) {
                httpServer.listen(9999)
            }

        } catch (e: Exception) {
            Log.e(TAG, "Error starting core services", e)
        }
    }


    /**
     * 停止核心服务
     */
    private fun stopCoreServices() {
        try {
            if (USE_HTTP_SERVER) {
                httpServer.stop()
            }

            // 停止RPC服务器（包含IP监听功能）
            if (isRpcServerRunning.get()) {
                rpcServer.stop()
                isRpcServerRunning.set(false)
                Log.i(TAG, "RPC Server with IP listener stopped")
            }


        } catch (e: Exception) {
            Log.e(TAG, "Error stopping core services", e)
        }
    }
}