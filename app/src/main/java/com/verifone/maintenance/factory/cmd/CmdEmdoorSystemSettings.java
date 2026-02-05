package com.verifone.maintenance.factory.cmd;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.EthernetManager;
import android.net.IpConfiguration;
import android.net.LinkAddress;
import android.net.StaticIpConfiguration;
import android.net.TetheringManager;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.SystemProperties;
import android.util.Log;

import com.verifone.maintenance.utils.Utils;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.HashMap;


public class CmdEmdoorSystemSettings implements ITestCommand {

    private static final String TAG = "CmdEmdoorSystemSettings";

    public static final HashMap<String, String> ITEM_LIST = new HashMap<>();

    private String commandId;
    boolean success = false;
    private Context mContext;

    static {
        ITEM_LIST.put("A2 04", "screen_off");
        ITEM_LIST.put("A2 05", "screen_on");
        ITEM_LIST.put("A2 07", "power_off");
        ITEM_LIST.put("A2 0B", "usb_device_mode");
        ITEM_LIST.put("A2 0C", "ageing_auto_start");
        ITEM_LIST.put("A2 0D", "ethernet_tethering");
        ITEM_LIST.put("A2 0E", "ethernet_static_ip");
    }

    @Override
    public void run(Context context, byte[] command) {
        mContext = context;
        String hex = Utils.encodeHexString(command);
        commandId = hex.substring(0, 5);
        String key = ITEM_LIST.get(commandId);

        if (key != null) {
            switch (key) {
                case "screen_off":
                    setScreenOn(false);
                    break;
                case "screen_on":
                    setScreenOn(true);
                    break;
                case "usb_device_mode":
                    int mode = command[5];
                    setUsbMode(mode);
                    break;
                case "power_off":
                    powerOff();
                case "ageing_auto_start":
                    setAgeingTestAutoStart();
                    break;
                case "ethernet_tethering":
                    setEthernetTethering(command[2] == 1);
                    break;
                case "ethernet_static_ip":
                    setEthernetStaticIP();
                    break;

            }
        }
    }

    private void setEthernetStaticIP() {
        Log.d(TAG, "setEthernetStaticIP");

        IpConfiguration mIpConfiguration = new IpConfiguration();
        StaticIpConfiguration.Builder staticIpConfiguration = new StaticIpConfiguration.Builder();

        try {
            String ip = "192.168.222.3";
            String netMask = "255.255.255.0";

            staticIpConfiguration.setIpAddress(new LinkAddress(InetAddress.getByName(ip), getNetMaskInt(netMask)));
            staticIpConfiguration.setDomains(netMask);

            staticIpConfiguration.setGateway(InetAddress.getByName("192.168.222.1"));
            ArrayList<InetAddress> dnsAddresses = new ArrayList<>();
            dnsAddresses.add((Inet4Address) InetAddress.getByName("8.8.8.8"));
            dnsAddresses.add((Inet4Address) InetAddress.getByName("114.114.114.114"));
            staticIpConfiguration.setDnsServers(dnsAddresses);

        } catch (Exception e) {
            e.printStackTrace();
        }
        mIpConfiguration.setIpAssignment(IpConfiguration.IpAssignment.STATIC);
        mIpConfiguration.setStaticIpConfiguration(staticIpConfiguration.build());
        setConfiguration("eth0", mIpConfiguration);
        setEthernetEnabled(true);
        success = true;
    }


    private void setEthernetEnabled(boolean enabled) {
        EthernetManager mEthernetManager = (EthernetManager) mContext.getSystemService(Context.ETHERNET_SERVICE);
        mEthernetManager.setEthernetEnabled(enabled);
    }

    private void setConfiguration(String iface, IpConfiguration config) {
        EthernetManager mEthernetManager = (EthernetManager) mContext.getSystemService(Context.ETHERNET_SERVICE);

        try {
            Class<? extends EthernetManager> c = mEthernetManager.getClass();
            Method method = c.getMethod("setConfiguration", String.class, IpConfiguration.class);
            EthernetManager tempManager = mEthernetManager;
            method.setAccessible(true);
            method.invoke(tempManager, iface, config);

        } catch (Exception e) {
            Log.e(TAG, "setConfiguration: " + e.getMessage());
        }
    }


    private int getNetMaskInt(String netMask) {
        Log.d(TAG, "netMask =" + netMask);
        StringBuffer sbf;
        String str;
        int prefixLength = 0, count = 0;
        String[] split = netMask.split("\\.");
        for (int n = 0; n < split.length; n++) {
            sbf = toBin(Integer.parseInt(split[n]));
            str = sbf.reverse().toString();
            //Log.e("net", split[n] + "===" + str);
            count = 0;
            for (int i = 0; i < str.length(); i++) {
                i = str.indexOf('1', i);
                if (i == -1) {
                    break;
                }
                count++;
            }
            prefixLength += count;
        }
        return prefixLength;
    }

    private StringBuffer toBin(int x) {
        StringBuffer result = new StringBuffer();
        result.append(x % 2);
        x /= 2;
        while (x > 0) {
            result.append(x % 2);
            x /= 2;
        }
        return result;
    }

    private void setEthernetTethering(boolean enabled) {
        Log.d(TAG, "setEthernetTethering enabled=" + enabled);

        ConnectivityManager mCm = (ConnectivityManager) mContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (enabled) {
            mCm.startTethering(TetheringManager.TETHERING_ETHERNET, true, new ConnectivityManager.OnStartTetheringCallback() {
                @Override
                public void onTetheringStarted() {
                    super.onTetheringStarted();
                }
            }, null);
        } else {
            mCm.stopTethering(TetheringManager.TETHERING_ETHERNET);
        }
        success = true;
    }

    private void setAgeingTestAutoStart() {
        SystemProperties.set("persist.vendor.factory.ageing_auto_start", "true");
        success = true;
    }

    public void setUsbMode(int mode) {
        Log.d(TAG, "setUsbMode=" + mode);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
                SystemProperties.set("persist.sys.terminal.usbrole", String.valueOf(mode));
            }
        }).start();
        success = true;
    }


    private void powerOff() {
        Intent intent = new Intent(Intent.ACTION_REQUEST_SHUTDOWN);
        intent.putExtra(Intent.EXTRA_KEY_CONFIRM, false);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        mContext.startActivity(intent);
        success = true;
    }

    private void setScreenOn(boolean on) {
        Log.d(TAG, "setScreenOn=" + on);
        PowerManager powerManager = (PowerManager) mContext.getSystemService(Context.POWER_SERVICE);
        if (!on) {
            powerManager.goToSleep(SystemClock.uptimeMillis());
        } else {
            powerManager.wakeUp(SystemClock.uptimeMillis());
        }
        success = true;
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
