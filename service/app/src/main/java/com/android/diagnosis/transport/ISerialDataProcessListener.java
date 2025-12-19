package com.android.diagnosis.transport;

public interface ISerialDataProcessListener {
    void onJsonRpcString(String json);

    void onHexData(byte[] data);
}
