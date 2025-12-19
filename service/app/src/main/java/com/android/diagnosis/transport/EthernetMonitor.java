package com.android.diagnosis.transport;

import android.content.Context;
import android.content.Intent;
import android.net.EthernetManager;
import android.net.wifi.WifiManager;
import android.util.Log;

import com.android.diagnosis.DiagService;
import com.android.diagnosis.utils.EthernetUtil;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;

public class EthernetMonitor {
    private final String TAG = "EthernetMonitor";
    private Context mContext;
    private EthernetManager ethernetManager;
    private int mEthernetState = -1;


    private static final String MCAST_ADDR = "ff02::1111";
    private static final int PORT = 12346;

    private WifiManager.MulticastLock multicastLock;

    public EthernetMonitor(Context context) {
        this.mContext = context;
        ethernetManager = (EthernetManager) this.mContext.getSystemService(Context.ETHERNET_SERVICE);
    }

    public void start() {
        ethernetManager.addInterfaceStateListener(mContext.getMainExecutor(), (iface, state, role, configuration) -> {
            if (mEthernetState != state) {
                Log.d(TAG, "onInterfaceStateChanged ,interface =" + iface + ",state=" + state);
                mEthernetState = state;
                if (state != EthernetManager.STATE_LINK_UP) {
                    return;
                }
                if (iface.equals("eth0")) {
                    allowMulticast();
                    startReceiving();
                }
            }
        });
    }

    private void allowMulticast() {
        WifiManager wifiManager = (WifiManager) mContext.getSystemService(Context.WIFI_SERVICE);
        multicastLock = wifiManager.createMulticastLock("multicast.test");
        multicastLock.acquire();
    }


    public void startReceiving() {
        new Thread(() -> {
            WifiManager.MulticastLock lock = null;
            MulticastSocket socket = null;

            try {
                NetworkInterface ni = null;
                Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
                while (interfaces.hasMoreElements()) {
                    NetworkInterface itf = interfaces.nextElement();
                    if (itf.isUp() && !itf.isLoopback() && itf.getName().contains("eth0")) {
                        ni = itf;
                        break;
                    }
                }

                if (ni == null) {
                    Log.e(TAG, "未找到可用的网络接口");
                    return;
                }

                // 3. 创建 MulticastSocket 并绑定到端口
                socket = new MulticastSocket(PORT);
                InetAddress group = Inet6Address.getByName(MCAST_ADDR);

                // 4. 加入组播组 (必须指定网络接口)
                socket.joinGroup(new InetSocketAddress(group, PORT), ni);
                Log.d(TAG, "已加入组播组: " + MCAST_ADDR + " 接口: " + ni.getName());
                socket.setSoTimeout(30 * 1000);
                byte[] buffer = new byte[1024];

                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                String message = new String(packet.getData(), 0, packet.getLength());


                Log.d(TAG, "收到消息来自 [" + packet.getAddress().getHostAddress() + "]: " + message);

                EthernetUtil.setEthernetStaticIP(mContext, "eth0", false, "169.254.100.1", "255.255.0.0");

                socket.close();

                if (multicastLock.isHeld()) {
                    multicastLock.release();
                }
                startFactoryService();

                Thread.sleep(100);
                sendUdpPackage("message from android", 8888);

            } catch (Exception e) {
                Log.e(TAG, "错误: " + e.getMessage());
            }
        }).start();
    }

    public void startFactoryService() {
        Intent intent = new Intent(mContext, DiagService.class);
        mContext.startService(intent);
    }

    public void sendUdpPackage(String message, int port) {

        try (DatagramSocket socket = new DatagramSocket(new InetSocketAddress("169.254.100.1", port))) {
            socket.setSoTimeout(300);

            byte[] sendData = message.getBytes(StandardCharsets.UTF_8);

            InetAddress broadcastAddress = InetAddress.getByName("255.255.255.255");
            DatagramPacket sendPacket = new DatagramPacket(sendData, sendData.length, broadcastAddress, port);

            socket.send(sendPacket);
            Log.d(TAG, "Send UDP package data=" + message);

        } catch (IOException e) {
            Log.d(TAG, "Send UDP package error :" + e);
        }
    }

    public void sendMulticastMessage(String message) {
        new Thread(() -> {
            MulticastSocket socket = null;

            try {
                NetworkInterface ni = null;
                Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
                while (interfaces.hasMoreElements()) {
                    NetworkInterface itf = interfaces.nextElement();
                    if (itf.isUp() && !itf.isLoopback() && itf.getName().contains("eth0")) {
                        ni = itf;
                        break;
                    }
                }

                if (ni == null) {
                    Log.e(TAG, "未找到可用的网络接口");
                    return;
                }

                // 3. 创建 MulticastSocket
                socket = new MulticastSocket();
                // 绑定到特定网口，这对于 Link-Local 组播至关重要
                socket.setNetworkInterface(ni);

                // 4. 构造 IPv6 地址（带 Scope ID/接口后缀）
                // 格式如: ff02::1234%wlan0
                InetAddress group = InetAddress.getByName(MCAST_ADDR + "%" + ni.getName());

                // 5. 准备数据报
                byte[] buffer = message.getBytes();
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length, group, PORT);

                // 6. 发送数据
                socket.send(packet);
                Log.d(TAG, "组播消息已发送到: " + MCAST_ADDR);

            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                // 7. 释放资源
                if (socket != null) socket.close();
            }
        }).start();
    }
}
