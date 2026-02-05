package com.verifone.maintenance.factory.testcase;

import android.content.Context;
import android.net.EthernetManager;
import android.net.IpConfiguration;
import android.net.LinkAddress;
import android.net.StaticIpConfiguration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.verifone.maintenance.R;
import com.verifone.maintenance.factory.abs.AbsFragment;
import com.verifone.maintenance.factory.abs.CountDownButton;
import com.verifone.maintenance.utils.FileUtils;

import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;


public class EthernetFgmt extends AbsFragment implements Handler.Callback {

    private static final String TAG = "EthernetFgmt2";
    private TextView connectStatus;
    private TextView macAddress;
    private TextView tvMsg;
    private Handler mTestHandler;
    private CountDownButton countDownButton;
    private Handler mHandler = new Handler(Looper.getMainLooper(), this);

    @Override
    protected void setTestItemInfo() {

    }

    @Override
    protected void inflateChildView(LayoutInflater inflater, ViewGroup container) {
        inflater.inflate(R.layout.fgmt_ethernet, container, true);
    }

    @Override
    protected void onChildViewCreated(View view, Bundle savedInstanceState) {
        setButtonEnabled(true, false);
        connectStatus = $(R.id.status);
        macAddress = $(R.id.mac_address);
        tvMsg = $(R.id.tvMsg);
        mTestHandler = new Handler();
        mTestHandler.post(testRunnable);
        countDownButton = $(R.id.coundown_btn);

        countDownButton.startCountDown(10000);
        mHandler.postDelayed(overtimeThread, 10000);

    }

    private Runnable overtimeThread = () -> {
        performClick(false);
    };

    private final Runnable testRunnable = new Runnable() {
        @Override
        public void run() {
            boolean isEthernetConnected = isEthernetConnected();

            if (isEthernetConnected) {
                connectStatus.setText("已连接");
                tvMsg.setVisibility(View.GONE);
                macAddress.setText(getEthernetMac());
                setEthernetStaticIP();
                autoPerformClick(true, 1000);
            } else {
                connectStatus.setText("未连接");
                tvMsg.setVisibility(View.VISIBLE);
            }
            mTestHandler.postDelayed(testRunnable, 500);
        }
    };


    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mTestHandler.removeCallbacks(testRunnable);
        mHandler.removeCallbacks(overtimeThread);
    }

    /**
     * 判断以太网网络是否可用
     *
     * @return
     */
    public static boolean isEthernetConnected() {
        String result = FileUtils.readString("/sys/class/net/eth0/carrier");
        return "1".equals(result);
    }

    /**
     * 判断对象是否为空
     *
     * @param object
     * @return
     */
    public static boolean isNullObject(Object object) {
        if (object == null) {
            return true;
        }
        return false;
    }


    public String getEthernetMac() {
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


    @Override
    public boolean handleMessage(Message msg) {
        return false;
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

            //staticIpConfiguration.setGateway(InetAddress.getByName("192.168.222.1"));
            //ArrayList<InetAddress> dnsAddresses = new ArrayList<>();
            //dnsAddresses.add((Inet4Address) InetAddress.getByName("8.8.8.8"));
            //dnsAddresses.add((Inet4Address) InetAddress.getByName("114.114.114.114"));
            //staticIpConfiguration.setDnsServers(dnsAddresses);

        } catch (Exception e) {
            e.printStackTrace();
        }
        mIpConfiguration.setIpAssignment(IpConfiguration.IpAssignment.STATIC);
        mIpConfiguration.setStaticIpConfiguration(staticIpConfiguration.build());
        setConfiguration("eth0", mIpConfiguration);
        setEthernetEnabled(true);
    }


    private void setEthernetEnabled(boolean enabled) {
        EthernetManager mEthernetManager = (EthernetManager) getSystemService(Context.ETHERNET_SERVICE);
        mEthernetManager.setEthernetEnabled(enabled);
    }

    private void setConfiguration(String iface, IpConfiguration config) {
        EthernetManager mEthernetManager = (EthernetManager) getSystemService(Context.ETHERNET_SERVICE);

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

}
