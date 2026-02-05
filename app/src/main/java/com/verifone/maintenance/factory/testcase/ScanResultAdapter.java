/*
 * Copyright (c) 2019. All Rights Reserved.
 * 最后修改：2019-08-07 16:26
 * 作者昵称：Shawn.XiaFei
 * 办公邮箱：shawn.xia@emdoor.com
 * 个人邮箱：Shawn.XiaFei@foxmail.com
 * 个人博客：https://www.jianshu.com/u/22310adb59a8
 * 任职单位：深圳市亿道控股有限公司
 * Copyright (c) Emdoor-Group.
 */

package com.verifone.maintenance.factory.testcase;

import android.graphics.Color;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.view.View;
import android.widget.TextView;

import com.verifone.maintenance.R;
import com.verifone.maintenance.factory.abs.AbsLVAdapter;


/**
 * Wifi 扫描列表适配器
 */
public class ScanResultAdapter extends AbsLVAdapter<ScanResult, ScanResultAdapter.ViewHolder> {

    private String ssid;
    private int rssi;

    public ScanResultAdapter() {
        super(R.layout.item_wifi);
    }

    @Override
    protected ViewHolder createViewHolder(View itemView) {
        return new ViewHolder(itemView);
    }

    @Override
    protected void bindViewHolder(int position, ViewHolder holder) {
        final ScanResult item = getItem(position);

        int level = WifiManager.calculateSignalLevel(item.level, 5);
        /*if (WifiUtils.Auth.isEncrypted(item.capabilities)) {
            level += 10;
        }*/
        holder.rssi.setText(String.format("%ddBm [%d]", item.level, level));
        holder.ssid.setText(item.SSID);
        holder.bssid.setText(item.BSSID);
        holder.frequency.setText(item.frequency + "MHz");

        // Highlight when target WiFi is matched
        if (null == ssid || !ssid.equals(item.SSID)) {
            holder.itemView.setBackgroundColor(Color.TRANSPARENT);
            return;
        }
        // Show green or red based on signal strength
        if(rssi <= item.level){
            holder.itemView.setBackgroundColor(Color.GREEN);
        }
        else {
            holder.itemView.setBackgroundColor(Color.RED);
        }
    }

    public void setTarget(String ssid, int rssi) {
        this.ssid = ssid;
        this.rssi = rssi;
    }

    public static class ViewHolder extends AbsLVAdapter.ViewHolder {
        private TextView rssi;
        private TextView ssid;
        private TextView bssid;
        private TextView frequency;

        public ViewHolder(View itemView) {
            super(itemView);
            rssi = $(R.id.rssi);
            ssid = $(R.id.ssid);
            bssid = $(R.id.bssid);
            frequency = $(R.id.frequency);
        }
    }
}
