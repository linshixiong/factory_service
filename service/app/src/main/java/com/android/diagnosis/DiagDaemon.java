package com.android.diagnosis;

import android.content.Context;
import android.content.Intent;
import android.os.SystemProperties;
import android.util.Log;

import com.android.diagnosis.jsonrpc.JsonRpcHandler;
import com.android.diagnosis.transport.EthernetMonitor;

public class DiagDaemon {
    private static final String TAG = "DiagDaemon";
    private Context mContext;


    public DiagDaemon(Context context) {
        this.mContext = context;
        JsonRpcHandler.getInstance().init(context.getApplicationContext());
    }

    public void start() {
        int factoryMode = SystemProperties.getInt("ro.factory_mode", 0);
        EthernetMonitor ethernetMonitor = new EthernetMonitor(mContext);
        ethernetMonitor.start();

        startMaintenanceService();
    }

    private void startMaintenanceService() {
        try {
            Intent serviceIntent = new Intent(mContext, DiagService.class);
            mContext.startService(serviceIntent);
            Log.i(TAG, "Requested enter maintenance mode via service");
        } catch (Exception e) {
            Log.e(TAG, "Failed to enter maintenance mode", e);
        }
    }
}

