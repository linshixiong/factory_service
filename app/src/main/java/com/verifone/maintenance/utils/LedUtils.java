package com.verifone.maintenance.utils;

import android.util.Log;

import java.io.IOException;

public class LedUtils {
    private static final String TAG = "LedUtils";
    private static final String irLed1Path = "/sys/devices/platform/soc/4ac0000.qcom,qupv3_0_geni_se/4a84000.i2c/i2c-0/0-0063/led1";
    private static final String irLed2Path = "/sys/devices/platform/soc/4ac0000.qcom,qupv3_0_geni_se/4a84000.i2c/i2c-0/0-0063/led2";

    public static void setLedOnOff(int index, boolean on) throws IOException {
        setLedOnOff(index, on, 0xffffff);
    }


    public static void setLedOnOff(int index, boolean on, int color) throws IOException {
        String text = "";
        if (!on) {
            color = 0;
        }
        text = String.format("%d 0x%06x", index, color);

        FileUtils.writeFile("/sys/class/leds/aw210xx_led/rgbcolor", text);
    }

    public static void setLedOnOff(int data) throws IOException {

        FileUtils.writeFile("/sys/bus/i2c/drivers/aw210xx_led/1-0020/leds/aw210xx_led/effect", String.valueOf(data));
    }

    public static void setIrLedOn(boolean on) throws IOException {
        if (on) {
            FileUtils.writeFile(irLed1Path, "127");
            FileUtils.writeFile(irLed2Path, "127");
        } else {
            FileUtils.writeFile(irLed1Path, "0");
            FileUtils.writeFile(irLed2Path, "0");
        }
    }
}
