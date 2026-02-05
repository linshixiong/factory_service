package com.verifone.maintenance.factory;

/**
 * Listener interface for factory test command results.
 * Implementations receive callbacks when test results are available.
 */
public interface IFactoryCommandListener {
    /**
     * Called when a test result is available.
     *
     * @param data Test result data as byte array
     */
    void onTestResult(byte[] data);
}
