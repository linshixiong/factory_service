package com.verifone.maintenance.utils;

import android.util.Log;

/**
 * Logging utility class for maintenance mode.
 * Provides convenient methods for logging at different levels with a common TAG.
 */
public class LogUtils {
    /** Common log tag for maintenance mode */
    private static final String TAG = "maintenance";

    /**
     * Log a verbose message.
     *
     * @param msg Message format string
     * @param args Optional arguments for formatting (currently unused)
     */
    public static void v(String msg, Object... args) {
        Log.v(TAG, msg);
    }

    /**
     * Log a debug message.
     *
     * @param msg Message format string
     * @param args Optional arguments for formatting (currently unused)
     */
    public static void d(String msg, Object... args) {
        Log.d(TAG, msg);
    }

    /**
     * Log an info message.
     *
     * @param msg Message format string
     * @param args Optional arguments for formatting (currently unused)
     */
    public static void i(String msg, Object... args) {
        Log.i(TAG, msg);
    }

    /**
     * Log a warning message.
     *
     * @param msg Message format string
     * @param args Optional arguments for formatting (currently unused)
     */
    public static void w(String msg, Object... args) {
        Log.w(TAG, msg);
    }

    /**
     * Log an error message.
     *
     * @param msg Message format string
     * @param args Optional arguments for formatting (currently unused)
     */
    public static void e(String msg, Object... args) {
        Log.e(TAG, msg);
    }
}
