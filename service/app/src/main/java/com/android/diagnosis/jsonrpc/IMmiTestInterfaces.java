package com.android.diagnosis.jsonrpc;

import com.android.diagnosis.model.GeneralResponse;
import com.googlecode.jsonrpc4j.JsonRpcParam;

import java.util.Map;

public interface IMmiTestInterfaces {
    GeneralResponse startMmiTest(@JsonRpcParam("key") String key, @JsonRpcParam("input") Map<String, String> parms);

    String getDeviceInfo(@JsonRpcParam("key") String key);
}
