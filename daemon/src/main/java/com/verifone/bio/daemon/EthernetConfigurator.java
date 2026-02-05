package com.verifone.bio.daemon;

import android.content.Context;
import android.database.ContentObserver;
import android.net.ConnectivityManager;
import android.net.EthernetManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Handler;
import android.provider.Settings;
import android.util.Log;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class EthernetConfigurator {
    private final String TAG = "EthernetConfigurator";
    private Context mContext;
    private EthernetManager ethernetManager;
    private int mEthernetState = -1;

    public static final String ETHERNET_USE_STATIC_IP = "ETHERNET_USE_STATIC_IP";
    public static final String ETHERNET_STATIC_DNS2 = "ETHERNET_STATIC_DNS2";
    public static final String ETHERNET_STATIC_DNS1 = "ETHERNET_STATIC_DNS1";
    public static final String ETHERNET_STATIC_GATEWAY = "ETHERNET_STATIC_GATEWAY";
    public static final String ETHERNET_STATIC_IP = "ETHERNET_STATIC_IP";
    public static final String ETHERNET_STATIC_NETMASK = "ETHERNET_STATIC_NETMASK";

    public static final String ETHERNET_USB0_USE_STATIC_IP = "ETHERNET_USB0_USE_STATIC_IP";
    public static final String ETHERNET_USB0_STATIC_DNS2 = "ETHERNET_USB0_STATIC_DNS2";
    public static final String ETHERNET_USB0_STATIC_DNS1 = "ETHERNET_USB0_STATIC_DNS1";
    public static final String ETHERNET_USB0_STATIC_GATEWAY = "ETHERNET_USB0_STATIC_GATEWAY";
    public static final String ETHERNET_USB0_STATIC_IP = "ETHERNET_USB0_STATIC_IP";
    public static final String ETHERNET_USB0_STATIC_NETMASK = "ETHERNET_USB0_STATIC_NETMASK";

    private final EthernetStaticObserver mStaticObserverEth0 = new EthernetStaticObserver();
    private final EthernetStaticObserver mStaticObserverUsb0 = new EthernetStaticObserver();

    public EthernetConfigurator(Context context) {
        this.mContext = context;
        ethernetManager = (EthernetManager) this.mContext.getSystemService(Context.ETHERNET_SERVICE);


        ethernetManager.addInterfaceStateListener(context.getMainExecutor(), (iface, state, role, configuration) -> {
            if (mEthernetState != state) {
                Log.d(TAG, "onInterfaceStateChanged ,interface =" + iface + ",state=" + state);
                mEthernetState = state;
                if (state != EthernetManager.STATE_LINK_UP) {
                    return;
                }
                if (iface.equals("eth0")) {
                    EthernetUtil.setEthernetStaticIP(mContext, "eth0", false, "192.168.137.2", "255.255.255.0", "192.168.137.1", null, null);
                    for (int i = 0; i < 10; i++) {
                        try {
                            Thread.sleep(100);
                        } catch (InterruptedException e) {
                            throw new RuntimeException(e);
                        }
                        if (isEthernetConnected()) {
                            break;
                        }
                    }
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            Log.d(TAG, "performPortCheck");
                            boolean pass = performPortCheck("192.168.137.1", 53, 200);
                            Log.d(TAG, "performPortCheck pass=" + pass);
                            if (!pass) {
                                sendUdpPackage("hello world");
                            }
                        }
                    }).start();
                } else {
                    updateEthernetIpConfig(iface);
                }
            }
        });


        mContext.getContentResolver().registerContentObserver(Settings.System.getUriFor(ETHERNET_USE_STATIC_IP), false, mStaticObserverEth0);
        mContext.getContentResolver().registerContentObserver(Settings.System.getUriFor(ETHERNET_STATIC_IP), false, mStaticObserverEth0);
        mContext.getContentResolver().registerContentObserver(Settings.System.getUriFor(ETHERNET_STATIC_NETMASK), false, mStaticObserverEth0);
        mContext.getContentResolver().registerContentObserver(Settings.System.getUriFor(ETHERNET_STATIC_GATEWAY), false, mStaticObserverEth0);
        mContext.getContentResolver().registerContentObserver(Settings.System.getUriFor(ETHERNET_STATIC_DNS1), false, mStaticObserverEth0);
        mContext.getContentResolver().registerContentObserver(Settings.System.getUriFor(ETHERNET_STATIC_DNS2), false, mStaticObserverEth0);

        mContext.getContentResolver().registerContentObserver(Settings.System.getUriFor(ETHERNET_USB0_USE_STATIC_IP), false, mStaticObserverUsb0);
        mContext.getContentResolver().registerContentObserver(Settings.System.getUriFor(ETHERNET_USB0_STATIC_IP), false, mStaticObserverUsb0);
        mContext.getContentResolver().registerContentObserver(Settings.System.getUriFor(ETHERNET_USB0_STATIC_NETMASK), false, mStaticObserverUsb0);
        mContext.getContentResolver().registerContentObserver(Settings.System.getUriFor(ETHERNET_USB0_STATIC_GATEWAY), false, mStaticObserverUsb0);
        mContext.getContentResolver().registerContentObserver(Settings.System.getUriFor(ETHERNET_USB0_STATIC_DNS1), false, mStaticObserverUsb0);
        mContext.getContentResolver().registerContentObserver(Settings.System.getUriFor(ETHERNET_USB0_STATIC_DNS2), false, mStaticObserverUsb0);

    }


    public boolean isEthernetConnected() {
        ConnectivityManager mConnectivityManager = (ConnectivityManager) mContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo mInternetNetWorkInfo = mConnectivityManager.getNetworkInfo(ConnectivityManager.TYPE_ETHERNET);
        if (mInternetNetWorkInfo == null) {
            return false;
        }
        return mInternetNetWorkInfo.isConnected() && mInternetNetWorkInfo.isAvailable();
    }

    private static boolean performPortCheck(String ipAddress, int port, int timeoutMs) {
        Socket socket = new Socket();
        try {
            // 1. Create target address
            InetSocketAddress socketAddress = new InetSocketAddress(ipAddress, port);

            // 2. Attempt to connect with timeout
            socket.connect(socketAddress, timeoutMs);

            return true; // Connection successful
        } catch (IOException e) {
            // Connection failed, timeout, or address error
            e.printStackTrace();
            return false;
        } finally {
            // 3. Ensure socket is closed
            try {
                if (socket != null) {
                    socket.close();
                }
            } catch (IOException ignored) {
                // Ignore errors during close
            }
        }
    }

    public void sendUdpPackage(String message) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                sendUdpPackage(message, 8888);
            }
        }).start();
    }

    public void sendUdpPackage(String message, int port) {


        try (DatagramSocket socket = new DatagramSocket(new InetSocketAddress("192.168.137.2", port))) {
            socket.setSoTimeout(300);

            byte[] sendData = message.getBytes(StandardCharsets.UTF_8);

            InetAddress broadcastAddress = InetAddress.getByName("255.255.255.255");
            DatagramPacket sendPacket = new DatagramPacket(sendData, sendData.length, broadcastAddress, port);

            socket.send(sendPacket);
            Log.d(TAG, "Send UDP package data=" + message);

            byte[] receiveData = new byte[1024];
            DatagramPacket receivePacket = new DatagramPacket(receiveData, receiveData.length);

            socket.receive(receivePacket);
            String sentence = new String(receivePacket.getData(), 0, receivePacket.getLength());
            Log.i(TAG, "Received message from " + receivePacket.getAddress().getHostAddress() + ":" + receivePacket.getPort() + ": " + sentence);

        } catch (IOException e) {
            Log.d(TAG, "Send UDP package error :" + e);
            updateEthernetIpConfig("eth0");
        }
    }


    private final class EthernetStaticObserver extends ContentObserver {
        public EthernetStaticObserver() {
            super(new Handler());
        }

        @Override
        public void onChange(boolean selfChange, Uri uri, int userId) {
            super.onChange(selfChange, uri, userId);
            Log.d(TAG, "onChange " + uri.toString());
            if (uri.toString().contains("USB0")) {
                updateEthernetIpConfig("usb0");
            } else {
                updateEthernetIpConfig("eth0");
            }
        }
    }

    private void updateEthernetIpConfig(String iface) {
        Log.d(TAG, "updateEthernetIpConfig " + iface);
        if ("usb0".equals(iface)) {
            boolean dhcp = Settings.System.getInt(mContext.getContentResolver(), ETHERNET_USB0_USE_STATIC_IP, 0) == 0;
            String ip = Settings.System.getString(mContext.getContentResolver(), ETHERNET_USB0_STATIC_IP);
            String netmask = Settings.System.getString(mContext.getContentResolver(), ETHERNET_USB0_STATIC_NETMASK);
            String gateway = Settings.System.getString(mContext.getContentResolver(), ETHERNET_USB0_STATIC_GATEWAY);
            String dns1 = Settings.System.getString(mContext.getContentResolver(), ETHERNET_USB0_STATIC_DNS1);
            String dns2 = Settings.System.getString(mContext.getContentResolver(), ETHERNET_USB0_STATIC_DNS2);
            EthernetUtil.setEthernetStaticIP(mContext, "usb0", dhcp, ip, netmask, gateway, dns1, dns2);
        }
        if ("eth0".equals(iface)) {
            boolean dhcp = Settings.System.getInt(mContext.getContentResolver(), ETHERNET_USE_STATIC_IP, 0) == 0;
            String ip = Settings.System.getString(mContext.getContentResolver(), ETHERNET_STATIC_IP);
            String netmask = Settings.System.getString(mContext.getContentResolver(), ETHERNET_STATIC_NETMASK);
            String gateway = Settings.System.getString(mContext.getContentResolver(), ETHERNET_STATIC_GATEWAY);
            String dns1 = Settings.System.getString(mContext.getContentResolver(), ETHERNET_STATIC_DNS1);
            String dns2 = Settings.System.getString(mContext.getContentResolver(), ETHERNET_STATIC_DNS2);
            EthernetUtil.setEthernetStaticIP(mContext, "eth0", dhcp, ip, netmask, gateway, dns1, dns2);
        }
    }
}
