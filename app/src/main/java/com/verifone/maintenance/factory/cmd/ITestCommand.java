package com.verifone.maintenance.factory.cmd;

import android.content.Context;

/**
 * Interface for test command execution.
 * Defines the contract for processing test commands and generating responses.
 */
public interface ITestCommand {
    /**
     * Execute the test command.
     *
     * @param context Android application context
     * @param command Command data as byte array
     */
    void run(Context context, byte[] command);

    /**
     * Create the response to send back after command execution.
     *
     * @return Response data as byte array
     */
    byte[] createResponseToSend();

}
