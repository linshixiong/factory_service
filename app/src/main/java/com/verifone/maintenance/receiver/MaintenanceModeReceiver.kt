package com.verifone.maintenance.receiver

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemProperties
import android.util.Log
import android.widget.Toast
import com.verifone.maintenance.BluetoothPairingManager
import com.verifone.maintenance.MaintenanceService
import com.verifone.maintenance.utils.ShellExecutor

/**
 * MaintenanceModeReceiver - Maintenance mode broadcast receiver
 * Handles entry and exit broadcasts for maintenance mode
 */
class MaintenanceModeReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "MaintenanceModeReceiver"
        const val ACTION_BTN_PINHOLE_SHORT_PRESS = "BTN_PINHOLE_SHORT_PRESS"
        const val ACTION_START_FACTORY_SERVICE = "ACTION_START_FACTORY_SERVICE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        Log.i(TAG, "Received broadcast: ${intent.action}")

        when (intent.action) {
            ACTION_BTN_PINHOLE_SHORT_PRESS -> {
                val factoryMode = SystemProperties.getInt("ro.factory_mode", 0)
                if (factoryMode == 1) {
                    var role = SystemProperties.getInt("persist.sys.terminal.usbrole", 1)
                    if (ACTION_BTN_PINHOLE_SHORT_PRESS == intent.action && !isMmiTesting(context)) {
                        role = if (role == 1) 0 else 1
                        SystemProperties.set("persist.sys.terminal.usbrole", role.toString())
                    }

                } else {
                    val isInMaintenanceMode =
                        SystemProperties.getBoolean("sys.bio_maintenance_mode", false)
                    BluetoothPairingManager.getBluetoothPairingManager().stopPairingMode()
                    if (isInMaintenanceMode) {
                        SystemProperties.set("sys.bio_maintenance_mode", "false")
                        Toast.makeText(context, "Exit maintenance mode", Toast.LENGTH_SHORT).show()
                        stopMaintenanceService(context)
                        turnRgbLedOff()
                    } else {
                        SystemProperties.set("sys.bio_maintenance_mode", "true")
                        Toast.makeText(context, "Enter maintenance mode", Toast.LENGTH_SHORT).show()
                        startMaintenanceService(context)
                        turnRgbLedOff()
                        setRgbLedOn()
                    }
                }
            }

            ACTION_START_FACTORY_SERVICE -> {
                // Handle factory service startup
                Log.d(TAG, "Factory service startup requested")
            }
        }

    }

    fun startMaintenanceService(context: Context) {
        try {
            // Handle maintenance mode switch through service
            val serviceIntent = Intent(context, MaintenanceService::class.java)
            context.startService(serviceIntent)
            Log.i(TAG, "Requested enter maintenance mode via service")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enter maintenance mode", e)
        }
    }

    fun stopMaintenanceService(context: Context) {
        try {
            // Handle maintenance mode switch through service
            val serviceIntent = Intent(context, MaintenanceService::class.java)
            context.stopService(serviceIntent)
            Log.i(TAG, "Requested exit maintenance mode via service")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to exit maintenance mode", e)
        }
    }

    fun setRgbLedOn() {
        val executor = ShellExecutor()
        executor.exec("echo 0 0xff4000 > /sys/class/leds/aw210xx_led/rgbcolor", 500)
        executor.exec("echo 1 0xff4000 > /sys/class/leds/aw210xx_led/rgbcolor", 500)
        executor.exec("echo 2 0xff4000 > /sys/class/leds/aw210xx_led/rgbcolor", 500)
        executor.exec("echo 3 0xff4000 > /sys/class/leds/aw210xx_led/rgbcolor", 500)
    }

    fun turnRgbLedOff() {
        val executor = ShellExecutor()
        executor.exec(
            "echo 0 > /sys/bus/i2c/drivers/aw210xx_led/1-0020/leds/aw210xx_led/effect",
            500
        )
    }

    private fun isMmiTesting(context: Context): Boolean {
        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val taskInfos = activityManager.getRunningTasks(1)
        val componentName = taskInfos.get(0)!!.topActivity
        return componentName.getPackageName() == "com.qualcomm.qti.cit" || componentName.getPackageName() == "emdoor.test.factory"
    }
}