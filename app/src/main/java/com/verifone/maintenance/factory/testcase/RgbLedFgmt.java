package com.verifone.maintenance.factory.testcase;

import android.content.Context;
import android.hardware.camera2.CameraManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.verifone.maintenance.factory.abs.AbsFragment;


public class RgbLedFgmt extends AbsFragment {
    private CameraManager manager;

    @Override
    protected void setTestItemInfo() {

    }

    @Override
    protected void inflateChildView(LayoutInflater inflater, ViewGroup container) {

    }

    @Override
    protected void onChildViewCreated(View view, Bundle savedInstanceState) {

        setButtonEnabled(true, true);
        manager = (CameraManager) getContext().getSystemService(Context.CAMERA_SERVICE);
        setRgbLedOn(true);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        setRgbLedOn(false);
    }

    public void setRgbLedOn(boolean on) {
        try {
            manager.setTorchMode("0", on);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}

