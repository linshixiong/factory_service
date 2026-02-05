package com.verifone.maintenance.rpc;

import static android.bluetooth.BluetoothDevice.ACTION_PAIRING_REQUEST;
import static android.content.Intent.FLAG_ACTIVITY_NEW_TASK;

import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.hardware.camera2.CameraManager;
import android.hardware.usb.UsbManager;
import android.net.ConnectivityManager;
import android.net.EthernetManager;
import android.net.TetheringManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.os.SystemClock;
import android.os.SystemProperties;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.googlecode.jsonrpc4j.JsonRpcParam;
import com.verifone.dmsagent.api.VfiDmsApi;
import com.verifone.keymannopoi.IInventoryService;
import com.verifone.maintenance.CameraTestActivity;
import com.verifone.maintenance.MaintenanceService;
import com.verifone.maintenance.NetLoaderApi;
import com.verifone.maintenance.model.GeneralResponse;
import com.verifone.maintenance.model.HwInfoResponse;
import com.verifone.maintenance.model.SwInfoResponse;
import com.verifone.maintenance.utils.BluetoothUtils;
import com.verifone.maintenance.utils.EthernetUtil;
import com.verifone.maintenance.utils.LedUtils;
import com.verifone.maintenance.utils.SysInfo;
import com.verifone.maintenance.utils.TwoTuple;
import com.verifone.maintenance.utils.UsbUtils;
import com.verifone.maintenance.utils.Utils;
import com.verifone.maintenance.utils.WifiUtils;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;

