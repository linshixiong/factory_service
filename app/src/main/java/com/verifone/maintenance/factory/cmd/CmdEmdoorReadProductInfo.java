package com.verifone.maintenance.factory.cmd;

import android.app.ActivityManager;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.SystemProperties;
import android.util.Log;

import com.verifone.maintenance.utils.FileUtils;
import com.verifone.maintenance.utils.Utils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Enumeration;
import java.util.HashMap;


public class CmdEmdoorReadProductInfo implements ITestCommand {


    private static final String TAG = "CmdEmdoorReadProductInfo";

    public static final HashMap<String, String> ITEM_LIST = new HashMap<>();

    private String commandId;
    private byte[] response;
    private Context mContext;

    static {
        ITEM_LIST.put("A0 00", "sn");
        ITEM_LIST.put("A0 01", "version");
        ITEM_LIST.put("A0 02", "wifi_mac");
        ITEM_LIST.put("A0 03", "bt_mac");
        ITEM_LIST.put("A0 04", "ethernet_mac");
        ITEM_LIST.put("A0 05", "ethernet_ip");
        ITEM_LIST.put("A0 08", "ram_size");
        ITEM_LIST.put("A0 09", "rom_size");
        ITEM_LIST.put("A0 0A", "pcba_sn");

        ITEM_LIST.put("A0 10", "mib_hw_version");
        ITEM_LIST.put("A0 11", "mib_model_number");
        ITEM_LIST.put("A0 12", "mib_part_number");
        ITEM_LIST.put("A0 13", "mib_lot_number");

        ITEM_LIST.put("A0 14", "mib_ptid");
        ITEM_LIST.put("A0 15", "mib_country");
        ITEM_LIST.put("A0 16", "mib_security_flag");
        ITEM_LIST.put("A0 17", "mib_secure_detamper");
        ITEM_LIST.put("A0 18", "camera_otp_version");
        ITEM_LIST.put("A0 19", "camera_otp_info");
        ITEM_LIST.put("A0 20", "ageing_test_result");


    }

    @Override
    public void run(Context context, byte[] command) {
        this.mContext = context;
        String hex = Utils.encodeHexString(command);
        commandId = hex.substring(0, 5);
        String key = ITEM_LIST.get(commandId);
        String result = null;
        if (key != null) {
            switch (key) {
                case "pcba_sn":
                    result = readPcbaSN();
                    break;
                case "version":
                    result = getSysVersion();
                    break;
                case "sn":
                    result = readSN();
                    break;
                case "wifi_mac":
                    result = readWifiAddress();
                    break;
                case "bt_mac":
                    result = readBluetoothAddress();
                    break;
                case "rom_size":
                    result = readRomStorageSize();
                    break;
                case "ram_size":
                    result = readRamSize();
                    break;
                case "ethernet_ip":
                    result = getLocalIp();
                    break;
                case "ethernet_mac":
                    result = getEthernetMacAddress();
                    break;
                case "mib_hw_version":
                    result = readMibHwVersion();
                    break;
                case "mib_model_number":
                    result = readMibModelNumber();
                    break;
                case "mib_part_number":
                    result = readMibPartNumber();
                    break;
                case "mib_lot_number":
                    result = readMibLotNumber();
                    break;
                case "ageing_test_result":
                    result = readAgeingTestResult();
                    break;
                case "mib_ptid":
                    result = readMibPtid();
                    break;
                case "mib_country":
                    result = readMibCountry();
                    break;
                case "mib_security_flag":
                    result = readMibSecurityFlag();
                    break;
                case "mib_secure_detamper":
                    result = readMibSecureDetamper();
                    break;
                case "camera_otp_version":
                    result = readCameraOTPVersion();
                    break;
                case "camera_otp_info":
                    result = readCameraOTPInfo();
                    break;
            }

            byte[] dataHead = Utils.hexToBytes("F1" + commandId);
            ByteArrayOutputStream byteOut = new ByteArrayOutputStream();
            byteOut.writeBytes(dataHead);

            if (result != null) {
                Log.d(TAG, "result=" + result);
                byte[] resultData = result.getBytes();
                byteOut.write(resultData.length);
                byteOut.writeBytes(resultData);
            } else {
                byteOut.write(0);
            }

            response = byteOut.toByteArray();
        }
    }

    private String readMibSecureDetamper() {
        return FileUtils.readString("/mnt/vendor/mib/deviceInfo/secure_detamper");
    }

    private String readMibSecurityFlag() {
        return FileUtils.readString("/mnt/vendor/mib/deviceInfo/security_flag");
    }

    private String readMibCountry() {
        return FileUtils.readString("/mnt/vendor/mib/deviceInfo/country");
    }

    private String readMibPtid() {
        return FileUtils.readString("/mnt/vendor/mib/deviceInfo/PTIDNumber");
    }

    private String readAgeingTestResult() {
        return SystemProperties.get("persist.vendor.factory.ageing_result", "false");
    }

