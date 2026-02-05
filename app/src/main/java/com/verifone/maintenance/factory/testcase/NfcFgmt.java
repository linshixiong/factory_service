package com.verifone.maintenance.factory.testcase;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.verifone.maintenance.factory.abs.AbsFragment;


public class NfcFgmt extends AbsFragment {

    private static final String TAG = "NfcFgmt";


    @Override
    protected void setTestItemInfo() {

    }

    @Override
    protected void inflateChildView(LayoutInflater inflater, ViewGroup container) {

    }

    @Override
    protected void onChildViewCreated(View view, Bundle savedInstanceState) {
        setButtonEnabled(true, false);
        Intent intent = new Intent(getContext(), NfcHostApduService.class);
        getContext().startService(intent);
        IntentFilter intentFilter = new IntentFilter();
        intentFilter.addAction("NFC_APDU_SELECT_OK");
        getContext().registerReceiver(broadcastReceiver, intentFilter);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        getContext().unregisterReceiver(broadcastReceiver);
    }

    private final BroadcastReceiver broadcastReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if ("NFC_APDU_SELECT_OK".equals(intent.getAction())) {
                autoPerformClick(true, 1000);
            }
        }
    };
}
