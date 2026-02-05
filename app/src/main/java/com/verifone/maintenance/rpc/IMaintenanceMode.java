package com.verifone.maintenance.rpc;

import com.googlecode.jsonrpc4j.JsonRpcParam;

import com.verifone.maintenance.model.GeneralResponse;
import com.verifone.maintenance.model.HwInfoResponse;
import com.verifone.maintenance.model.SwInfoResponse;

import java.util.List;
import java.util.Map;

public interface IMaintenanceMode {
    GeneralResponse biom_SysReboot(@JsonRpcParam("delay") int delay);

    GeneralResponse biom_SysFactoryReset(@JsonRpcParam("delay") int delay);


    HwInfoResponse biom_SysGetInfoHW();

    SwInfoResponse biom_SysGetInfoSW();


    String biom_USBGetRole();

    String biom_USBGetFunction();


    GeneralResponse biom_USBSetRole(@JsonRpcParam("role") String role);

    GeneralResponse biom_USBSetFunction(@JsonRpcParam("function") String function, @JsonRpcParam("dhcp") String dhcp, @JsonRpcParam("ipaddr") String ip, @JsonRpcParam("netmask") String netmask, @JsonRpcParam("gwaddr") String gateway, @JsonRpcParam("dns1") String dns1, @JsonRpcParam("dns2") String dns2);


    String BiomUSBGetGadgetMode();


    List<Map<String, Object>> biom_NetGetInterfaceDetails(@JsonRpcParam("interface") String interfaceName);

    GeneralResponse biom_NetSetEthernetTethering(@JsonRpcParam("enabled") boolean enabled);

    GeneralResponse biom_NetSetInterfaceDetails(@JsonRpcParam("interface") String interfaceName, @JsonRpcParam("dhcp") String dhcp);


    GeneralResponse biom_NetSetInterfaceDetails(@JsonRpcParam("interface") String interfaceName, @JsonRpcParam("ipaddr") String ip, @JsonRpcParam("netmask") String netmask, @JsonRpcParam("gwaddr") String gateway, @JsonRpcParam("dns1") String dns1, @JsonRpcParam("dns2") String dns2);

    GeneralResponse biom_AddWifiConfig(@JsonRpcParam("wpa-ssid") String ssid, @JsonRpcParam("wpa-psk") String psk);

    GeneralResponse biom_ForgetWifiConfig(@JsonRpcParam("ssid") String ssid);

    GeneralResponse biom_WifiConnect(@JsonRpcParam("ssid") String ssid);

    List<Map<String, Object>> biom_WifiScan();

    List<Map<String, Object>> biom_BTScan();

    List<Map<String, Object>> biom_BTListPaired();

    GeneralResponse biom_BTUnpair(@JsonRpcParam("btaddr") String btaddr);

    GeneralResponse biom_BTPair(@JsonRpcParam("btaddr") String btaddr);

    GeneralResponse biom_SetBTDeviceAllowToPair(@JsonRpcParam("btaddr") String btaddr);

    GeneralResponse biom_setEthernetDhcp(@JsonRpcParam("dhcp") String dhcp);

    GeneralResponse biom_setEthernetIpConfig(@JsonRpcParam("dhcp") String dhcp, @JsonRpcParam("ipaddr") String ip, @JsonRpcParam("netmask") String netmask, @JsonRpcParam("gwaddr") String gateway, @JsonRpcParam("dns1") String dns1, @JsonRpcParam("dns2") String dns2);

    GeneralResponse biom_SetLed(@JsonRpcParam("index") int index, @JsonRpcParam("enable") boolean enable, @JsonRpcParam("color") int color);

    GeneralResponse biom_SetLedMask(@JsonRpcParam("mask") int mask);

    GeneralResponse biom_SetIllumination(@JsonRpcParam("index") int index, @JsonRpcParam("enable") boolean enable);

    GeneralResponse biom_SetIlluminationMask(@JsonRpcParam("mask") int mask);

    GeneralResponse biom_TestCamera(@JsonRpcParam("index") int index);

    GeneralResponse biom_TestCameraMask(@JsonRpcParam("mask") int mask);

    GeneralResponse biom_StartNFCTest();

    GeneralResponse biom_ReadNFCTestResult();

    GeneralResponse biom_SetUsbDebuggingEnabled(@JsonRpcParam("enabled") boolean enabled);

    boolean biom_IsUsbDebuggingEnabled();

    GeneralResponse biom_StartNetLoaderServer();

    GeneralResponse biom_StopNetLoaderServer();

    GeneralResponse biom_StartSSTService(@JsonRpcParam("port") String port);

    String biom_ListWarrantiedKeys();


    GeneralResponse biom_SetTimeZone(@JsonRpcParam("timezone") String timezone);

    GeneralResponse biom_SetDateTime(@JsonRpcParam("time") long time);

    String biom_GetCurrentTimeZone();

    String biom_GetDateTime();

}
