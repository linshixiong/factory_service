package com.verifone.maintenance.factory.testcase;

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


import com.verifone.maintenance.R;
import com.verifone.maintenance.factory.abs.AbsFragment;
import com.verifone.maintenance.utils.LogUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Objects;


/**
 * WiFi test item fragment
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

    // Automatic retry count when no data is scanned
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


        // Set target SSID for automatic signal strength judgment
        //tvTarget.setText(getString(R.string.wifi_target, targetSSID, targetRSSI));
        //scanAdapter.setTarget(targetSSID, targetRSSI);
        tvTarget.setVisibility(View.GONE);

        manager = (WifiManager) getContext().getSystemService(Context.WIFI_SERVICE);
        listView.setAdapter(scanAdapter);
        final String[] mac = manager.getFactoryMacAddresses();
        // Cache WiFi address for subsequent data validation
        //PrefsHelper.getDefault(getContext()).put("WLAN_MAC", mac);
        if (mac.length > 0) {
            tvAddress.setText(mac[0]);
        } // MAC address
        cb50g.setChecked(manager.is5GHzBandSupported());         // Support for 5G
        LogUtils.e("MAC Address: %s, Support 5G: %s", mac, cb50g.isChecked());


        // If WiFi is turned off, turn it on
        if (!manager.isWifiEnabled()) {
            LogUtils.e("Attempting to turn on WiFi...");
            manager.setWifiEnabled(true);
        }

        manager.startScan();

        // Display scan results list
        @SuppressLint("MissingPermission")
        List<ScanResult> list = manager.getScanResults();
        if (list != null && !list.isEmpty()) {
            LogUtils.e("WiFi networks found: %s", list.size());
            showScanResult(list);
            return;
        }

        LogUtils.e("No data on first read, starting scan");
        tvScanNum.setText("Scanning WiFi...");
        // No data from direct read, start broadcast listening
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
     * Receive WiFi scan broadcasts and network change broadcasts
     */
    private final BroadcastReceiver wifiReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            switch (intent.getAction()) {
                case WifiManager.SCAN_RESULTS_AVAILABLE_ACTION: {
                    // Display scan results list
                    @SuppressLint("MissingPermission")
                    List<ScanResult> list = manager.getScanResults();
                    if (list != null && !list.isEmpty()) {
                        LogUtils.e("WiFi networks found this scan: %s", list.size());
                        showScanResult(list);
                    } else {
                        LogUtils.e("No WiFi devices found this scan...");
                        if (retryCount > 0) {   // Check available retry count
                            LogUtils.e("Retrying WiFi scan: %s", retryCount);
                            tvScanNum.setText("Retrying...");
                            retryCount--;
                            manager.startScan();
                        } else {
                            // Retry count exhausted, test failed
                            tvScanNum.setText("Unable to detect WiFi device...");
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
                        // PrefsHelper.getDefault(getContext()).put("WLAN_MAC", mac);  // Cache WiFi address for subsequent data verification
                        if (mac.length > 0) {
                            tvAddress.setText(mac[0]);
                        } // MAC address
                        cb50g.setChecked(manager.is5GHzBandSupported());
                    }
                }

                case WifiManager.NETWORK_STATE_CHANGED_ACTION: {
                    // Current connected WiFi name
                    WifiInfo info = manager.getConnectionInfo();
                    if (SupplicantState.COMPLETED == info.getSupplicantState()) {   // Connected, display SSID and IP
                        tvConnect.setText(getString(R.string.wifi_current_connect,
                                info.getSSID().replace("\"", ""),   // SSID
                                "")   // IP
                        );
                        LogUtils.e("Currently connected: %s", tvConnect.getText());
                    } else {
                        tvConnect.setText(R.string.info_none);
                    }
                    break;
                }
            }
        }
    };
}
