/*
 * Copyright (C) 2018 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.verifone.maintenance.update;

import android.content.Context;
import android.os.AsyncTask;
import android.os.Handler;
import android.os.PowerManager;
import android.os.UpdateEngine;
import android.os.UpdateEngineCallback;
import android.util.Log;

import com.android.internal.util.Preconditions;

import java.io.File;
import java.io.IOException;

/**
 * Display update state and progress.
 */
public class SystemUpdater {
    public static final String EXTRA_RESUME_UPDATE = "resume_update";

    private static final String TAG = "SystemUpdater";
    private static final String REBOOT_REASON = "reboot-ab-update";

    private Context mContext;
    private File mUpdateFile;
    private PowerManager mPowerManager;
    private final UpdateVerifier mPackageVerifier = new UpdateVerifier();
    private final UpdateEngine mUpdateEngine = new UpdateEngine();

    private final CarUpdateEngineCallback mCarUpdateEngineCallback = new CarUpdateEngineCallback();

    private int updateState = -1;
    private int status = -1;

    public SystemUpdater(Context context, File file) {
        this.mUpdateFile = file;
        this.mContext = context;
        mPowerManager = (PowerManager) this.mContext.getSystemService(Context.POWER_SERVICE);
    }


    public void start() {
        // Extract the necessary information and begin the update.
        updateState = -1;
        mUpdateEngine.bind(mCarUpdateEngineCallback, new Handler(mContext.getMainLooper()));
        mPackageVerifier.execute(mUpdateFile);
    }

    public void stop() {
        mPackageVerifier.cancel(true);
    }

    public int getUpdateState() {
        return updateState;
    }

    /**
     * Reboot the system.
     */
    private void rebootNow() {
        if (Log.isLoggable(TAG, Log.INFO)) {
            Log.i(TAG, "Rebooting Now.");
        }
        mPowerManager.reboot(REBOOT_REASON);
    }

    /**
     * Attempt to install the update that is copied to the device.
     */
    private void installUpdate(UpdateParser.ParsedUpdate parsedUpdate) {
        if (status != UpdateEngine.UpdateStatusConstants.IDLE) {
            mUpdateEngine.cancel();
        }
        mUpdateEngine.applyPayload(
                parsedUpdate.mUrl, parsedUpdate.mOffset, parsedUpdate.mSize, parsedUpdate.mProps);
    }


    /**
     * Attempt to verify the update and extract information needed for installation.
     */
    private class UpdateVerifier extends AsyncTask<File, Void, UpdateParser.ParsedUpdate> {

        @Override
        protected UpdateParser.ParsedUpdate doInBackground(File... files) {
            Preconditions.checkArgument(files.length > 0, "No file specified");
            File file = files[0];
            try {
                return UpdateParser.parse(file);
            } catch (IOException e) {
                Log.e(TAG, String.format("For file %s", file), e);
                updateState = 1;
                return null;
            }
        }

        @Override
        protected void onPostExecute(UpdateParser.ParsedUpdate result) {
            if (result == null) {
                updateState = 2;
                return;
            }
            if (!result.isValid()) {
                Log.e(TAG, String.format("Failed verification %s", result));
                updateState = 3;
                return;
            }
            Log.i(TAG, result.toString());

            installUpdate(result);
        }
    }

    /**
     * Handles events from the UpdateEngine.
     */
    public class CarUpdateEngineCallback extends UpdateEngineCallback {

        @Override
        public void onStatusUpdate(int status, float percent) {
            SystemUpdater.this.status = status;
            Log.d(TAG, String.format("onStatusUpdate %d, Percent %.2f", status, percent));
            if (status == UpdateEngine.UpdateStatusConstants.IDLE) {

            }
            if (status == UpdateEngine.UpdateStatusConstants.UPDATED_NEED_REBOOT) {
                updateState = 0;
                rebootNow();
            }
        }

        @Override
        public void onPayloadApplicationComplete(int errorCode) {
            updateState = 4;
            Log.w(TAG, String.format("onPayloadApplicationComplete %d", errorCode));
        }
    }
}
