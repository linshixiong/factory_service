package com.verifone.maintenance

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.util.Log
import com.verifone.maintenance.factory.FactoryCommandHandler
import com.verifone.maintenance.rpc.JsonRpcServerManager
import com.verifone.maintenance.transport.SerialListener
import java.util.concurrent.atomic.AtomicBoolean


/**
 * Maintenance Service - Core service for system maintenance mode
 *
 * Responsibilities:
 * 1. Manage JSON-RPC server lifecycle
 * 2. Provide maintenance mode state management
 * 3. Handle foreground service notifications
 * 4. Integrate all core components
 *
 * Design Principles:
 * - Single Responsibility: Focus on service management, delegate business logic to other components
 * - Lifecycle Management: Properly handle service startup, shutdown, and restart
 * - Error Recovery: Service can automatically recover when exceptions occur
 */
class MaintenanceService : Service() {

    companion object {
        private const val TAG = "MaintenanceService"
        private const val CHANNEL_ID = "maintenance_service_channel"
        private const val HTTP_SERVER_PORT = 8081
        const val RPC_SERVER_PORT = 22222

        @Volatile
        var isServiceRunning = false
            private set
    }

    // Core components
    private lateinit var rpcServer: JsonRpcServerManager
    private lateinit var serialListener: SerialListener

    // Service state tracking
    private val isRpcServerRunning = AtomicBoolean(false)
    private val isSerialListenerRunning = AtomicBoolean(false)

    /**
     * Service binder for binding clients
     */
    inner class MaintenanceServiceBinder : Binder() {
        fun getService(): MaintenanceService = this@MaintenanceService
    }

    private val binder = MaintenanceServiceBinder()

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "MaintenanceService created")

        try {
            // Initialize core components
            initializeComponents()

            Log.i(TAG, "MaintenanceService initialized successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize MaintenanceService", e)
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "MaintenanceService start command received")
        try {
            // Start core services
            startCoreServices()
            isServiceRunning = true
            Log.i(TAG, "MaintenanceService started successfully")
            // Return START_STICKY to ensure service is restarted by system
            return START_STICKY
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MaintenanceService", e)
            stopSelf()
            return START_NOT_STICKY
        }
    }

    override fun onBind(intent: Intent): IBinder {
        Log.d(TAG, "Service bound")
        return binder
    }

    override fun onDestroy() {
        Log.i(TAG, "MaintenanceService destroying")

        try {
            // Stop core services
            stopCoreServices()
            isServiceRunning = false
            Log.i(TAG, "MaintenanceService destroyed")
        } catch (e: Exception) {
            Log.e(TAG, "Error during service destruction", e)
        }

        super.onDestroy()
    }


    /**
     * Initialize core components
     */
    private fun initializeComponents() {
        // Initialize RPC server
        rpcServer = JsonRpcServerManager(RPC_SERVER_PORT, context = this)
        serialListener = SerialListener(context = this, rpcServer)
        Log.d(TAG, "All components initialized")
    }

    /**
     * Start core services
     */
    private fun startCoreServices() {
        try {
            // Start RPC server (includes IP listening functionality)
            if (rpcServer.start()) {
                isRpcServerRunning.set(true)
                Log.i(TAG, "RPC Server with IP listener started on port $RPC_SERVER_PORT")
            } else {
                Log.e(TAG, "Failed to start RPC Server")
            }

            // Start serial listener
            try {
                if (serialListener.start()) {
                    isSerialListenerRunning.set(true)
                    Log.i(TAG, "Serial listener started successfully")
                } else {
                    Log.w(
                        TAG,
                        "Failed to start serial listener (may not have serial port available)"
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error starting serial listener", e)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting core services", e)
            throw e
        }
    }


    /**
     * Stop core services
     */
    private fun stopCoreServices() {
        try {
            // Stop RPC server (includes IP listening functionality)
            if (isRpcServerRunning.get()) {
                try {
                    rpcServer.stop()
                    isRpcServerRunning.set(false)
                    Log.i(TAG, "RPC Server with IP listener stopped")
                } catch (e: Exception) {
                    Log.e(TAG, "Error stopping RPC server", e)
                }
            }

            // Stop serial listener
            if (isSerialListenerRunning.get()) {
                try {
                    serialListener.stop()
                    isSerialListenerRunning.set(false)
                    Log.i(TAG, "Serial listener stopped")
                } catch (e: Exception) {
                    Log.e(TAG, "Error stopping serial listener", e)
                }
            }

            //factoryCommandHandler.stop()


        } catch (e: Exception) {
            Log.e(TAG, "Error stopping core services", e)
        }
    }
}