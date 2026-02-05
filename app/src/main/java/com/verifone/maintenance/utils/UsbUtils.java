package com.verifone.maintenance.utils;

import android.os.SystemProperties;

public class UsbUtils {
    public static String getUSBRole() {
        int role = SystemProperties.getInt("persist.sys.terminal.usbrole", 0);
        if (role == 0) {
            return "host";
        } else {
            return "device";
        }
    }

    public static void setUSBRole(String role) {
        if ("host".equals(role)) {
            SystemProperties.set("persist.sys.terminal.usbrole", "0");
        } else {
            SystemProperties.set("persist.sys.terminal.usbrole", "1");
        }
    }
}
