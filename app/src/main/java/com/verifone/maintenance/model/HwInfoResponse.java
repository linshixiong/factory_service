package com.verifone.maintenance.model;

import android.os.Build;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.verifone.maintenance.utils.BluetoothUtils;
import com.verifone.maintenance.utils.EthernetUtil;
import com.verifone.maintenance.utils.MIBUtils;


public class HwInfoResponse {

    public HwInfoResponse(String wifimacaddr, String ipAddressV4, String ipAddressV6) {
        hardware = new HardwareInfo();
        hardware.btmacaddr = BluetoothUtils.readBluetoothAddress();
        hardware.sn = Build.getSerial();
        hardware.model = MIBUtils.readMibModelNumber();
        hardware.ethmacaddr = EthernetUtil.getEthernetMacAddress();
        hardware.rev = MIBUtils.readMibHwVersion();
        hardware.lot = MIBUtils.readMibLotNumber();
        hardware.pn = MIBUtils.readMibPartNumber();
        hardware.wifimacaddr = wifimacaddr;
        hardware.ipaddr = ipAddressV4;
        hardware.ipaddr_v6 = ipAddressV6;
    }

    @JsonSerialize
    HardwareInfo hardware;
}
