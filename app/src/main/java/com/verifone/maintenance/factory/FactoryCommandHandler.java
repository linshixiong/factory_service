package com.verifone.maintenance.factory;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Environment;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.RemoteException;
import android.util.Log;

import com.koushikdutta.async.http.server.AsyncHttpServer;
import com.koushikdutta.async.http.server.AsyncHttpServerRequest;
import com.koushikdutta.async.http.server.AsyncHttpServerResponse;
import com.koushikdutta.async.http.server.HttpServerRequestCallback;
import com.verifone.maintenance.factory.cmd.CmdEmdoorReadProductInfo;
import com.verifone.maintenance.factory.cmd.CmdEmdoorSystemSettings;
import com.verifone.maintenance.factory.cmd.CmdEmdoorWriteProductInfo;
import com.verifone.maintenance.factory.cmd.ITestCommand;
import com.verifone.maintenance.utils.Utils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import emdoor.test.factory.IFactoryTest;
import emdoor.test.factory.IFactoryTestListener;


public class FactoryCommandHandler {

    private static final String TAG = "FactoryService";

    private Context mContext;
    private boolean textCmdMode = false;
    private IFactoryTest mService;
    private List<IFactoryCommandListener> listeners;

    public FactoryCommandHandler(Context context) {
        this.mContext = context;
        this.listeners = new ArrayList<>();

        PowerManager pm = (PowerManager) this.mContext.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "emdoor_factory:factory_service");
        wakeLock.acquire(10 * 60 * 1000L /*10 minutes*/);

        bindService();
        startHttpServer();
    }

    public void addFactoryCommandListener(IFactoryCommandListener listener) {
        listeners.add(listener);
    }

    public void startHttpServer() {
        AsyncHttpServer httpServer = new AsyncHttpServer();
        httpServer.get("/file", new HttpServerRequestCallback() {
            @Override
            public void onRequest(AsyncHttpServerRequest request, AsyncHttpServerResponse response) {
                String name = request.getQuery().getString("name");
                String filePath = Environment.getExternalStorageDirectory().toString() + "/" + name;
                File file = new File(filePath);
                if (file.exists()) {
                    response.sendFile(file);
                } else {
                    response.code(404);
                    response.send("file not found");
                    Log.d(TAG, "file path = " + file.getAbsolutePath() + "not exist");
                }
            }
        });
        httpServer.listen(5000);
    }

    public void handleTestCommand(byte[] bytes) {
        String hexString = Utils.encodeHexString(bytes);
        Log.d(TAG, "receiveData = " + hexString);
        String cmd = new String(bytes);
        if (cmd.equals("text_mode")) {
            textCmdMode = true;

        } else if (cmd.equals("hex_mode")) {
            textCmdMode = false;
        }
        if (textCmdMode) {
            // Text mode command processing
            String[] input = cmd.split(" ");
            sendResponse(cmd.getBytes());
        } else {
            if (bytes.length == 6 && bytes[0] == (byte) 0xA0) {
                ITestCommand command = new CmdEmdoorReadProductInfo();
                command.run(mContext, bytes);
                byte[] data = command.createResponseToSend();
                sendResponse(data);

            } else if (bytes.length == 6 && bytes[0] == (byte) 0xA2) {
                // System settings command
                ITestCommand command = new CmdEmdoorSystemSettings();
                command.run(mContext, bytes);
                byte[] data = command.createResponseToSend();
                sendResponse(data);

            } else if (bytes.length >= 5 && bytes[0] == (byte) 0xA1 && bytes[2] == (byte) 0x01) {
                // Emdoor information write command
                ITestCommand command = new CmdEmdoorWriteProductInfo();
                command.run(mContext, bytes);
                byte[] data = command.createResponseToSend();
                sendResponse(data);
            } else {
                if (mService != null) {
                    try {
                        mService.handleTestCommand(bytes);
                    } catch (RemoteException e) {
                        throw new RuntimeException(e);
                    }
                }
            }
        }
    }


    private ServiceConnection mConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName className, IBinder service) {
            mService = IFactoryTest.Stub.asInterface(service);
            if (mService != null) {
                try {
                    mService.setFactoryTestResultListener(new IFactoryTestListener.Stub() {
                        @Override
                        public void onTestResult(byte[] data) throws RemoteException {
                            sendResponse(data);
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
        mContext.bindService(intent, mConnection, Context.BIND_AUTO_CREATE); // Bind service
    }


    public void stop() {
        if (mService != null) {
            mContext.unbindService(mConnection);
        }
    }

    private void sendResponse(byte[] data) {
        for (IFactoryCommandListener listener :
                listeners) {
            listener.onTestResult(data);
        }
    }
}

