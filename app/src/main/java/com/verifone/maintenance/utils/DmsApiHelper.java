package com.verifone.maintenance.utils;

import android.content.Context;

import com.verifone.dmsagent.api.VfiDmsApi;

public class DmsApiHelper {


    public static VfiDmsApi getVfiDmsApi(Context context) {
        return new VfiDmsApi(context);
    }
}
