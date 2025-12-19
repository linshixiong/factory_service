package com.android.diagnosis.transport;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbManager;
import android.util.Log;

import com.android.diagnosis.jsonrpc.JsonRpcHandler;
import com.hoho.android.usbserial.driver.UsbSerialDriver;
import com.hoho.android.usbserial.driver.UsbSerialPort;
import com.hoho.android.usbserial.driver.UsbSerialProber;
import com.hoho.android.usbserial.util.SerialInputOutputManager;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

public class SerialReceiver implements ISerialDataProcessListener {

    private static final String TAG = "SerialReceiver";

    private Context mContext;
    private UsbSerialPort port;

    private SerialDataProcessor serialDataHandler;

    public SerialReceiver(Context context) {
        this.mContext = context;
        UsbReceiver usbReceiver = new UsbReceiver();
        IntentFilter filter = new IntentFilter();
        filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
        filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        mContext.registerReceiver(usbReceiver, filter);

        serialDataHandler = new SerialDataProcessor();
        serialDataHandler.setSerialDataProcessListener(this);
        findUsbSerialPort(null);
    }

    @Override
    public void onJsonRpcString(String json) {
        handlerRequest(json);
    }

    @Override
    public void onHexData(byte[] data) {

    }

    public class UsbReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            UsbDevice device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);

            if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(action)) {
                findUsbSerialPort(device);
            } else if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(action)) {
                Log.d(TAG, "设备已拔出: " + device.getProductName());
            }
        }
    }

    private void findUsbSerialPort(UsbDevice device) {
        UsbManager manager = (UsbManager) mContext.getSystemService(Context.USB_SERVICE);
        List<UsbSerialDriver> availableDrivers = UsbSerialProber.getDefaultProber().findAllDrivers(manager);
        if (availableDrivers.isEmpty()) {
            return;
        }
        UsbSerialDriver driver = availableDrivers.get(0);
        if (device == null) {
            openUsbSerialPort(driver);
        } else {
            if (driver.getDevice().getDeviceId() == device.getDeviceId()) {
                Log.d(TAG, "设备已插入: " + device.getDeviceId());
                openUsbSerialPort(driver);
            }
        }
    }

    private void openUsbSerialPort(UsbSerialDriver driver) {

        UsbManager manager = (UsbManager) mContext.getSystemService(Context.USB_SERVICE);
        // Open a connection to the first available driver.
        UsbDeviceConnection connection = manager.openDevice(driver.getDevice());
        if (connection == null) {
            return;
        }
        port = driver.getPorts().get(0); // Most devices have just one port (port 0)
        try {
            port.open(connection);
            port.setParameters(115200, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE);

            Log.d(TAG, "openUsbSerialPort success, name=" + port.getDevice().getProductName());
            //read();
            SerialInputOutputManager usbIoManager = new SerialInputOutputManager(port, new SerialInputOutputManager.Listener() {
                @Override
                public void onNewData(byte[] bytes) {
                    receive(Arrays.copyOf(bytes, bytes.length));
                }

                @Override
                public void onRunError(Exception e) {
                    Log.d(TAG, "SerialInputOutputManager onRunError:", e);
                }
            });
            usbIoManager.start();
        } catch (IOException e) {
            Log.e(TAG, "openUsbSerialPort error:", e);
        }
    }

    private void read() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                byte[] response = new byte[1024];
                while (port.isOpen()) {
                    try {
                        int len = port.read(response, 500);
                        receive(Arrays.copyOf(response, len));
                    } catch (IOException e) {
                        Log.e(TAG, "error:", e);
                        break;
                    }
                }
            }
        }).start();
    }


    private void receive(byte[] data) {
        if (data.length > 0) {
            Log.d(TAG, "receive data size=" + data.length);
            serialDataHandler.process(data);
        }
    }


    private void handlerRequest(String json) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String response = JsonRpcHandler.getInstance().processRequest(json);
                byte[] data = serialDataHandler.createResponse(response);
                if (data != null) {
                    try {
                        port.write(data, 1000);
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                }
            }
        }).start();
    }
}
