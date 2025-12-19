package com.android.diagnosis.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.EthernetManager;
import android.net.IpConfiguration;
import android.net.LinkAddress;
import android.net.NetworkInfo;
import android.net.StaticIpConfiguration;
import android.util.Log;

import java.lang.reflect.Method;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

public class EthernetUtil {

    private static final String TAG = "EthernetUtil";

    public static String getEthernetIpAddress() {
        try {
            List<NetworkInterface> networkInterfaces = Collections.list(NetworkInterface.getNetworkInterfaces());
            for (NetworkInterface networkInterface : networkInterfaces) {
                String name = networkInterface.getName();
                if (name.equals("eth0")) {
                    Enumeration<InetAddress> enInetAddress = networkInterface.getInetAddresses();
                    String ipv4 = null;
                    while (enInetAddress.hasMoreElements()) {
                        InetAddress inetAddress = enInetAddress.nextElement();
                        if (inetAddress instanceof Inet4Address && !inetAddress.isLinkLocalAddress()) {
                            ipv4 = inetAddress.getHostAddress();
                        }
                    }
                    return ipv4;
                }
            }
        } catch (SocketException e) {
            e.printStackTrace();
        }
        return null;
    }

    public static String getEthernetMacAddress() {
        String ethernetMac = null;
        try {
            NetworkInterface NIC = NetworkInterface.getByName("eth0");
            if (NIC != null) {
                byte[] buf = NIC.getHardwareAddress();
                ethernetMac = byteHexString(buf);
            } else {
                return "Unknown";
            }
        } catch (SocketException e) {
            e.printStackTrace();
        }
        return ethernetMac;
    }

    private static String byteHexString(byte[] array) {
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


    public static boolean isEthernetConnected(Context context) {
        ConnectivityManager connectivityManager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);

        NetworkInfo networkInfo = connectivityManager.getActiveNetworkInfo();
        if (networkInfo != null) {
            return networkInfo.getType() == ConnectivityManager.TYPE_ETHERNET;
        } else {
            return false;
        }
    }
    public static void setEthernetStaticIP(Context context, String iface, boolean dhcpEnabled, String ip, String netMask) {
        Log.d(TAG, "setEthernetStaticIP");

        IpConfiguration mIpConfiguration = new IpConfiguration();

        if (!dhcpEnabled) {
            StaticIpConfiguration.Builder staticIpConfiguration = new StaticIpConfiguration.Builder();
            try {
                staticIpConfiguration.setIpAddress(new LinkAddress(InetAddress.getByName(ip), getNetMaskInt(netMask)));

                staticIpConfiguration.setDomains(netMask);

            } catch (Exception e) {
                e.printStackTrace();
            }
            mIpConfiguration.setIpAssignment(IpConfiguration.IpAssignment.STATIC);

            mIpConfiguration.setStaticIpConfiguration(staticIpConfiguration.build());
        } else {
            mIpConfiguration.setIpAssignment(IpConfiguration.IpAssignment.DHCP);
        }
        EthernetManager ethernetManager = (EthernetManager) context.getSystemService(Context.ETHERNET_SERVICE);
        setConfiguration(ethernetManager, iface, mIpConfiguration);
        setEthernetEnabled(ethernetManager, true);
    }

    public static void setEthernetStaticIP(Context context, String iface, boolean dhcpEnabled, String ip, String netMask, String gateway, String dns1, String dns2) {
        Log.d(TAG, "setEthernetStaticIP");

        IpConfiguration mIpConfiguration = new IpConfiguration();

        if (!dhcpEnabled) {
            StaticIpConfiguration.Builder staticIpConfiguration = new StaticIpConfiguration.Builder();

            try {
                if (ip == null || ip.isEmpty()) {
                    ip = "192.168.137.2";
                }

                if (netMask == null || netMask.isEmpty()) {
                    netMask = "255.255.255.0";
                }

                staticIpConfiguration.setIpAddress(new LinkAddress(InetAddress.getByName(ip), getNetMaskInt(netMask)));

                staticIpConfiguration.setDomains(netMask);

                if (gateway != null && !gateway.isEmpty()) {
                    staticIpConfiguration.setGateway(InetAddress.getByName(gateway));
                }

                ArrayList<InetAddress> dnsAddresses = new ArrayList<>();
                if (dns1 != null && !dns1.isEmpty()) {
                    dnsAddresses.add((Inet4Address) InetAddress.getByName(dns1));
                } else {
                    dnsAddresses.add((Inet4Address) InetAddress.getByName("8.8.8.8"));
                }

                if (dns2 != null && !dns2.isEmpty()) {
                    dnsAddresses.add((Inet4Address) InetAddress.getByName(dns2));
                } else {
                    dnsAddresses.add((Inet4Address) InetAddress.getByName("8.8.4.4"));
                }

                staticIpConfiguration.setDnsServers(dnsAddresses);

            } catch (Exception e) {
                e.printStackTrace();
            }
            mIpConfiguration.setIpAssignment(IpConfiguration.IpAssignment.STATIC);

            mIpConfiguration.setStaticIpConfiguration(staticIpConfiguration.build());
        } else {
            mIpConfiguration.setIpAssignment(IpConfiguration.IpAssignment.DHCP);
        }
        EthernetManager ethernetManager = (EthernetManager) context.getSystemService(Context.ETHERNET_SERVICE);

        setConfiguration(ethernetManager, iface, mIpConfiguration);
        setEthernetEnabled(ethernetManager, true);
    }


    public static void setEthernetEnabled(EthernetManager ethernetManager, boolean enabled) {

        ethernetManager.setEthernetEnabled(enabled);
    }

    public static void setConfiguration(EthernetManager ethernetManager, String iface, IpConfiguration config) {
        try {
            Class<? extends EthernetManager> c = ethernetManager.getClass();
            Method method = c.getMethod("setConfiguration", String.class, IpConfiguration.class);
            method.setAccessible(true);
            method.invoke(ethernetManager, iface, config);

        } catch (Exception e) {
            Log.e(TAG, "setConfiguration: " + e.getMessage());
        }
    }


    static int getNetMaskInt(String netMask) {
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

    private static StringBuffer toBin(int x) {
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
