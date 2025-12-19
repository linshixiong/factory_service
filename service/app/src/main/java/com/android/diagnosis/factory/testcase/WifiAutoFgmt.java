package com.android.diagnosis.factory.testcase;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.ScanResult;
import android.net.wifi.SupplicantState;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.TextView;


import com.android.diagnosis.R;
import com.android.diagnosis.factory.abs.AbsFragment;
import com.android.diagnosis.utils.LogUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Objects;


/**
 * Wifi 测试项
 */
public class WifiAutoFgmt extends AbsFragment {
    private ListView listView;
    private TextView tvAddress, tvScanNum, tvConnect;
    private CheckBox cb50g;
    private TextView tvTarget;

    private ScanResultAdapter scanAdapter = new ScanResultAdapter();
    private WifiManager manager;
    private IntentFilter wifiFilter;
    private String targetSSID;
    private int targetRSSI;

    // 扫描不到数据时，自动重试次数
    private int retryCount = 3;

    //private final String targetSSID = SettingsProvider.INSTANCE.getGlobal(AppProxy.KEY_WIFI_TARGET_SSID, AppProxy.DEF_WIFI_TARGET_SSID);
    //private final int targetRSSI = SettingsProvider.INSTANCE.getGlobal(AppProxy.KEY_WIFI_TARGET_RSSI, AppProxy.DEF_WIFI_TARGET_RSSI);

    private final HashMap<String, ScanResult> scanMap = new HashMap<>();

    @Override
    protected void setTestItemInfo() {

    }

    @Override
    protected void inflateChildView(LayoutInflater inflater, ViewGroup container) {
        inflater.inflate(R.layout.fgmt_wifi_auto, container, true);
    }

    @Override
    protected void onChildViewCreated(View view, Bundle savedInstanceState) {
        setButtonEnabled(true, false);
        listView = $(R.id.listView);
        tvAddress = $(R.id.tvAddress);
        tvScanNum = $(R.id.tvScanNum);
        tvConnect = $(R.id.tvConnect);
        cb50g = $(R.id.cb50g);
        tvTarget = $(R.id.tvTarget);


        // 设置自动判断信号强度的目标SSID
        //tvTarget.setText(getString(R.string.wifi_target, targetSSID, targetRSSI));
        //scanAdapter.setTarget(targetSSID, targetRSSI);
        tvTarget.setVisibility(View.GONE);

        manager = (WifiManager) getContext().getSystemService(Context.WIFI_SERVICE);
        listView.setAdapter(scanAdapter);
        final String[] mac = manager.getFactoryMacAddresses();
        //PrefsHelper.getDefault(getContext()).put("WLAN_MAC", mac);  //缓存WiFi地址，供后续检验数据时使用
        if (mac.length > 0) {
            tvAddress.setText(mac[0]);
        }//Mac 地址
        cb50g.setChecked(manager.is5GHzBandSupported());         //是否支持 5G
        LogUtils.e("MAC地址：%s，支持5G：%s", mac, cb50g.isChecked());


        //若 WIFI 是关闭的，则打开它
        if (!manager.isWifiEnabled()) {
            LogUtils.e("尝试开启WIFI……");
            manager.setWifiEnabled(true);
        }

        manager.startScan();

        //显示搜索列表
        @SuppressLint("MissingPermission")
        List<ScanResult> list = manager.getScanResults();
        if (list != null && !list.isEmpty()) {
            LogUtils.e("读取到WIFI：%s", list.size());
            showScanResult(list);
            return;
        }

        LogUtils.e("首次读取列表无数据，启动扫描");
        tvScanNum.setText("正在扫描WIFI……");
        //直接读取没有数据，则启动广播监听
        wifiFilter = new IntentFilter();
        wifiFilter.addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
        wifiFilter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        wifiFilter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        registerReceiver(wifiReceiver, wifiFilter);

    }

    private ScanResult findTarget(List<ScanResult> list) {
        for (ScanResult sr : list) {
            if (Objects.equals(targetSSID, sr.SSID)) {
                return sr;
            }
        }
        return null;
    }


    private void showScanResult(List<ScanResult> list) {
        tvScanNum.setText(getString(R.string.wifi_scan_num, list.size()));
        scanAdapter.clear();
        scanAdapter.addAll(list);
        scanAdapter.notifyDataSetChanged();

        boolean is24GWifiTestPass = false;
        boolean is5GWifiTestPass = false;
        for (ScanResult result : list) {
            if (result.frequency <= 2484) {
                is24GWifiTestPass = true;
            } else {
                is5GWifiTestPass = true;
            }
        }

        autoPerformClick(is24GWifiTestPass && is5GWifiTestPass, 1000);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (null != wifiFilter) {
            unregisterReceiver(wifiReceiver);
            wifiFilter = null;
        }
    }

    /**
     * 接收 WIFI 扫描广播，网络变化广播
     */
    private final BroadcastReceiver wifiReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            switch (intent.getAction()) {
                case WifiManager.SCAN_RESULTS_AVAILABLE_ACTION: {
                    //显示搜索列表
                    @SuppressLint("MissingPermission")
                    List<ScanResult> list = manager.getScanResults();
                    if (list != null && !list.isEmpty()) {
                        LogUtils.e("本次扫描到WIFI：%s", list.size());
                        showScanResult(list);
                    } else {
                        LogUtils.e("本次未扫描到WiFi设备……");
                        if (retryCount > 0) {   // 判断可用重试次数
                            LogUtils.e("重试WIFI扫描：%s", retryCount);
                            tvScanNum.setText("正在重试……");
                            retryCount--;
                            manager.startScan();
                        } else {
                            // 重试次数用完，判定失败
                            tvScanNum.setText("无法描到WiFi设备……");
                            autoPerformClick(false, 3000);
                        }
                    }
                    break;
                }
                case WifiManager.WIFI_STATE_CHANGED_ACTION: {
                    int wifiState = intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN);
                    if (wifiState == WifiManager.WIFI_STATE_ENABLED) {
                        manager.startScan();
                        final String[] mac = manager.getFactoryMacAddresses();
                        //PrefsHelper.getDefault(getContext()).put("WLAN_MAC", mac);  //缓存WiFi地址，供后续检验数据时使用
                        if (mac.length > 0) {
                            tvAddress.setText(mac[0]);
                        }//Mac 地址
                        cb50g.setChecked(manager.is5GHzBandSupported());
                    }
                }

                case WifiManager.NETWORK_STATE_CHANGED_ACTION: {
                    //当前连接的 WIFI 名称
                    WifiInfo info = manager.getConnectionInfo();
                    if (SupplicantState.COMPLETED == info.getSupplicantState()) {   //已连接，显示 SSID 和 IP
                        tvConnect.setText(getString(R.string.wifi_current_connect,
                                info.getSSID().replace("\"", ""),   // SSID
                                "")   // IP
                        );
                        LogUtils.e("当前已连接：%s", tvConnect.getText());
                    } else {
                        tvConnect.setText(R.string.info_none);
                    }
                    break;
                }
            }
        }
    };
}
