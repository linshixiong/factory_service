package com.verifone.maintenance.factory.cmd;

import android.content.Context;
import android.util.Log;

import com.verifone.maintenance.utils.FileUtils;
import com.verifone.maintenance.utils.ShellExecutor;
import com.verifone.maintenance.utils.Utils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.util.HashMap;
import java.util.Set;

public class CmdEmdoorWriteProductInfo implements ITestCommand {

    private static final String TAG = "CmdEmdoorWriteProductInfo";

    public static final HashMap<String, String> ITEM_LIST = new HashMap<>();

    private String commandId;
    boolean success = false;

    static {
        ITEM_LIST.put("A1 00", "pcba_sn");
        ITEM_LIST.put("A1 01", "sn");
        ITEM_LIST.put("A1 02", "wifi_mac");
        ITEM_LIST.put("A1 03", "bt_mac");

        ITEM_LIST.put("A1 10", "mib_hw_version");
        ITEM_LIST.put("A1 11", "mib_model_number");
        ITEM_LIST.put("A1 12", "mib_part_number");
        ITEM_LIST.put("A1 13", "mib_lot_number");
        ITEM_LIST.put("A1 14", "mib_ptid");
        ITEM_LIST.put("A1 15", "mib_country");
        ITEM_LIST.put("A1 16", "mib_security_flag");
        ITEM_LIST.put("A1 17", "mib_secure_detamper");

    }

    @Override
    public void run(Context context, byte[] command) {
        String hex = Utils.encodeHexString(command);
        commandId = hex.substring(0, 5);
        String key = ITEM_LIST.get(commandId);
        byte[] data = Utils.subByte(command, 4, command.length - 4);
        String text = new String(data, StandardCharsets.US_ASCII);
        Log.d(TAG, "start emdoor write info " + key + "=" + text);

        if (key != null) {
            switch (key) {
                case "pcba_sn":
                    writePcbaSN(text);
                    break;
                case "sn":
                    writeSN(text);
                    break;
                case "wifi_mac":
                    writeWifiAddress(data);
                    break;
                case "bt_mac":
                    writeBluetoothAddress(data);
                    break;
                case "mib_hw_version":
                    writeMibHwVersion(text);
                    break;
                case "mib_model_number":
                    writeMibModelNumber(text);
                    break;
                case "mib_part_number":
                    writeMibPartNumber(text);
                    break;
                case "mib_lot_number":
                    writeMibLotNumber(text);
                    break;
                case "mib_ptid":
                    writeMibPtid(text);
                    break;
                case "mib_country":
                    writeMibCountry(text);
                    break;
                case "mib_security_flag":
                    writeMibSecurityFlag(text);
                    break;
                case "mib_secure_detamper":
                    writeMibSecureDetamper(text);
                    break;
            }
        }
    }

    private void writeMibSecureDetamper(String text) {
        try {
            FileUtils.writeFile("/mnt/vendor/mib/deviceInfo/secure_detamper", text);
            String read = FileUtils.readAllString("/mnt/vendor/mib/deviceInfo/secure_detamper");
            success = text.equals(read);
        } catch (IOException e) {
            success = false;
        }
    }

    private void writeMibSecurityFlag(String text) {
        try {
            FileUtils.writeFile("/mnt/vendor/mib/deviceInfo/security_flag", text);
            String read = FileUtils.readAllString("/mnt/vendor/mib/deviceInfo/security_flag");
            success = text.equals(read);
        } catch (IOException e) {
            success = false;
        }
    }

    private void writeMibCountry(String text) {
        try {
            FileUtils.writeFile("/mnt/vendor/mib/deviceInfo/country", text);
            String read = FileUtils.readAllString("/mnt/vendor/mib/deviceInfo/country");
            success = text.equals(read);
        } catch (IOException e) {
            success = false;
        }
    }

    private void writeMibPtid(String text) {
        try {
            FileUtils.writeFile("/mnt/vendor/mib/deviceInfo/PTIDNumber", text);
            String read = FileUtils.readAllString("/mnt/vendor/mib/deviceInfo/PTIDNumber");
            success = text.equals(read);
        } catch (IOException e) {
            success = false;
        }
    }


    private void writeMibHwVersion(String value) {
        try {
            FileUtils.writeFile("/mnt/vendor/mib/deviceInfo/HwVersion", value);
            String read = FileUtils.readAllString("/mnt/vendor/mib/deviceInfo/HwVersion");
            success = value.equals(read);
        } catch (IOException e) {
            success = false;
        }
    }

    private void writeMibModelNumber(String value) {
        try {
            FileUtils.writeFile("/mnt/vendor/mib/deviceInfo/ModelNumber", value);
            String read = FileUtils.readAllString("/mnt/vendor/mib/deviceInfo/ModelNumber");
            success = value.equals(read);
        } catch (IOException e) {
            success = false;
        }
    }

    private void writeMibLotNumber(String value) {
        try {
            FileUtils.writeFile("/mnt/vendor/mib/deviceInfo/LotNumber", value);
            String read = FileUtils.readAllString("/mnt/vendor/mib/deviceInfo/LotNumber");
            success = value.equals(read);
        } catch (IOException e) {
            success = false;
        }
    }

