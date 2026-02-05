package com.verifone.maintenance.utils;

import android.os.Build;
import android.os.SystemProperties;

public class MIBUtils {

    public static String readMibLotNumber() {
        return SystemProperties.get("persist.vendor.sys.mib.lot_number");
    }

    public static String readMibPartNumber() {
        return SystemProperties.get("persist.vendor.sys.mib.part_number");
    }

    public static String readMibModelNumber() {
        String model = SystemProperties.get("persist.vendor.sys.mib.model_number", null);
        if (model == null) {
            return Build.MODEL;
        } else {
            return model;
        }
    }

    public static String readMibHwVersion() {
        return SystemProperties.get("persist.vendor.sys.mib.hw_revision");
    }
}
