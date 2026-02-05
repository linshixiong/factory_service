package com.verifone.maintenance;

import static android.bluetooth.BluetoothDevice.ACTION_BOND_STATE_CHANGED;
import static android.bluetooth.BluetoothDevice.ACTION_PAIRING_CANCEL;
import static android.bluetooth.BluetoothDevice.ACTION_PAIRING_REQUEST;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.verifone.maintenance.model.GeneralResponse;
import com.verifone.maintenance.receiver.BluetoothPairingReceiver;
import com.verifone.maintenance.utils.BluetoothUtils;
import com.verifone.maintenance.utils.LedUtils;

import java.io.IOException;
import java.util.Set;

public class BluetoothPairingManager {
    private static final String TAG = "BluetoothPairingManager";
    private final BluetoothAdapter bluetoothAdapter;
    private boolean isInPairingMode;
    private boolean isPairingRequestIn;
    private static BluetoothPairingManager bluetoothPairingManager;
    private Context mContext;
    private BluetoothDevice bluetoothDevice;
    private int currentLedIndex = 0;
    private boolean currentLedOn = false;
    private boolean isPairingResuestAccepting = false;

    @SuppressLint("MissingPermission")
    private BluetoothPairingManager() {
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        bluetoothAdapter.setName(String.format("%s_%s", Build.MODEL, BluetoothUtils.readBluetoothAddress()));
    }

    public static BluetoothPairingManager getBluetoothPairingManager() {

        if (bluetoothPairingManager == null) {
            bluetoothPairingManager = new BluetoothPairingManager();
        }
        return bluetoothPairingManager;
    }

    private final Handler handler = new Handler(Looper.myLooper());

    private final Runnable pairingModeButtonRunnable = () -> {
        Log.d(TAG, "pairingModeButtonRunnable");
        if (isInPairingMode()) {
            stopPairingMode();
        } else {
            startPairingMode();
        }
    };

    private final Runnable cancelPairingModeButtonRunnable = () -> {
        cancelPairing();
    };

    private final Runnable cancelPairingRequestModeButtonRunnable = () -> {
        if (bluetoothDevice != null) {
            bluetoothDevice.cancelBondProcess();
        }
    };

    private final Runnable cancelPairingModeRunnable = () -> {
        stopPairingMode();
    };


    private final Runnable pairingRequestInModeLedRunnable = new Runnable() {
        @Override
        public void run() {
            currentLedOn = !currentLedOn;
            try {
                LedUtils.setLedOnOff(currentLedOn ? 4 : 0);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            handler.postDelayed(pairingRequestInModeLedRunnable, 500);
        }
    };


    private final Runnable pairingModeLedRunnable = new Runnable() {
        @Override
        public void run() {
            try {
                int color = isPairingResuestAccepting ? 0x00FF00 : 0x0000FF;
                LedUtils.setLedOnOff(currentLedIndex == 0 ? 3 : currentLedIndex - 1, false);
                LedUtils.setLedOnOff(currentLedIndex, true, color);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            if (currentLedIndex == 3) {
                currentLedIndex = 0;
            } else {
                currentLedIndex++;
            }
            handler.postDelayed(pairingModeLedRunnable, 500);
        }
    };

    public void setContext(Context context) {
        if (this.mContext == null) {
            this.mContext = context;
            IntentFilter intentFilter = new IntentFilter();
            intentFilter.addAction(BluetoothDevice.ACTION_PAIRING_REQUEST);
            intentFilter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
            intentFilter.addAction(BluetoothDevice.ACTION_PAIRING_CANCEL);
            this.mContext.registerReceiver(broadcastReceiver, intentFilter);
        }
    }

    public void handelBroadcast(Intent intent) {
        broadcastReceiver.onReceive(mContext, intent);
    }

    private final BroadcastReceiver broadcastReceiver = new BluetoothPairingReceiver() {
        @SuppressLint("MissingPermission")
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.i(TAG, "Received broadcast: " + intent.getAction());

            if ("BTN_USER_DOWN".equals(intent.getAction())) {
                if (isPairingRequestIn) {
                    handler.postDelayed(cancelPairingModeButtonRunnable, 5 * 1000);
                } else {
                    handler.postDelayed(pairingModeButtonRunnable, 10 * 1000);
                }
            } else if ("BTN_USER_UP".equals(intent.getAction())) {
                if (isPairingRequestIn) {
                    handler.removeCallbacks(cancelPairingModeButtonRunnable);
                } else {
                    handler.removeCallbacks(pairingModeButtonRunnable);
                }
            } else if ("BTN_USER_DOUBLE_PRESS".equals(intent.getAction())) {
                acceptPairing();
            } else if (intent.getAction().equals(ACTION_PAIRING_REQUEST)) {
                bluetoothDevice = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                showPairingRequestLed();
                broadcastReceiver.abortBroadcast();
                handler.removeCallbacks(cancelPairingModeRunnable);
                handler.removeCallbacks(cancelPairingModeButtonRunnable);
                handler.postDelayed(cancelPairingModeRunnable, 120 * 1000);
                handler.postDelayed(cancelPairingRequestModeButtonRunnable, 30 * 1024);
            } else if (intent.getAction().equals(ACTION_PAIRING_CANCEL)) {
                stopPairingRequestLed();
            } else if (intent.getAction().equals(ACTION_BOND_STATE_CHANGED)) {
                BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                int state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR);

                if (state == BluetoothDevice.BOND_BONDED) {
                    Log.d(TAG, "Device paired: " + device.getName());
                    isPairingRequestIn = false;
                    isPairingResuestAccepting = false;
                    stopPairingRequestLed();
                    stopPairingMode();
                    showPairingSuccessLed(true);
                } else if (state == BluetoothDevice.BOND_BONDING) {
                    Log.d(TAG, "Device pairing in progress: " + device.getName());
                    isPairingRequestIn = true;
                } else if (state == BluetoothDevice.BOND_NONE) {
                    Log.d(TAG, "Device not paired: " + device.getName());
                    isPairingRequestIn = false;
                    isPairingResuestAccepting = false;
                    stopPairingRequestLed();
                    showPairingCanceledLed(true);
                }
            }
        }
    };


