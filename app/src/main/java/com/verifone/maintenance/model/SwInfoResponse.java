package com.verifone.maintenance.model;

import android.os.Build;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.verifone.maintenance.utils.SysInfo;

import java.util.ArrayList;
import java.util.List;


public class SwInfoResponse {

    public SwInfoResponse() {
        kernel = new SoftwareVersion();
        kernel.name = "kernel";
        kernel.type = "sys";
        kernel.version = SysInfo.getKernelVersion();

        os = new SoftwareVersion();
        os.name = "os";
        os.type = "sys";
        os.version = Build.DISPLAY;

        apps = new ArrayList<>();
    }

    public void addAppList(String name, String version, String packageName) {
        SoftwareVersion appVersion = new SoftwareVersion();
        appVersion.name = name;
        appVersion.version = version;
        appVersion.type = "apk";
        appVersion.packageName = packageName;
        apps.add(appVersion);
    }

    @JsonSerialize
    SoftwareVersion kernel;

    @JsonSerialize
    List<SoftwareVersion> apps;

    @JsonSerialize
    SoftwareVersion os;
}
