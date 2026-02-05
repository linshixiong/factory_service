package com.verifone.bio.daemon;

import android.app.Application;
import android.content.Intent;
import android.os.SystemProperties;
import android.util.Log;


/**
 * Main application class for Daemon process.
 * Handles initialization of network configuration and factory service startup.
 */
public class MainApplication extends Application {
    private static final String TAG = "MainApplication";

    @Override
    public void onCreate() {
        super.onCreate();

        try {
            // Initialize ethernet configuration
            EthernetConfigurator ethernetConfigurator = new EthernetConfigurator(getApplicationContext());

            // Check if factory mode is enabled
            int factoryMode = SystemProperties.getInt("ro.factory_mode", 0);

            // Start factory service if factory mode is enabled
            if (factoryMode == 1) {
                Intent intent = new Intent("ACTION_START_FACTORY_SERVICE");
                sendBroadcast(intent);
                Log.d(TAG, "Factory service startup broadcast sent");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error during application initialization", e);
        }
    }
}