    private String readMibLotNumber() {
        return FileUtils.readString("/mnt/vendor/mib/deviceInfo/LotNumber");
    }

    private String readMibPartNumber() {
        return FileUtils.readString("/mnt/vendor/mib/deviceInfo/PartNumber");
    }

    private String readMibModelNumber() {
        return FileUtils.readString("/mnt/vendor/mib/deviceInfo/ModelNumber");
    }

    private String readMibHwVersion() {
        return FileUtils.readString("/mnt/vendor/mib/deviceInfo/HwVersion");
    }

    private String readCameraOTPVersion() {
        return FileUtils.readString("/sys/devices/virtual/misc/caminfo/otp_fwver");
    }

    private String readCameraOTPInfo() {
        return FileUtils.readString("/sys/devices/virtual/misc/caminfo/otp_info");
    }

    private String getEthernetMacAddress() {
        String ethernetMac = null;
        try {
            NetworkInterface NIC = NetworkInterface.getByName("eth0");
            if (NIC != null) {
                byte[] buf = NIC.getHardwareAddress();
                ethernetMac = byteHexString(buf);
            } else {
                return "未知";
            }
        } catch (SocketException e) {
            e.printStackTrace();
        }
        return ethernetMac;
    }

    /*
     * 字节数组转16进制字符串
     */
    public String byteHexString(byte[] array) {
        StringBuilder builder = new StringBuilder();

        for (byte b : array) {
            String hex = Integer.toHexString(b & 0xFF);
            if (hex.length() == 1) {
                hex = '0' + hex;
            }
            builder.append(hex);
        }

        return builder.toString().toUpperCase();
    }

    private String getSysVersion() {
        return SystemProperties.get("ro.build.display.id");
    }

    private String readWifiAddress() {
        WifiManager manager = (WifiManager) mContext.getSystemService(Context.WIFI_SERVICE);
        try {
            final String[] mac = manager.getFactoryMacAddresses();
            if (mac.length > 0) {
                return mac[0].toUpperCase().replace(":", "");
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
        return "";
    }

    private String readBluetoothAddress() {
        try {
            BluetoothAdapter bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
            final String mac = bluetoothAdapter.getAddress();
            if (mac != null) {
                return mac.replace(":", "");
            } else {
                // Handle placeholder address or null value returned
                return null; // Alternatively, return a default value or handle differently
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }


    private String readSN() {
        return Build.getSerial();
    }


    private String readPcbaSN() {
        return FileUtils.readString("/mnt/vendor/persist/sn/pcba_sn");
    }


    private String readRomStorageSize() {
        String storageTotal = null;
        try {
            storageTotal = getEmmcDensity();
            Log.d(TAG, "readRomStorageSize=" + storageTotal);
            return storageTotal;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }


    private String readRamSize() {
        ActivityManager manager = (ActivityManager) mContext.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(info);
        final float total = (info.totalMem >> 17) / 8.0f;
        return String.valueOf(Math.ceil(total / 1024f));
    }

    @Override
    public byte[] createResponseToSend() {
        return response;
    }


    private static String intIP2StringIP(int ip) {
        return (ip & 0xFF) + "." +
                ((ip >> 8) & 0xFF) + "." +
                ((ip >> 16) & 0xFF) + "." +
                (ip >> 24 & 0xFF);
    }


    // 获取有线网IP
    private static String getLocalIp() {
        try {
            for (Enumeration<NetworkInterface> en = NetworkInterface
                    .getNetworkInterfaces(); en.hasMoreElements(); ) {
                NetworkInterface intf = en.nextElement();
                if (!intf.getName().equals("eth0")) {
                    continue;
                }
                for (Enumeration<InetAddress> enumIpAddr = intf.getInetAddresses(); enumIpAddr.hasMoreElements(); ) {
                    InetAddress inetAddress = enumIpAddr.nextElement();
                    if (!inetAddress.isLoopbackAddress()
                            && inetAddress instanceof Inet4Address) {
                        return inetAddress.getHostAddress();
                    }
                }
            }
        } catch (SocketException ex) {
            ex.printStackTrace();
        }
        return null;

    }

    private String getEmmcDensity() throws IOException {
        String densityStr = FileUtils.readAllString("/proc/partitions");

        String[] densitys = densityStr.split("\n");

        for (int i = 0; i < densitys.length; i++) {
            if (densitys[i].contains("mmcblk0") && !densitys[i].contains("mmcblk0p")) {
                densityStr = densitys[i];
            }
        }
        densitys = densityStr.split("\\s+");
        String density = densitys[densitys.length - 2];

        density = convertKBtoGB(Long.parseLong(density));
        return density.trim();

    }

    public String convertKBtoGB(long kbValue) {
        int gbValue = (int) (kbValue / 1048576.0);
        if (gbValue < 8) {
            gbValue = 8;
        } else if (gbValue < 16) {
            gbValue = 16;
        } else if (gbValue < 32) {
            gbValue = 32;
        } else if (gbValue < 64) {
            gbValue = 64;
        }
        return String.valueOf(gbValue);
    }

}
