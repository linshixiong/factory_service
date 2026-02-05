package com.verifone.maintenance;

import android.app.AlarmManager;
import android.content.Context;
import android.icu.text.SimpleDateFormat;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

import com.verifone.maintenance.update.ApkInstaller;
import com.verifone.maintenance.update.SystemUpdater;
import com.verifone.maintenance.utils.SysInfo;

import java.io.File;
import java.text.ParseException;
import java.util.Date;
import java.util.logging.SimpleFormatter;

public class NetLoaderApi {
    private static final String TAG = "NetLoaderApi";
    private static Context sContext;

    public static void setContext(Context context) {
        sContext = context;
    }

    static {
        System.loadLibrary("netloader");
    }

    public static void rebootSystem() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(200);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
                PowerManager powerManager = (PowerManager) sContext.getSystemService(Context.POWER_SERVICE);
                powerManager.reboot("");
            }
        }).start();

    }

    public static void restartApplication() {
        Log.d(TAG, "restartApplication");
    }

    public static void stopApplication() {
        Log.d(TAG, "stopApplication");
    }

    public static void setDateTime(String dateTime) {
        Log.d(TAG, "setDateTime " + dateTime);
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        try {
            Date date = format.parse(dateTime);
            SystemClock.setCurrentTimeMillis(date.getTime());
        } catch (ParseException e) {
            throw new RuntimeException(e);
        }
    }

    public static String getSerialNumber() {
        Log.d(TAG, "getSerialNumber");

        return Build.getSerial();
    }

    public static String getKernelVersion() {
        Log.d(TAG, "getKernelVersion");

        return SysInfo.getKernelVersion();
    }

    public static boolean startSystemUpdate(String fileName) {
        File file = new File("/data/ota_package/", fileName);
        if (!file.exists()) {
            return false;
        }
        Log.d(TAG, "startSystemUpdate " + file.getAbsolutePath());

        SystemUpdater systemUpdater = new SystemUpdater(sContext, file);
        systemUpdater.start();

        return true;
    }

    public static boolean startInstallPackage(String fileName) {
        File file = new File("/data/ota_package/", fileName);
        if (!file.exists()) {
            return false;
        }

        Log.d(TAG, "startInstallPackage " + file.getAbsolutePath());

        return ApkInstaller.installApk(sContext, file);
    }

    public static native int startNetloaderServer();

    public static native int stopNetloaderServer();


}
