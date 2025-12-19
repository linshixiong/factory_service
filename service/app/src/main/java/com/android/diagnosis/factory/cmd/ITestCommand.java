package com.android.diagnosis.factory.cmd;

import android.content.Context;

public interface ITestCommand {
    void run(Context context, byte[] command);

    byte[] createResponseToSend();


}
