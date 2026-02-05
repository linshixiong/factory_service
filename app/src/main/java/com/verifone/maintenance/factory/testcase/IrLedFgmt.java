package com.verifone.maintenance.factory.testcase;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.verifone.maintenance.factory.abs.AbsFragment;
import com.verifone.maintenance.utils.FileUtils;

import java.io.IOException;


public class IrLedFgmt extends AbsFragment {
    private final String irLed1Path = "/sys/devices/platform/soc/4ac0000.qcom,qupv3_0_geni_se/4a84000.i2c/i2c-0/0-0063/led1";
    private final String irLed2Path = "/sys/devices/platform/soc/4ac0000.qcom,qupv3_0_geni_se/4a84000.i2c/i2c-0/0-0063/led2";

    @Override
    protected void setTestItemInfo() {

    }

    @Override
    protected void inflateChildView(LayoutInflater inflater, ViewGroup container) {

    }

    @Override
    protected void onChildViewCreated(View view, Bundle savedInstanceState) {

        setButtonEnabled(true, true);
        try {
            setIrLed1On();
            setIrLed2On();
        } catch (IOException e) {
            e.printStackTrace();
        }

    }

    private void setIrLed1On() throws IOException {
        String value = FileUtils.readString(irLed1Path);
        FileUtils.writeFile(irLed1Path, "127");
        String afterValue = FileUtils.readAllString(irLed1Path);
    }

    private void setIrLed2On() throws IOException {
        String value = FileUtils.readString(irLed2Path);
        FileUtils.writeFile(irLed2Path, "127");
        String afterValue = FileUtils.readString(irLed2Path);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        try {
            FileUtils.writeFile(irLed1Path, "0");
            FileUtils.writeFile(irLed2Path, "0");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
