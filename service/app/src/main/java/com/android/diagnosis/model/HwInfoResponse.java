package com.android.diagnosis.model;

import android.os.Build;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.android.diagnosis.utils.BluetoothUtils;
import com.android.diagnosis.utils.EthernetUtil;


public class HwInfoResponse {

    public HwInfoResponse(String wifimacaddr, String ipAddressV4, String ipAddressV6) {
        hardware = new HardwareInfo();
        hardware.btmacaddr = BluetoothUtils.readBluetoothAddress();
        hardware.sn = Build.getSerial();
        hardware.model = Build.MODEL;
        hardware.ethmacaddr = EthernetUtil.getEthernetMacAddress();
        hardware.wifimacaddr = wifimacaddr;
        hardware.ipaddr = ipAddressV4;
        hardware.ipaddr_v6 = ipAddressV6;
    }

    @JsonSerialize
    HardwareInfo hardware;
}