    @SuppressLint("MissingPermission")
    public void acceptPairing() {
        if (bluetoothDevice != null) {
            Set<BluetoothDevice> list = BluetoothUtils.getBluetoothPairedResult();
            for (BluetoothDevice device : list) {
                device.removeBond();
            }
            bluetoothDevice.setPairingConfirmation(true);
            isPairingResuestAccepting = true;
            stopPairingRequestLed();
        }
    }

    @SuppressLint("MissingPermission")
    public void cancelPairing() {
        if (bluetoothDevice != null) {
            bluetoothDevice.cancelBondProcess();
            stopPairingMode();
        }
    }

    public void startPairingMode() {
        isInPairingMode = true;
        currentLedIndex = 0;

        try {
            LedUtils.setLedOnOff(0);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        handler.post(pairingModeLedRunnable);
        bluetoothAdapter.setScanMode(BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE);
        handler.removeCallbacks(cancelPairingModeRunnable);
        handler.postDelayed(cancelPairingModeRunnable, 120 * 1000);
    }

    public boolean isInPairingMode() {
        return isInPairingMode;
    }

    public void stopPairingMode() {
        isInPairingMode = false;
        handler.removeCallbacks(pairingModeLedRunnable);
        bluetoothAdapter.setScanMode(BluetoothAdapter.SCAN_MODE_CONNECTABLE);
        try {
            LedUtils.setLedOnOff(0);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void showPairingRequestLed() {
        handler.post(pairingRequestInModeLedRunnable);
    }

    private void stopPairingRequestLed() {
        handler.removeCallbacks(pairingRequestInModeLedRunnable);
        try {
            LedUtils.setLedOnOff(0);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void showPairingSuccessLed(boolean on) {
        try {
            LedUtils.setLedOnOff(on ? 3 : 0);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        if (on) {
            new Handler().postDelayed(new Runnable() {
                @Override
                public void run() {
                    showPairingSuccessLed(false);
                }
            }, 5000);
        }
    }

    private void showPairingCanceledLed(boolean on) {
        try {
            LedUtils.setLedOnOff(on ? 2 : 0);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        if (on) {
            new Handler().postDelayed(new Runnable() {
                @Override
                public void run() {
                    showPairingCanceledLed(false);
                }
            }, 5000);
        }
    }
}


