package com.android.diagnosis.jsonrpc;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;

import com.android.diagnosis.model.GeneralResponse;
import com.android.diagnosis.utils.BluetoothUtils;
import com.android.diagnosis.utils.WifiUtils;

import java.util.Map;

import emdoor.test.factory.IFactoryTest;
import emdoor.test.factory.IFactoryTestListener;

public class MmiTestImpl implements IMmiTestInterfaces {
    private static final String TAG = "MmiTestImpl";
    private IFactoryTest mService;
    private Context mContext;

    public MmiTestImpl(Context context) {
        this.mContext = context;
        bindService();
    }


    private final ServiceConnection mConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName className, IBinder service) {
            mService = IFactoryTest.Stub.asInterface(service);
            if (mService != null) {
                try {
                    mService.setFactoryTestResultListener(new IFactoryTestListener.Stub() {
                        @Override
                        public void onTestResult(int requestId, String name, boolean pass, Map<String, String> result) throws RemoteException {
                            //接收测试结果回调
                        }
                    });

                } catch (RemoteException e) {
                    throw new RuntimeException(e);
                }
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName arg0) {
            mService = null;
            bindService();
        }
    };

    protected void bindService() {
        Intent intent = new Intent("emdoor.intent.action.FACTORY_TEST_SERVICE");
        intent.setPackage("emdoor.test.factory");
        mContext.startService(intent);
        mContext.bindService(intent, mConnection, Context.BIND_AUTO_CREATE); // 绑定服务
    }

    @Override
    public GeneralResponse startMmiTest(String key, Map<String, String> parms) {
        Log.d(TAG, "startMmiTest key=" + key);

        if (mService != null) {
            //跨进程调用MMI测试应用
            try {
                boolean pass = mService.startMmiTest(0, key, parms);
                return new GeneralResponse(pass, pass ? "camera test pass" : "unknown error");
            } catch (RemoteException e) {
                return new GeneralResponse(false, e.getMessage());
            }
        } else {
            return new GeneralResponse(false, "mmi test service not ready");
        }
    }

    @Override
    public String getDeviceInfo(String key) {
        Log.d(TAG, "getDeviceInfo key=" + key);
        if ("sn".equals(key)) {
            return Build.getSerial();
        } else if ("sw_version".equals(key)) {
            return Build.DISPLAY;
        } else if ("wifi_mac".equals(key)) {
            return WifiUtils.readWifiAddress(mContext);
        } else if ("bt_mac".equals(key)) {
            return BluetoothUtils.readBluetoothAddress();
        }
        return "";
    }
}
