package com.verifone.maintenance.update;

import android.annotation.Nullable;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageInstaller;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * APK installation service
 * Handles the installation of APK packages on the device
 */
public class ApkInstallerService extends Service {

    private final static String TAG = "InstallerApkService";

    @Override
    public void onCreate() {
        super.onCreate();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        installApk();
        return super.onStartCommand(intent, flags, startId);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void installApk() {
        Log.e(TAG, "==安装");
        PackageInstaller.Session session = null;
        try {
            PackageInstaller packageInstaller = getPackageInstaller();
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            int sessionId = packageInstaller.createSession(params);
            session = packageInstaller.openSession(sessionId);

            try (OutputStream packageInSession = session.openWrite("package", 0, -1);
                 InputStream is = getAssets().open("dev-v1.0.1-release.apk")) {
                byte[] buffer = new byte[16384];
                int n;
                while ((n = is.read(buffer)) >= 0) {
                    packageInSession.write(buffer, 0, n);
                }
            }
            // Create broadcast receiver for installation status
            Intent intent = new Intent(getApplicationContext(), InstallStatusBroadcastReceiver.class);
            intent.setAction(PACKAGE_INSTALLED_ACTION);
            // Alternatively, you can use getService callback for notification
            PendingIntent pendingIntent = PendingIntent.getBroadcast(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT);
            IntentSender statusReceiver = pendingIntent.getIntentSender();
            // Commit session to start installation workflow
            session.commit(statusReceiver);
        } catch (IOException e) {
            throw new RuntimeException("Couldn't install package", e);
        } catch (RuntimeException e) {
            if (session != null) {
                session.abandon();
            }
            throw e;
        }
    }

    @NonNull
    private PackageInstaller getPackageInstaller() {
        PackageInstaller packageInstaller = getPackageManager().getPackageInstaller();
        packageInstaller.registerSessionCallback(new PackageInstaller.SessionCallback() {
            @Override
            public void onCreated(int sessionId) {
                Log.e(TAG, "==onCreated==sessionId: " + sessionId);
            }

            @Override
            public void onBadgingChanged(int sessionId) {
                Log.e(TAG, "==onBadgingChanged==sessionId: " + sessionId);
            }

            @Override
            public void onActiveChanged(int sessionId, boolean active) {
                Log.e(TAG, "==onActiveChanged==sessionId: " + sessionId);
            }

            @Override
            public void onProgressChanged(int sessionId, float progress) {
                Log.e(TAG, "===onProgressChanged=sessionId: " + sessionId + "===progress: " + progress);
            }

            @Override
            public void onFinished(int sessionId, boolean success) {
                Log.e(TAG, "===onFinished=sessionId: " + sessionId);
            }
        });
        return packageInstaller;
    }

    public static final String PACKAGE_INSTALLED_ACTION =
            "com.rishun.systemsetting.INSTALLER_SETTING";

    static class InstallStatusBroadcastReceiver extends BroadcastReceiver {

        private static final String TAG = "InstallStatus";

        @Override
        public void onReceive(Context context, Intent intent) {
            Bundle extras = intent.getExtras();
            if (PACKAGE_INSTALLED_ACTION.equals(intent.getAction())) {
                int status = extras.getInt(PackageInstaller.EXTRA_STATUS);
                String message = extras.getString(PackageInstaller.EXTRA_STATUS_MESSAGE);

                switch (status) {
                    case PackageInstaller.STATUS_PENDING_USER_ACTION:
                        break;

                    case PackageInstaller.STATUS_SUCCESS:
                        // Installation successful
                        Log.d(TAG, "Install succeeded!");
                        break;

                    case PackageInstaller.STATUS_FAILURE:
                    case PackageInstaller.STATUS_FAILURE_ABORTED:
                    case PackageInstaller.STATUS_FAILURE_BLOCKED:
                    case PackageInstaller.STATUS_FAILURE_CONFLICT:
                    case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE:
                    case PackageInstaller.STATUS_FAILURE_INVALID:
                    case PackageInstaller.STATUS_FAILURE_STORAGE:
                        Log.e(TAG, "Install failed!" + status + ", " + message);
                        break;
                    default:
                        Log.e(TAG, "Unrecognized status received from installer: " + status);
                }
            }
        }
    }

}