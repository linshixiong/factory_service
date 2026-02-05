package com.verifone.maintenance.factory.testcase;

import static android.content.Context.SENSOR_SERVICE;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.verifone.maintenance.factory.abs.AbsFragment;

import java.util.List;


public class DTofFgmt extends AbsFragment {

    private static SensorManager mSensorManager = null;
    private Sensor mDtofSensor;
    private final static int TYPE_DTOF = 2;
    private DtofSensorListener sensorListener;
    private boolean dataChanged;
    private boolean isPass;
    private StringBuilder sb;

    @Override
    protected void setTestItemInfo() {

    }

    @Override
    protected void inflateChildView(LayoutInflater inflater, ViewGroup container) {

    }

    @Override
    protected void onChildViewCreated(View view, Bundle savedInstanceState) {

        setButtonEnabled(true, true);
        mSensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        run();
    }


    public int run() {
        dataChanged = false;
        isPass = false;
        sb = new StringBuilder();
        List<Sensor> sensorList = mSensorManager.getSensorList(Sensor.TYPE_ALL);
        for (Sensor sensor : sensorList) {
            if (sensor.getType() == TYPE_DTOF) {
                mDtofSensor = sensor;
            }
        }

        if (mDtofSensor == null) {
            performClick(false);
            return 1;
        }

        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
        sensorListener = new DtofSensorListener();
        mSensorManager.registerListener(sensorListener, mDtofSensor, SensorManager.SENSOR_DELAY_NORMAL);

        return 0;
    }

    public class DtofSensorListener implements SensorEventListener {

        public void onSensorChanged(SensorEvent event) {
            if (event.sensor == mDtofSensor) {
                sb.setLength(6);
                float[] dTOFValues = event.values;
                if (dTOFValues != null && dTOFValues.length > 1) {
                    for (int i = 0; i < dTOFValues.length; i++) {
                        sb.append("values[").append(i).append("] =").append(dTOFValues[i]).append("\n");
                    }
                }
                float value1 = dTOFValues[0];
                float value2 = dTOFValues[1];
                float value3 = dTOFValues[2];
                String formatData1 = formatData(value1);
                String formatData2 = formatData(value2);
                String formatData3 = formatData(value3);

                if (value1 < 10.0f && value1 > 0) {
                    isPass = true;
                }

                if (!"0".equals(formatData1) && !"0".equals(formatData2) && !"0".equals(formatData3)) {
                    dataChanged = true;
                }
            }

            if (dataChanged) {
                performClick(true);
            }
        }

        public void onAccuracyChanged(Sensor arg0, int arg1) {
        }
    }

    //Convert float num to String，discard values after the decimal point
    private String formatData(float data) {

        Float f = data;
        int intValue = f.intValue();

        return String.valueOf(intValue);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mSensorManager.unregisterListener(sensorListener);

    }
}
