package com.verifone.maintenance.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.verifone.maintenance.BluetoothPairingManager;


public class BluetoothPairingReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        BluetoothPairingManager.getBluetoothPairingManager().setContext(context.getApplicationContext());
        BluetoothPairingManager.getBluetoothPairingManager().handelBroadcast(intent);
    }
}
