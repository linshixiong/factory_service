package com.verifone.maintenance.utils;

import static android.content.Context.WIFI_SERVICE;
import static com.verifone.maintenance.utils.EthernetUtil.getNetMaskInt;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.InetAddresses;
import android.net.IpConfiguration;
import android.net.LinkAddress;
import android.net.NetworkInfo;
import android.net.StaticIpConfiguration;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.text.TextUtils;
import android.util.Log;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public class WifiUtils {

    private static final String TAG = "WifiUtils";

    public static final HashMap<Integer, Integer> WIFI_CHANNEL_FREQ_MAP = new HashMap<Integer, Integer>();

    static {
        WIFI_CHANNEL_FREQ_MAP.put(5180, 36);
        WIFI_CHANNEL_FREQ_MAP.put(5200, 40);
        WIFI_CHANNEL_FREQ_MAP.put(5220, 44);
        WIFI_CHANNEL_FREQ_MAP.put(5240, 48);
        WIFI_CHANNEL_FREQ_MAP.put(5260, 52);
        WIFI_CHANNEL_FREQ_MAP.put(5280, 56);
        WIFI_CHANNEL_FREQ_MAP.put(5300, 60);
        WIFI_CHANNEL_FREQ_MAP.put(5320, 64);
        WIFI_CHANNEL_FREQ_MAP.put(5500, 100);
        WIFI_CHANNEL_FREQ_MAP.put(5520, 104);
        WIFI_CHANNEL_FREQ_MAP.put(5540, 108);
        WIFI_CHANNEL_FREQ_MAP.put(5560, 112);
        WIFI_CHANNEL_FREQ_MAP.put(5580, 116);
        WIFI_CHANNEL_FREQ_MAP.put(5600, 120);
        WIFI_CHANNEL_FREQ_MAP.put(5620, 124);
        WIFI_CHANNEL_FREQ_MAP.put(5640, 128);
        WIFI_CHANNEL_FREQ_MAP.put(5660, 132);
        WIFI_CHANNEL_FREQ_MAP.put(5680, 136);
        WIFI_CHANNEL_FREQ_MAP.put(5700, 140);
        WIFI_CHANNEL_FREQ_MAP.put(5720, 144);
        WIFI_CHANNEL_FREQ_MAP.put(5745, 149);
        WIFI_CHANNEL_FREQ_MAP.put(5765, 153);
        WIFI_CHANNEL_FREQ_MAP.put(5785, 157);
        WIFI_CHANNEL_FREQ_MAP.put(5805, 161);
        WIFI_CHANNEL_FREQ_MAP.put(5825, 165);
    }

    public static String readWifiAddress(Context context) {
        WifiManager manager = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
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


    public static List<ScanResult> getWifiScanList(Context context) {
        WifiManager wifiManager = (WifiManager) context.getSystemService(WIFI_SERVICE);
        @SuppressLint("MissingPermission") List<ScanResult> list = wifiManager.getScanResults();
        return filterScanResult(list);
    }

    public static boolean isWifiConnected(Context context) {
        ConnectivityManager connectivityManager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);

        NetworkInfo networkInfo = connectivityManager.getActiveNetworkInfo();
        if (networkInfo != null) {
            return networkInfo.getType() == ConnectivityManager.TYPE_WIFI;
        } else {
            return false;
        }
    }

    public static void enableDHCP(Context context) {
        setWifiStaticIP(context, true, null, null, null, null, null);
    }

    @SuppressLint("MissingPermission")
    public static boolean setWifiStaticIP(Context context, boolean dhcpEnabled, String ip, String netmask, String gateway, String dns1, String dns2) {
        WifiManager wifiManager = (WifiManager) context.getSystemService(WIFI_SERVICE);
        int networkId = wifiManager.getConnectionInfo().getNetworkId();
        List<WifiConfiguration> wifiConfigurationList = wifiManager.getConfiguredNetworks();
        for (WifiConfiguration configuration : wifiConfigurationList) {

            Log.d(TAG, "WifiConfiguration list  " + configuration.SSID);

            if (networkId == configuration.networkId) {
                Log.d(TAG, "WifiConfiguration found " + configuration.SSID);
                IpConfiguration ipConfiguration = new IpConfiguration();
                if (dhcpEnabled) {
                    ipConfiguration.setIpAssignment(IpConfiguration.IpAssignment.DHCP);
                } else {
                    StaticIpConfiguration.Builder staticIpConfiguration = new StaticIpConfiguration.Builder();
                    try {
                        staticIpConfiguration.setIpAddress(new LinkAddress(InetAddress.getByName(ip),
                                getNetMaskInt(netmask)));
                        staticIpConfiguration.setDomains(netmask);
                        staticIpConfiguration.setGateway(InetAddress.getByName(gateway));
                        ArrayList<InetAddress> dnsAddresses = new ArrayList<>();
                        dnsAddresses.add((Inet4Address) InetAddress.getByName(TextUtils.isEmpty(dns1) ? "8.8.8.8" : dns1));
                        dnsAddresses.add((Inet4Address) InetAddress.getByName(TextUtils.isEmpty(dns2) ? "8.8.4.4" : dns2));
                        staticIpConfiguration.setDnsServers(dnsAddresses);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                    ipConfiguration.setIpAssignment(IpConfiguration.IpAssignment.STATIC);
                    ipConfiguration.setProxySettings(IpConfiguration.ProxySettings.NONE);
                    ipConfiguration.setStaticIpConfiguration(staticIpConfiguration.build());
                }

                configuration.setIpConfiguration(ipConfiguration);
                wifiManager.updateNetwork(configuration);
                boolean success = wifiManager.saveConfiguration();
                wifiManager.disconnect();
                wifiManager.enableNetwork(networkId, true);
                return success;
            }
        }
        return false;
    }

    private static Inet4Address getIPv4Address(String text) {
        try {
            return (Inet4Address) InetAddresses.parseNumericAddress(text);
        } catch (IllegalArgumentException | ClassCastException e) {
            return null;
        }
    }

    private static int maskStr2InetMask(String maskStr) {
        StringBuffer sb;
        String str;
        int inetmask = 0;
        int count = 0;
        /*
         * check the subMask format
         */
        Pattern pattern = Pattern.compile("(^((\\d|[01]?\\d\\d|2[0-4]\\d|25[0-5])\\.){3}(\\d|[01]?\\d\\d|2[0-4]\\d|25[0-5])$)|^(\\d|[1-2]\\d|3[0-2])$");
        if (pattern.matcher(maskStr).matches() == false) {
            return 0;
        }

        String[] ipSegment = maskStr.split("\\.");
        for (int n = 0; n < ipSegment.length; n++) {
            sb = new StringBuffer(Integer.toBinaryString(Integer.parseInt(ipSegment[n])));
            str = sb.reverse().toString();
            count = 0;
            for (int i = 0; i < str.length(); i++) {
                i = str.indexOf("1", i);
                if (i == -1)
                    break;
                count++;
            }
            inetmask += count;
        }
        return inetmask;
    }


    public static String getCurrentSsid(Context context) {
        if (!isWifiConnected(context)) {
            return "";
        }
        WifiManager wifiManager = (WifiManager) context.getSystemService(WIFI_SERVICE);
        WifiInfo wifiInfo = wifiManager.getConnectionInfo();
        if (wifiInfo != null) {
            String ssid = wifiInfo.getSSID();
            if (ssid.startsWith("\"") && ssid.endsWith("\"")) {
                ssid = ssid.substring(1, ssid.length() - 1);
            }
            return ssid;
        } else {
            return null;
        }
    }

    @SuppressLint("MissingPermission")
    public static TwoTuple<Boolean, String> forgetWifiConfig(Context context, String ssid) {
        WifiManager wifiManager = (WifiManager) context.getSystemService(WIFI_SERVICE);

        List<WifiConfiguration> wifiConfigurationList = wifiManager.getConfiguredNetworks();
        for (WifiConfiguration configuration : wifiConfigurationList) {
            Log.d(TAG, "WifiConfiguration list  " + configuration.SSID);
            if (configuration.SSID.equals("\"" + ssid + "\"")) {
                Log.d(TAG, "WifiConfiguration found " + configuration.SSID);
                wifiManager.disconnect();
                wifiManager.forget(configuration.networkId, null);
                return new TwoTuple<>(true, null);
            }
        }
        return new TwoTuple<>(false, "configuration for ssid " + ssid + " not found");
    }


    public static boolean addWifiConfig(Context context, String ssid, String preSharedKey) {
        WifiConfiguration wifiConfiguration = new WifiConfiguration();
        wifiConfiguration.SSID = String.format("\"%s\"", ssid);
        if (preSharedKey != null && !preSharedKey.isEmpty()) {
            wifiConfiguration.preSharedKey = String.format("\"%s\"", preSharedKey);
        }
        WifiManager wifiManager = (WifiManager) context.getSystemService(WIFI_SERVICE);
        int networkId = wifiManager.addNetwork(wifiConfiguration);
        return true;
    }

    @SuppressLint("MissingPermission")
    public static TwoTuple<Boolean, String> connectToWifi(Context context, String ssid) {
        WifiManager wifiManager = (WifiManager) context.getSystemService(WIFI_SERVICE);

        List<WifiConfiguration> wifiConfigurationList = wifiManager.getConfiguredNetworks();
        for (WifiConfiguration configuration : wifiConfigurationList) {
            Log.d(TAG, "WifiConfiguration list  " + configuration.SSID);
            if (configuration.SSID.equals("\"" + ssid + "\"")) {
                Log.d(TAG, "WifiConfiguration found " + configuration.SSID);
                wifiManager.disconnect();
                wifiManager.enableNetwork(configuration.networkId, true);
                wifiManager.reconnect();
                return new TwoTuple<>(true, null);
            }
        }
        return new TwoTuple<>(false, "configuration for ssid " + ssid + " not found");
    }


    public static List<ScanResult> filterScanResult(final List<ScanResult> list) {
        final Map<String, ScanResult> map = new LinkedHashMap<>(list.size());
        for (ScanResult result : list) {
            if (result.getWifiSsid() == null || result.getWifiSsid().toString().isEmpty()) {
                continue;
            }

            if (map.containsKey(result.SSID)) {
                final ScanResult temp = map.get(result.SSID);
                if (result.level > temp.level) {
                    map.put(result.SSID, result);
                }
            } else {
                map.put(result.SSID, result);
            }
        }
        list.clear();
        list.addAll(map.values());
        return list;
    }


    /**
     * Get channel by frequency
     *
     * @param frequency WiFi frequency in MHz
     * @return WiFi channel number
     */
    public static int getChannelByFrequency(int frequency) {
        int channel = -1;
        switch (frequency) {
            case 2412:
                channel = 1;
                break;
            case 2417:
                channel = 2;
                break;
            case 2422:
                channel = 3;
                break;
            case 2427:
                channel = 4;
                break;
            case 2432:
                channel = 5;
                break;
            case 2437:
                channel = 6;
                break;
            case 2442:
                channel = 7;
                break;
            case 2447:
                channel = 8;
                break;
            case 2452:
                channel = 9;
                break;
            case 2457:
                channel = 10;
                break;
            case 2462:
                channel = 11;
                break;
            case 2467:
                channel = 12;
                break;
            case 2472:
                channel = 13;
                break;
            case 2484:
                channel = 14;
                break;
            case 5745:
                channel = 149;
                break;
            case 5765:
                channel = 153;
                break;
            case 5785:
                channel = 157;
                break;
            case 5805:
                channel = 161;
                break;
            case 5825:
                channel = 165;
                break;
        }
        if (channel == -1 && WIFI_CHANNEL_FREQ_MAP.containsKey(frequency)) {
            channel = WIFI_CHANNEL_FREQ_MAP.get(frequency);
        }
        return channel;
    }

}
