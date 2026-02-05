package com.verifone.maintenance.utils;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SysInfo {

    private static final String TAG = "SysInfo";

    public static String getKernelVersion() {
        String kernelVersion = "";
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/version"))) {
            kernelVersion = reader.readLine();
            String[] array = kernelVersion.split(" ");
            if (array.length >= 3) {
                kernelVersion = array[2];
            }
            array = kernelVersion.split("-");
            if (array.length >= 1) {
                kernelVersion = array[0];
            }

        } catch (IOException e) {
            e.printStackTrace();
        }
        return kernelVersion;
    }


    public static Map<String, PackageInfo> getAppList(Context context) {
        Map<String, PackageInfo> appList = new HashMap<>();
        PackageManager packageManager = context.getPackageManager();
        List<ApplicationInfo> installedApplications = packageManager.getInstalledApplications(PackageManager.GET_META_DATA);
        List<ResolveInfo> appListHasLauncherEntry = getAppListHasLauncherEntry(context);

        for (ApplicationInfo applicationInfo : installedApplications) {
            try {
                PackageInfo packageInfo = packageManager.getPackageInfo(applicationInfo.packageName, PackageManager.GET_ACTIVITIES);
                if (filterApp(packageInfo.applicationInfo)) {
                    if (!appList.containsKey(packageInfo.packageName)) {
                        appList.put(packageInfo.packageName, packageInfo);
                    }
                }
            } catch (PackageManager.NameNotFoundException e) {
                e.printStackTrace();
            }
        }
        for (ResolveInfo resolveInfo : appListHasLauncherEntry) {
            try {
                PackageInfo packageInfo = packageManager.getPackageInfo(resolveInfo.getComponentInfo().packageName, PackageManager.GET_ACTIVITIES);

                if (!appList.containsKey(packageInfo.packageName)) {
                    appList.put(packageInfo.packageName, packageInfo);
                }
            } catch (PackageManager.NameNotFoundException e) {
                e.printStackTrace();
            }
        }

        return appList;
    }

    public static List<ResolveInfo> getAppListHasLauncherEntry(Context context) {
        Intent intent = new Intent();
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        intent.setAction(Intent.ACTION_MAIN);

        final PackageManager pm = context.getPackageManager();

        return pm.queryIntentActivities(intent, 0);
    }

    public static boolean filterApp(ApplicationInfo info) {
        if (info.packageName.contains("verifone") || info.packageName.contains("emdoor")) {
            return true;
        } else if (hasFlag(info.flags, ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) {
            return true;
        } else return !hasFlag(info.flags, ApplicationInfo.FLAG_SYSTEM);
    }

    private static boolean hasFlag(int flags, int flag) {
        return (flags & flag) != 0;
    }
}
