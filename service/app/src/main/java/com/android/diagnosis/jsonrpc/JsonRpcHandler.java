package com.android.diagnosis.jsonrpc;

import android.content.Context;
import android.util.Log;

import com.googlecode.jsonrpc4j.JsonRpcServer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import kotlin.jvm.Volatile;

public class JsonRpcHandler {

    private static final String TAG = "JsonRpcHandler";

    @Volatile
    private static volatile JsonRpcHandler INSTANCE = null;

    private JsonRpcServer jsonRpcServer;
    private JsonRpcServer jsonRpcServerFactory;

    // 私有构造函数
    private JsonRpcHandler() {

    }


    // 单例模式：双重检查锁定
    public static JsonRpcHandler getInstance() {
        if (INSTANCE == null) {
            synchronized (JsonRpcHandler.class) {
                if (INSTANCE == null) {
                    INSTANCE = new JsonRpcHandler();
                }
            }
        }
        return INSTANCE;
    }

    public void init(Context context) {
        // 对应 Kotlin 的 init 代码块
        IMaintenanceMode maintenanceService = new MaintenanceModeImpl(context);
        IMmiTestInterfaces mmiTest = new MmiTestImpl(context);

        // 初始化 JsonRpcServer
        this.jsonRpcServer = new JsonRpcServer(maintenanceService, IMaintenanceMode.class);
        this.jsonRpcServerFactory = new JsonRpcServer(mmiTest, IMmiTestInterfaces.class);
    }

    public String processRequest(String requestJson) {
        Log.d(TAG, "processRequest request=" + requestJson);
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        try {
            ByteArrayInputStream inputStream = new ByteArrayInputStream(
                    requestJson.getBytes(StandardCharsets.UTF_8)
            );

            // 根据业务逻辑分发请求
            if (requestJson.contains("biom_")) {
                Log.d(TAG, "handle verifone maintenance mode request");
                jsonRpcServer.handleRequest(inputStream, byteArrayOutputStream);
            } else {
                Log.d(TAG, "handle factory mmi test request");
                jsonRpcServerFactory.handleRequest(inputStream, byteArrayOutputStream);
            }

            String response = byteArrayOutputStream.toString(StandardCharsets.UTF_8.name());
            Log.d(TAG, "processRequest response=" + response);
            return response;

        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}