public class MaintenanceModeImpl
        implements IMaintenanceMode {
    private static final String TAG = "MaintenanceModeImpl";
    private final Context mContext;
    private List<Map<String, Object>> bluetoothDevices = new ArrayList<>();
    private List<ScanResult> wifiScanList;
    private Handler handler;
    private WifiManager wifiManager;
    private BluetoothAdapter bluetoothAdapter;
    private IntentFilter filter;
    private int rssi;
    private List<String> btAddressPairAllowList;
    private int btPairPIN;
    private int mKeyLoadingResultState = -1;
    private NetLoaderApi mNetLoaderApi;
    public static CountDownLatch countDownLatch;
    public static final String ACTION_CAMERA_TEST_COMPLETED = "ACTION_CAMERA_TEST_COMPLETED";
    public static final String ACTION_SSTSERVICE_ACTION_SUCCESS = "com.verifone.sstservice.action.SUCCESS";
    public static final String ACTION_SSTSERVICE_ACTION_FAILURE = "com.verifone.sstservice.action.FAILURE";
    private VfiDmsApi vfiDmsApi;

    @SuppressLint("MissingPermission")
    public MaintenanceModeImpl(Context context) {
        this.mContext = context;
        bluetoothDevices = new ArrayList<>();
        wifiScanList = new ArrayList<>();
        wifiManager = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        bluetoothAdapter.setDiscoverableTimeout(Duration.ofSeconds(600));
        bluetoothAdapter.setScanMode(BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE);
        bluetoothAdapter.startDiscovery();

        // Register Bluetooth broadcast receiver
        filter = new IntentFilter(BluetoothDevice.ACTION_FOUND);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        filter.addAction(ACTION_PAIRING_REQUEST);
        filter.addAction(ACTION_CAMERA_TEST_COMPLETED);
        filter.addAction(ACTION_SSTSERVICE_ACTION_SUCCESS);
        filter.addAction(ACTION_SSTSERVICE_ACTION_FAILURE);

        context.registerReceiver(receiver, filter);

        handler = new Handler(Looper.myLooper());
        handler.postDelayed(runnable, 0);

        btAddressPairAllowList = new ArrayList<>();

        vfiDmsApi = new VfiDmsApi(mContext);
    }

    private final Runnable runnable = new Runnable() {
        @SuppressLint("MissingPermission")
        @Override
        public void run() {
            wifiManager.startScan();
            wifiScanList = WifiUtils.filterScanResult(wifiManager.getScanResults());
            new Thread(new Runnable() {
                @Override
                public void run() {
                    HashMap<String, Object> data = new HashMap<>();
                    data.put("model", Build.MODEL);
                    data.put("sn", Build.getSerial());
                    data.put("port", MaintenanceService.RPC_SERVER_PORT);
                    try {
                        String json = new ObjectMapper().writeValueAsString(data);
                        // Utils.sendBroadCastToCenter("255.255.255.255", 5555, json);
                    } catch (JsonProcessingException e) {
                        throw new RuntimeException(e);
                    }
                }
            }).start();
            handler.postDelayed(runnable, 5000);
        }
    };


    public void destroy() {
        mContext.unregisterReceiver(receiver);
        handler.removeCallbacks(runnable);
    }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {

        @SuppressLint("MissingPermission")
        @Override
        public void onReceive(Context context, Intent intent) {
            //LogUtils.e(intent)
            if (null == intent) {
                return;
            }
            switch (intent.getAction()) {


                case BluetoothDevice.ACTION_FOUND: {
                    String name = intent.getStringExtra(BluetoothDevice.EXTRA_NAME);
                    if (null == name || "".equals(name)) {
                        return;
                    }
                    BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (device.getBondState() != BluetoothDevice.BOND_BONDED) {
                        rssi = intent.getExtras().getShort(
                                BluetoothDevice.EXTRA_RSSI);
                    }
                    HashMap<String, Object> map = new HashMap<>();
                    map.put("name", name);
                    map.put("mac", device.getAddress());
                    map.put("isConnected", device.isConnected());
                    map.put("isBonded", device.getBondState() == BluetoothDevice.BOND_BONDED);
                    map.put("batteryLevel", device.getBatteryLevel());
                    map.put("rssi", rssi);
                    bluetoothDevices.add(map);
                    break;
                }

                case ACTION_PAIRING_REQUEST:
                    BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    int pin = intent.getIntExtra(BluetoothDevice.EXTRA_PAIRING_KEY, -1);

                    if (pin == btPairPIN || btAddressPairAllowList.contains(device.getAddress())) {
                        device.setPairingConfirmation(true);
                        abortBroadcast();
                    }

                case BluetoothAdapter.ACTION_DISCOVERY_FINISHED: {  //搜索结束
                    bluetoothDevices.clear();
                    bluetoothAdapter.startDiscovery();
                    break;
                }

                case ACTION_CAMERA_TEST_COMPLETED:
                    if (countDownLatch != null) {
                        Toast.makeText(mContext, "ACTION_CAMERA_TEST_COMPLETED", Toast.LENGTH_SHORT).show();
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                countDownLatch.countDown();
                            }
                        }).start();
                    }
                    break;
                case ACTION_SSTSERVICE_ACTION_SUCCESS:
                    Log.d(TAG, "ACTION_SSTSERVICE_ACTION_SUCCESS");
                    mKeyLoadingResultState = 0;
                    break;
                case ACTION_SSTSERVICE_ACTION_FAILURE:
                    Log.d(TAG, "ACTION_SSTSERVICE_ACTION_FAILURE");
                    mKeyLoadingResultState = 1;
                    break;
            }
        }
    };

    @Override
    public GeneralResponse biom_SysReboot(int delay) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
                PowerManager powerManager = (PowerManager) mContext.getSystemService(Context.POWER_SERVICE);
                powerManager.reboot("");
            }
        }).start();

        return new GeneralResponse(true, "device reboot success");
    }

    @Override
    public GeneralResponse biom_SysFactoryReset(int delay) {
        try {
            Intent intent = new Intent(Intent.ACTION_FACTORY_RESET);
            intent.setPackage("android");
            intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            intent.putExtra(Intent.EXTRA_REASON, "MasterClearConfirm");
            intent.putExtra(Intent.EXTRA_WIPE_EXTERNAL_STORAGE, false);
            intent.putExtra(Intent.EXTRA_WIPE_ESIMS, false);
            mContext.sendBroadcast(intent);
            return new GeneralResponse(true, "device will reset to factory");
        } catch (Exception e) {
            Log.e(TAG, "Failed to reset device", e);
            return new GeneralResponse(true, "Failed to reset device:" + e.getMessage());
        }
    }

    @Override
    public HwInfoResponse biom_SysGetInfoHW() {
        String wifimacaddr = WifiUtils.readWifiAddress(mContext);
        String[] ipAddress = Utils.getCurrentNetworkAddress(mContext);
        String ipAddressV4 = ipAddress[0];
        String ipAddressV6 = ipAddress[1];
        return new HwInfoResponse(wifimacaddr, ipAddressV4, ipAddressV6);
    }


    @Override
    public SwInfoResponse biom_SysGetInfoSW() {
        SwInfoResponse response = new SwInfoResponse();
        Map<String, PackageInfo> list = SysInfo.getAppList(mContext);
        for (String name : list.keySet()) {
            PackageInfo packageInfo = list.get(name);
            if (packageInfo != null) {
                String appName = packageInfo.applicationInfo.loadLabel(mContext.getPackageManager()).toString();
                response.addAppList(appName, packageInfo.versionName, packageInfo.packageName);
            }
        }
        return response;
    }


    @Override
    public String biom_USBGetRole() {
        try {
            return UsbUtils.getUSBRole();
        } catch (Exception ex) {
            return "";
        }
    }

    @Override
    public String biom_USBGetFunction() {
        UsbManager usbManager = (UsbManager) mContext.getSystemService(Context.USB_SERVICE);
        if (usbManager.getCurrentFunctions() == UsbManager.FUNCTION_NONE) {
            return "none";
        }
        return UsbManager.usbFunctionsToString(usbManager.getCurrentFunctions());
    }

    @Override
    public GeneralResponse biom_USBSetRole(String role) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
                UsbUtils.setUSBRole(role);
            }
        }).start();

        return new GeneralResponse(true);
    }

    @Override
    public GeneralResponse biom_USBSetFunction(String functionName, @JsonRpcParam("dhcp") String dhcp, String ip, String netmask, String gateway, String dns1, String dns2) {
        UsbManager usbManager = (UsbManager) mContext.getSystemService(Context.USB_SERVICE);

        if ("rndis".equals(functionName)) {

            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Thread.sleep(100);
                    } catch (InterruptedException e) {
                        throw new RuntimeException(e);
                    }
                    usbManager.setScreenUnlockedFunctions(UsbManager.FUNCTION_RNDIS);
                    usbManager.setCurrentFunctions(UsbManager.FUNCTION_RNDIS);
                    UsbUtils.setUSBRole("device");
                    if ("yes".equals(dhcp)) {
                        Settings.System.putInt(mContext.getContentResolver(), "ETHERNET_USB0_USE_STATIC_IP", 0);
                    } else {
                        Settings.System.putInt(mContext.getContentResolver(), "ETHERNET_USB0_USE_STATIC_IP", 1);
                        Settings.System.putString(mContext.getContentResolver(), "ETHERNET_USB0_STATIC_IP", ip);
                        Settings.System.putString(mContext.getContentResolver(), "ETHERNET_USB0_STATIC_NETMASK", netmask);
                        Settings.System.putString(mContext.getContentResolver(), "ETHERNET_USB0_STATIC_GATEWAY", gateway);
                        Settings.System.putString(mContext.getContentResolver(), "ETHERNET_USB0_STATIC_DNS1", dns1);
                        Settings.System.putString(mContext.getContentResolver(), "ETHERNET_USB0_STATIC_DNS2", dns2);
                    }
                    EthernetManager ethernetManager = (EthernetManager) mContext.getSystemService(Context.ETHERNET_SERVICE);
                    EthernetUtil.setEthernetEnabled(ethernetManager, true);
                }
            }).start();
            return new GeneralResponse(true);
        } else if ("ncm".equals(functionName)) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Thread.sleep(100);
                    } catch (InterruptedException e) {
                        throw new RuntimeException(e);
                    }
                    usbManager.setScreenUnlockedFunctions(UsbManager.FUNCTION_NONE);
                    usbManager.setCurrentFunctions(UsbManager.FUNCTION_NONE);
                    SystemProperties.set("persist.sys.usb.config.extra", "ncm");
                    UsbUtils.setUSBRole("device");
                    if ("yes".equals(dhcp)) {
                        Settings.System.putInt(mContext.getContentResolver(), "ETHERNET_USB0_USE_STATIC_IP", 0);
                    } else {
                        Settings.System.putInt(mContext.getContentResolver(), "ETHERNET_USB0_USE_STATIC_IP", 1);
                        Settings.System.putString(mContext.getContentResolver(), "ETHERNET_USB0_STATIC_IP", ip);
                        Settings.System.putString(mContext.getContentResolver(), "ETHERNET_USB0_STATIC_NETMASK", netmask);
                        Settings.System.putString(mContext.getContentResolver(), "ETHERNET_USB0_STATIC_GATEWAY", gateway);
                        Settings.System.putString(mContext.getContentResolver(), "ETHERNET_USB0_STATIC_DNS1", dns1);
                        Settings.System.putString(mContext.getContentResolver(), "ETHERNET_USB0_STATIC_DNS2", dns2);
                    }

                    EthernetManager ethernetManager = (EthernetManager) mContext.getSystemService(Context.ETHERNET_SERVICE);
                    EthernetUtil.setEthernetEnabled(ethernetManager, true);
                }
            }).start();

            return new GeneralResponse(true);
        } else if ("none".equals(functionName)) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Thread.sleep(100);
                    } catch (InterruptedException e) {
                        throw new RuntimeException(e);
                    }
                    usbManager.setScreenUnlockedFunctions(UsbManager.FUNCTION_NONE);
                    usbManager.setCurrentFunctions(UsbManager.FUNCTION_NONE);
                }
            }).start();

            return new GeneralResponse(true);
        } else {
            return new GeneralResponse(false, "unsupported function name");
        }
    }

    @Override
    public String BiomUSBGetGadgetMode() {
        return "";
    }

    @Override
    public List<Map<String, Object>> biom_NetGetInterfaceDetails(String interfaceName) {

        List<Map<String, Object>> list = new ArrayList<>();
        try {
            List<NetworkInterface> networkInterfaces = Collections.list(NetworkInterface.getNetworkInterfaces());
            for (NetworkInterface networkInterface : networkInterfaces) {
                String name = networkInterface.getName();
                if (name.equals("eth0") || name.equals("wlan0") || name.equals("usb0")) {
                    byte[] macBytes = networkInterface.getHardwareAddress();
                    HashMap<String, Object> map = new HashMap<>();
                    if (macBytes != null) {
                        StringBuilder macString = new StringBuilder();
                        for (byte b : macBytes) {
                            macString.append(String.format("%02x:", b));
                        }
                        map.put("addr", macString.substring(0, macString.length() - 1));
                    }
                    map.put("name", networkInterface.getName());
                    map.put("linkUp", networkInterface.isUp());

                    if (name.equals("eth0") || name.equals("usb0")) {
                        map.put("type", "eth");
                        map.put("connected", EthernetUtil.isEthernetConnected(mContext));
                    } else {
                        map.put("type", "wifi");
                        map.put("ssid", WifiUtils.getCurrentSsid(mContext));
                        map.put("connected", WifiUtils.isWifiConnected(mContext));
                    }
                    Enumeration<InetAddress> enInetAddress = networkInterface.getInetAddresses();
                    String ipv4 = "";
                    String ipv6 = "";
                    while (enInetAddress.hasMoreElements()) {
                        InetAddress inetAddress = enInetAddress.nextElement();
                        if (inetAddress instanceof Inet4Address) {
                            ipv4 = inetAddress.getHostAddress();
                        }
                        if (inetAddress instanceof Inet6Address) {
                            if (inetAddress.getAddress().length == 16) {
                                ipv6 = inetAddress.getHostAddress();
                            }
                        }
                    }
                    map.put("ipv4", ipv4);
                    map.put("ipv6", ipv6);

                    list.add(map);
                }
            }
        } catch (SocketException e) {
            e.printStackTrace();
        }

        return list;
    }

    @Override
    public GeneralResponse biom_NetSetEthernetTethering(boolean enabled) {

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
        return new GeneralResponse(true);
    }

    @Override
    public GeneralResponse biom_NetSetInterfaceDetails(String interfaceName, String dhcp) {
        Log.d(TAG, "biom_NetSetInterfaceDetails interface=" + interfaceName + ",dhcp=" + dhcp);
        if ("eth0".equals(interfaceName)) {
            //biom_setEthernetIpConfig("no", ip, netmask, gateway, dns1, dns2);
            return new GeneralResponse(true);
        } else if ("wlan0".equals(interfaceName)) {

            WifiUtils.enableDHCP(mContext);
            return new GeneralResponse(true);
        } else {
            return new GeneralResponse(false, "Unavailable network interface name");
        }
    }


    @Override
    public GeneralResponse biom_NetSetInterfaceDetails(String interfaceName, String ip, String
            netmask, String gateway, String dns1, String dns2) {
        if ("eth0".equals(interfaceName)) {
            biom_setEthernetIpConfig("no", ip, netmask, gateway, dns1, dns2);
            return new GeneralResponse(true);
        }
        if ("usb0".equals(interfaceName)) {
            EthernetUtil.setEthernetStaticIP(mContext, "usb0", false, ip, netmask, gateway, dns1, dns2);

            return new GeneralResponse(true);
        } else if ("wlan0".equals(interfaceName)) {
            WifiUtils.setWifiStaticIP(mContext, false, ip, netmask, gateway, dns1, dns2);
            return new GeneralResponse(true);
        } else {
            return new GeneralResponse(false, "Unavailable network interface name");
        }
    }

    @Override
    public GeneralResponse biom_AddWifiConfig(String ssid, String psk) {
        boolean result = WifiUtils.addWifiConfig(mContext, ssid, psk);
        return new GeneralResponse(result);
    }

    @Override
    public GeneralResponse biom_ForgetWifiConfig(String ssid) {
        TwoTuple<Boolean, String> result = WifiUtils.forgetWifiConfig(mContext, ssid);
        return new GeneralResponse(result);
    }


    @Override
    public List<Map<String, Object>> biom_WifiScan() {
        List<ScanResult> list = WifiUtils.getWifiScanList(mContext);
        List<Map<String, Object>> resultList = new ArrayList<>();
        for (ScanResult scanResult : list) {
            HashMap<String, Object> map = new HashMap<>();
            map.put("bssid", scanResult.BSSID);
            map.put("ssid", scanResult.SSID);
            map.put("channelWidth", scanResult.channelWidth);
            map.put("freq", scanResult.frequency);
            map.put("channel", WifiUtils.getChannelByFrequency(scanResult.frequency));
            map.put("rssi", scanResult.level);
            resultList.add(map);
        }
        return resultList;//nativeFunctions.getWifiScanResult();
    }

    @SuppressLint("MissingPermission")
    @Override
    public List<Map<String, Object>> biom_BTScan() {
        return bluetoothDevices;
    }

    @SuppressLint("MissingPermission")
    @Override
    public List<Map<String, Object>> biom_BTListPaired() {
        Set<BluetoothDevice> list = BluetoothUtils.getBluetoothPairedResult();
        List<Map<String, Object>> resultList = new ArrayList<>();
        for (BluetoothDevice device : list) {
            HashMap<String, Object> map = new HashMap<>();
            map.put("name", device.getName());
            map.put("mac", device.getAddress());
            map.put("isConnected", device.isConnected());
            resultList.add(map);
        }

        return resultList;
    }

    @SuppressLint("MissingPermission")
    @Override
    public GeneralResponse biom_BTUnpair(String btaddr) {
        Set<BluetoothDevice> list = BluetoothUtils.getBluetoothPairedResult();
        boolean unpairAll = btaddr == null || btaddr.isEmpty();
        boolean success = true;
        for (BluetoothDevice device : list) {
            if (unpairAll) {
                success = device.removeBond();
                if (!success) {
                    return new GeneralResponse(false);
                }
            } else if (device.getAddress().equals(btaddr)) {
                boolean result = device.removeBond();
                return new GeneralResponse(result);
            }
        }
        if (!unpairAll) {
            return new GeneralResponse(false, "bluetooth device " + btaddr + " not found in paired list");
        } else {
            return new GeneralResponse(success);
        }
    }

    @SuppressLint("MissingPermission")
    @Override
    public GeneralResponse biom_BTPair(String btaddr) {

        for (Map<String, Object> map : bluetoothDevices) {
            if (map.get("mac").toString().equals(btaddr)) {
                BluetoothDevice bluetoothDevice = BluetoothAdapter.getDefaultAdapter().getRemoteDevice(btaddr);
                if (bluetoothDevice != null) {
                    try {
                        // BluetoothUtils.setPairingConfirmation(bluetoothDevice.getClass(), bluetoothDevice, true);
                        // bluetoothDevice.setPairingConfirmation(true);
                        // abortBroadcast(); // Without aborting broadcast, a pairing dialog will flash
                        boolean success = bluetoothDevice.setPin("5678".getBytes());
                        if (success) {
                            success = bluetoothDevice.createBond();
                            return new GeneralResponse(success);
                        } else {
                            return new GeneralResponse(success, "setPin fail");
                        }
                    } catch (Exception e) {
                        return new GeneralResponse(false, e.getMessage());
                    }
                }
            }
        }
        return new GeneralResponse(false, "bluetooth device " + btaddr + " not found");
    }

    @Override
    public GeneralResponse biom_SetBTDeviceAllowToPair(String btaddr) {
        if (!btAddressPairAllowList.contains(btaddr)) {
            this.btAddressPairAllowList.add(btaddr);
        }
        return new GeneralResponse(true);
    }

    @Override
    public GeneralResponse biom_WifiConnect(String ssid) {
        Log.d(TAG, "biom_WifiConnect,ssid=" + ssid);
        TwoTuple<Boolean, String> result = WifiUtils.connectToWifi(mContext, ssid);
        return new GeneralResponse(result);
    }

    @Override
    public GeneralResponse biom_setEthernetDhcp(String dhcp) {
        Log.d(TAG, "biom_setEthernetDhcp,dhcp=" + dhcp);
        Settings.System.putInt(mContext.getContentResolver(), "ETHERNET_USE_STATIC_IP", "yes".equals(dhcp) ? 0 : 1);
        return new GeneralResponse(true);
    }

    @Override
    public GeneralResponse biom_setEthernetIpConfig(String dhcp, String ipaddr, String
            netmask, String gwaddr, String dns1, String dns2) {
        Log.d(TAG, "biom_setEthernetStaticIp,ip=" + ipaddr);
        if ("yes".equals(dhcp)) {
            Settings.System.putInt(mContext.getContentResolver(), "ETHERNET_USE_STATIC_IP", 0);
        } else {
            Settings.System.putInt(mContext.getContentResolver(), "ETHERNET_USE_STATIC_IP", 1);
            Settings.System.putString(mContext.getContentResolver(), "ETHERNET_STATIC_IP", ipaddr);
            Settings.System.putString(mContext.getContentResolver(), "ETHERNET_STATIC_NETMASK", netmask);
            Settings.System.putString(mContext.getContentResolver(), "ETHERNET_STATIC_GATEWAY", gwaddr);
            Settings.System.putString(mContext.getContentResolver(), "ETHERNET_STATIC_DNS1", dns1);
            Settings.System.putString(mContext.getContentResolver(), "ETHERNET_STATIC_DNS2", dns2);
        }
        EthernetManager ethernetManager = (EthernetManager) mContext.getSystemService(Context.ETHERNET_SERVICE);
        EthernetUtil.setEthernetEnabled(ethernetManager, true);
        return new GeneralResponse(true);
    }

    @Override
    public GeneralResponse biom_SetLed(int index, boolean enable, int color) {
        Log.d(TAG, "biom_SetLed, index=" + index + ",enable=" + enable + ",color=" + color);
        try {
            LedUtils.setLedOnOff(index, enable, color);
            return new GeneralResponse(true);
        } catch (Exception e) {
            return new GeneralResponse(false, e.getMessage());
        }
    }

    @Override
    public GeneralResponse biom_SetLedMask(int mask) {
        byte[] bytes = Utils.intToByte4(mask);


        int bit_01 = Utils.getRightNum(bytes[0], 1);
        int bit_02 = Utils.getRightNum(bytes[1], 1);
        int bit_03 = Utils.getRightNum(bytes[2], 1);
        int bit_04 = Utils.getRightNum(bytes[3], 1);
        String binary = String.format("%d%d%d%d", bit_04, bit_03, bit_02, bit_01);
        int index = Integer.parseUnsignedInt(binary, 2);


        int enable = Integer.highestOneBit(mask);
        Log.d(TAG, "biom_SetLedMask, index=" + index + ",enable=" + enable);
        try {
            LedUtils.setLedOnOff(index, enable == 1);
            return new GeneralResponse(true);
        } catch (Exception e) {
            return new GeneralResponse(false, e.getMessage());
        }
    }

    @Override
    public GeneralResponse biom_SetIllumination(int index, boolean enable) {
        if (index == 0) {
            CameraManager manager = (CameraManager) mContext.getSystemService(Context.CAMERA_SERVICE);
            try {
                manager.setTorchMode("0", enable);
            } catch (Exception e) {
                e.printStackTrace();
            }
            return new GeneralResponse(true);
        } else if (index == 1) {
            try {
                LedUtils.setIrLedOn(enable);
                return new GeneralResponse(true);
            } catch (IOException e) {
                return new GeneralResponse(false, e.getMessage());
            }
        } else {
            return new GeneralResponse(false, "unknow illumination index");
        }
    }


    @Override
    public GeneralResponse biom_SetIlluminationMask(int mask) {

        CameraManager manager = (CameraManager) mContext.getSystemService(Context.CAMERA_SERVICE);
        try {
            manager.setTorchMode("0", mask == 1);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return new GeneralResponse(true);
    }


    @Override
    public GeneralResponse biom_TestCamera(int index) {
        Intent intent = new Intent();
        intent.putExtra("camera_id", String.valueOf(index));
        intent.setFlags(FLAG_ACTIVITY_NEW_TASK);
        intent.setClass(mContext, CameraTestActivity.class);
        countDownLatch = new CountDownLatch(1);
        mContext.startActivity(intent);
        return new GeneralResponse(true);
    }

    @Override
    public GeneralResponse biom_TestCameraMask(int mask) {
        return new GeneralResponse(false);
    }

    @Override
    public GeneralResponse biom_StartNFCTest() {
        return null;
    }

    @Override
    public GeneralResponse biom_ReadNFCTestResult() {
        return null;
    }

    @Override
    public GeneralResponse biom_SetUsbDebuggingEnabled(boolean enabled) {
        Settings.Global.putInt(mContext.getContentResolver(),
                Settings.Global.ADB_ENABLED, enabled ? 1 : 0);

        return new GeneralResponse(true);
    }

    @Override
    public boolean biom_IsUsbDebuggingEnabled() {
        try {
            return Settings.Global.getInt(mContext.getContentResolver(),
                    Settings.Global.ADB_ENABLED) == 1;
        } catch (Settings.SettingNotFoundException e) {
            return false;
        }
    }

    @Override
    public GeneralResponse biom_StartNetLoaderServer() {
        int result = NetLoaderApi.startNetloaderServer();
        return new GeneralResponse(result == 0, "result code is " + result);
    }

    @Override
    public GeneralResponse biom_StopNetLoaderServer() {
        int result = NetLoaderApi.stopNetloaderServer();
        return new GeneralResponse(result == 0);
    }

    @Override
    public GeneralResponse biom_StartSSTService(String port) {
        mKeyLoadingResultState = -1;
        try {
            Intent intent = new Intent();
            intent.setPackage("com.verifone.sstservice");
            intent.setComponent(ComponentName.unflattenFromString("com.verifone.sstservice/.keymannopoi.LoadWK"));
            intent.putExtra("port", port);
            mContext.startService(intent);
            for (int i = 0; i < 60; i++) {
                Thread.sleep(500);
                if (mKeyLoadingResultState != -1) {
                    break;
                }
            }
            if (mKeyLoadingResultState == -1) {
                return new GeneralResponse(false, "time out");
            } else {
                return new GeneralResponse(mKeyLoadingResultState == 0);
            }
        } catch (Exception ex) {
            return new GeneralResponse(false, ex.getMessage());
        }
    }

    @Override
    public String biom_ListWarrantiedKeys() {
        IBinder binder = ServiceManager.getService("com.verifone.keymannopoi.inventory");
        if (binder == null) {
            return "";
        }
        IInventoryService inventoryService = IInventoryService.Stub.asInterface(binder);

        try {
            return inventoryService.getKeyInfo();
        } catch (RemoteException e) {
            Log.e(TAG, "Error call getKeyInfo:", e);
        }
        return "";
    }

    @Override
    public GeneralResponse biom_SetTimeZone(String timezone) {
        try {
            AlarmManager alarmManager = (AlarmManager) mContext.getSystemService(Context.ALARM_SERVICE);
            alarmManager.setTimeZone(timezone);
            return new GeneralResponse(true);
        } catch (Exception ex) {
            return new GeneralResponse(false, ex.getMessage());
        }
    }

    @Override
    public GeneralResponse biom_SetDateTime(long time) {
        return new GeneralResponse(SystemClock.setCurrentTimeMillis(time));
    }

    @Override
    public String biom_GetCurrentTimeZone() {
        TimeZone timeZone = TimeZone.getDefault();
        return timeZone.getID();
    }

    @Override
    public String biom_GetDateTime() {
        Date date = new Date(System.currentTimeMillis());
        return date.toLocaleString();
    }
}

