package com.android.diagnosis.factory;

import android.content.Context;
import android.os.Environment;
import android.os.PowerManager;
import android.os.RemoteException;
import android.util.Log;

import com.android.diagnosis.factory.cmd.CmdEmdoorReadProductInfo;
import com.android.diagnosis.factory.cmd.CmdEmdoorSystemSettings;
import com.android.diagnosis.factory.cmd.CmdEmdoorWriteProductInfo;
import com.android.diagnosis.factory.cmd.ITestCommand;
import com.android.diagnosis.utils.Utils;
import com.koushikdutta.async.http.server.AsyncHttpServer;
import com.koushikdutta.async.http.server.AsyncHttpServerRequest;
import com.koushikdutta.async.http.server.AsyncHttpServerResponse;
import com.koushikdutta.async.http.server.HttpServerRequestCallback;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import emdoor.test.factory.IFactoryTest;


public class FactoryCommandHandler {

    private static final String TAG = "FactoryService";

    private final Context mContext;
    private IFactoryTest mService;
    private final List<IFactoryCommandListener> listeners;

    public FactoryCommandHandler(Context context) {
        this.mContext = context;
        this.listeners = new ArrayList<>();

        PowerManager pm = (PowerManager) this.mContext.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "emdoor_factory:factory_service");
        wakeLock.acquire(10 * 60 * 1000L /*10 minutes*/);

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
        if (bytes.length == 6 && bytes[0] == (byte) 0xA0) {
            ITestCommand command = new CmdEmdoorReadProductInfo();
            command.run(mContext, bytes);
            byte[] data = command.createResponseToSend();
            sendResponse(data);
        } else if (bytes.length == 6 && bytes[0] == (byte) 0xA2) {
            //系统设置
            ITestCommand command = new CmdEmdoorSystemSettings();
            command.run(mContext, bytes);
            byte[] data = command.createResponseToSend();
            sendResponse(data);

        } else if (bytes.length >= 5 && bytes[0] == (byte) 0xA1 && bytes[2] == (byte) 0x01) {
            //信息写入指令
            ITestCommand command = new CmdEmdoorWriteProductInfo();
            command.run(mContext, bytes);
            byte[] data = command.createResponseToSend();
            sendResponse(data);
        } else {

        }
    }



    private void sendResponse(byte[] data) {
        for (IFactoryCommandListener listener :
                listeners) {
            listener.onTestResult(data);
        }
    }
}

