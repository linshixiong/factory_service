package com.verifone.maintenance.utils;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.le.ScanFilter;
import android.util.Log;

import androidx.annotation.RequiresPermission;

import java.lang.reflect.Method;
import java.util.AbstractList;
import java.util.List;
import java.util.Set;

public class BluetoothUtils {

    private static final boolean DBG = true;
    private static final String TAG = "BluetoothTools";



    public static boolean setPin(Class btClass, BluetoothDevice btDevice, String str) throws Exception {
        try {
            Class[] arrayOfClass = new Class[1];
            arrayOfClass[0] = byte[].class;
            Method removeBondMethod = btClass.getDeclaredMethod("setPin", arrayOfClass);
            Object[] arrayOfObject = new Object[1];
            arrayOfObject[0] = str.getBytes();
            Boolean returnValue = (Boolean) removeBondMethod.invoke(btDevice, arrayOfObject);
            Log.e(TAG, "setPin result: " + returnValue);
        } catch (SecurityException e) {
            e.printStackTrace();
        } catch (IllegalArgumentException e) {
            e.printStackTrace();
        } catch (Exception e) {
            e.printStackTrace();
        }
        return true;
    }

    // Confirm pairing
    static public void setPairingConfirmation(Class<?> btClass, BluetoothDevice device, boolean isConfirm) throws Exception {
        Method setPairingConfirmation = btClass.getDeclaredMethod("setPairingConfirmation", boolean.class);
        setPairingConfirmation.invoke(device, isConfirm);
    }

    public static boolean cancelPairingUserInput(Class btClass, BluetoothDevice device) throws Exception {
        Method createBondMethod = btClass.getMethod("cancelPairingUserInput", new Class[0]);

        Boolean returnValue = (Boolean) createBondMethod.invoke(device, new Object[0]);
        return returnValue.booleanValue();
    }

    public static boolean cancelBondProcess(Class btClass, BluetoothDevice device) throws Exception {
        Method createBondMethod = btClass.getMethod("cancelBondProcess", new Class[0]);
        Boolean returnValue = (Boolean) createBondMethod.invoke(device, new Object[0]);
        return returnValue.booleanValue();
    }


    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    public static void startScan() {
        BluetoothAdapter bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        bluetoothAdapter.startDiscovery();
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    public static Set<BluetoothDevice> getBluetoothPairedResult() {
        BluetoothAdapter bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        return bluetoothAdapter.getBondedDevices();
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    public static List<BluetoothDevice> getBluetoothScanList() {
        BluetoothAdapter bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();

        return bluetoothAdapter.getActiveDevices(1);
    }

    @SuppressLint("MissingPermission")
    public static boolean boundDevice(BluetoothDevice bluetoothDevice, String pin) {
        if (bluetoothDevice == null) {
            return false;
        }
        try {
            bluetoothDevice.setPin(pin);
            return bluetoothDevice.createBond();
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }

    public static String readBluetoothAddress() {
        try {
            BluetoothAdapter bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
            final String mac = bluetoothAdapter.getAddress();
            if (mac != null) {
                return mac.replace(":", "");
            } else {
                // Handle placeholder address or null value returned
                return null; // Or return a default value, or handle it otherwise
            }
        } catch (Exception e) {
            Log.e(TAG, "Error reading Bluetooth address", e);
        }
        return null;
    }

}

