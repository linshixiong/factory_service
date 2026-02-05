package com.verifone.maintenance.factory.testcase;

import android.content.Intent;
import android.nfc.cardemulation.HostApduService;
import android.os.Bundle;
import android.util.Log;

import java.util.Arrays;


public class NfcHostApduService extends HostApduService {

    private static final String TAG = "NfcTest";
    private static final String SAMPLE_AID = "F0010203040506";
    private static final byte[] SELECT_OK = hexStringToByteArray("9000");

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "start NfcHostApduService ...  ");

    }


    @Override
    public byte[] processCommandApdu(byte[] apdu, Bundle extras) {
        Log.d(TAG, "Received APDU: " + toHex(apdu));
        if (isSelectAidApdu(apdu)) {
            Log.d(TAG, "App selected");
            Intent intent=new Intent("NFC_APDU_SELECT_OK");
            sendBroadcast(intent);
            return concatenate("HelloPhone".getBytes(), SELECT_OK);
        }
        return SELECT_OK;
    }

    @Override
    public void onDeactivated(int reason) {
        Log.d(TAG, "Deactivated: " + reason);
    }

    private boolean isSelectAidApdu(byte[] apdu) {
        return apdu.length >= 4 &&
                apdu[0] == (byte) 0x00 &&
                apdu[1] == (byte) 0xA4 &&
                apdu[2] == (byte) 0x04 &&
                apdu[3] == (byte) 0x00;
    }

    private byte[] concatenate(byte[] a, byte[] b) {
        byte[] result = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, result, a.length, b.length);
        return result;
    }


    public static byte[] hexStringToByteArray(String s) {
        int len = s.length();
        if (len % 2 != 0) {
            throw new IllegalArgumentException("Hex string must have even length");
        }

        byte[] data = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            data[i / 2] = (byte) ((Character.digit(s.charAt(i), 16) << 4)
                    + Character.digit(s.charAt(i + 1), 16));
        }
        return data;
    }

    public static String toHex(byte[] data) {
        if (data == null) return null;
        StringBuilder sb = new StringBuilder(data.length * 2);
        for (byte b : data) {
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }
}