    private void writeMibPartNumber(String value) {
        try {
            FileUtils.writeFile("/mnt/vendor/mib/deviceInfo/PartNumber", value);
            String read = FileUtils.readAllString("/mnt/vendor/mib/deviceInfo/PartNumber");
            success = value.equals(read);
        } catch (IOException e) {
            success = false;
        }
    }

    private void writeWifiAddress(byte[] mac) {
        try {
            String macHexString = Utils.encodeHexString(mac).replace(" ", "");
            Log.d(TAG, "writeWifiAddress = " + macHexString);
            String input = String.format("Intf0MacAddress=%s\nEND", macHexString);
            FileUtils.writeFile("/mnt/vendor/persist/wlan_mac.bin", input);
            String read = FileUtils.readAllString("/mnt/vendor/persist/wlan_mac.bin");

            if (!input.equals(read)) {
                success = false;
                return;
            }

            FileUtils.writeFile("/mnt/vendor/mib/deviceInfo/WifiAddress", macHexString);
            read = FileUtils.readAllString("/mnt/vendor/mib/deviceInfo/WifiAddress");
            success = macHexString.equals(read);

            if (success) {
                File file = new File("/data/misc/apexdata/com.android.wifi/WifiConfigStore.xml");
                if (file.exists()) {
                    success = file.delete();
                }
            }
        } catch (IOException e) {
            success = false;
        }
    }

    private void writeBluetoothAddress(byte[] mac) {
        String macHexString = Utils.encodeHexString(mac).replace(" ", "");
        Log.d(TAG, "writeBluetoothAddress = " + macHexString);
        byte[] data = new byte[9];

        data[0] = 0x01;
        data[1] = 0x01;
        data[2] = 0x06;
        data[3] = mac[5];
        data[4] = mac[4];
        data[5] = mac[3];
        data[6] = mac[2];
        data[7] = mac[1];
        data[8] = mac[0];

        try {
            success = FileUtils.writeFile("/mnt/vendor/persist/bluetooth/.bt_nv.bin", data);

            Path path = Paths.get("/mnt/vendor/persist/bluetooth/");
            Set<PosixFilePermission> perms = Files.readAttributes(path, PosixFileAttributes.class).permissions();
            perms.add(PosixFilePermission.OWNER_WRITE);
            perms.add(PosixFilePermission.OWNER_READ);
            perms.add(PosixFilePermission.OWNER_EXECUTE);
            perms.add(PosixFilePermission.GROUP_WRITE);
            perms.add(PosixFilePermission.GROUP_READ);
            perms.add(PosixFilePermission.GROUP_EXECUTE);
            perms.add(PosixFilePermission.OTHERS_READ);
            Files.setPosixFilePermissions(path, perms);


        } catch (IOException e) {
            e.printStackTrace();
            success = false;
        }

        if (success) {
            try {
                FileUtils.writeFile("/mnt/vendor/mib/deviceInfo/BTAddress", macHexString);
                String read = FileUtils.readAllString("/mnt/vendor/mib/deviceInfo/BTAddress");
                success = macHexString.equals(read);
            } catch (IOException e) {
                success = false;
            }
        }
    }

    private void writeSN(String sn) {
        Log.d(TAG, "writeSN = " + sn);
        try {
            ShellExecutor shellExecutor = new ShellExecutor();
            shellExecutor.exec(String.format("mkdir /mnt/vendor/persist/sn;echo_sync %s /mnt/vendor/persist/sn/serialno", sn), 300);
            String read = FileUtils.readAllString("/mnt/vendor/persist/sn/serialno");
            if (!sn.equals(read)) {
                success = false;
                return;
            }
            FileUtils.writeFile("/mnt/vendor/mib/deviceInfo/SerialNumber", sn);
            read = FileUtils.readAllString("/mnt/vendor/mib/deviceInfo/SerialNumber");
            success = sn.equals(read);
        } catch (IOException e) {
            success = false;
        }
    }

    private void writePcbaSN(String pcba) {
        try {
            ShellExecutor shellExecutor = new ShellExecutor();
            shellExecutor.exec(String.format("mkdir /mnt/vendor/persist/sn;echo_sync %s /mnt/vendor/persist/sn/pcba_sn", pcba), 300);
            String read = FileUtils.readAllString("/mnt/vendor/persist/sn/pcba_sn");
            Log.d(TAG, "writePcbaSN = " + pcba);
            success = pcba.equals(read);
        } catch (IOException e) {
            success = false;
        }
    }

    @Override
    public byte[] createResponseToSend() {
        byte[] dataHead = Utils.hexToBytes("F0" + commandId);
        ByteArrayOutputStream byteOut = new ByteArrayOutputStream();
        byteOut.writeBytes(dataHead);
        byteOut.write(success ? 1 : 2);
        byteOut.write(0);
        byteOut.write(0);
        return byteOut.toByteArray();
    }
}
