package com.verifone.maintenance

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.SystemProperties
import android.util.Log

/**
 * Main application class for Maintenance Mode.
 * Handles application initialization and service startup based on system properties.
 */
class MyApplication : Application() {
    private val TAG: String = "MyApplication"

    /**
     * Called when the application is starting.
     * Checks system properties to determine if maintenance mode should be enabled.
     */
    override fun onCreate() {
        super.onCreate()
        // Check if factory mode is enabled (ro.factory_mode=1)
        val factoryMode = SystemProperties.getInt("ro.factory_mode", 0)
        if (factoryMode == 1) {
            startMaintenanceService(applicationContext)
        } else {
            // Check if bio maintenance mode is enabled
            val isInMaintenanceMode =
                SystemProperties.getBoolean("sys.bio_maintenance_mode", false)
            if (isInMaintenanceMode) {
                startMaintenanceService(applicationContext)
            }
        }
        // Initialize NetLoader API context
        NetLoaderApi.setContext(applicationContext)
    }

    /**
     * Start the maintenance service.
     *
     * @param context Application context
     */
    fun startMaintenanceService(context: Context) {
        try {
            val serviceIntent = Intent(context, MaintenanceService::class.java)
            context.startService(serviceIntent)
            Log.i(TAG, "Requested enter maintenance mode via service")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enter maintenance mode", e)
        }
    }
}