package com.android.diagnosis.utils;

import android.util.Log;

public class LogUtils {
    private static final String TAG = "maintenance";

    public static void v(String msg, Object... args) {
        Log.v(TAG, msg);
    }


    public static void d(String msg, Object... args) {
        Log.d(TAG, msg);
    }


    public static void i(String msg, Object... args) {
        Log.i(TAG, msg);
    }


    public static void w(String msg, Object... args) {
        Log.w(TAG, msg);
    }


    public static void e(String msg, Object... args) {
        Log.e(TAG, msg);
    }
}
