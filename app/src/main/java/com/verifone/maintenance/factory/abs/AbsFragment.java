/*
 * Copyright (c) 2019. All Rights Reserved.
 * Last modified: 2019-08-13 11:04
 * Author: Shawn.XiaFei
 * Office email: shawn.xia@emdoor.com
 * Personal email: Shawn.XiaFei@foxmail.com
 * Personal blog: https://www.jianshu.com/u/22310adb59a8
 * Company: Shenzhen Emdoor Holding Co., Ltd
 * Copyright (c) Emdoor-Group.
 */

package com.verifone.maintenance.factory.abs;

import static com.verifone.maintenance.factory.abs.AbsTestActivity.FULL_SCREEN_UI;

import android.annotation.TargetApi;
import android.app.AlertDialog;
import android.app.Fragment;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import com.verifone.maintenance.R;
import com.verifone.maintenance.utils.LogUtils;

/**
 * Base framework class for specific test interfaces
 */
public abstract class AbsFragment extends Fragment {

    public interface Callback {

        void onDone(final String key, final boolean passed, final String message);

        void onMessage(final String key, final String message);
    }


    /**
     * Callback object registered in Activity to receive Fragment callbacks
     */
    private Callback callback = null;

    private TextView toolbar;
    private CountDownButton btnFail, btnPass;

    // Confirmation dialog for test results, suitable for certain situations like fullscreen mode
    private AlertDialog confirmDialog;
    private long testStartTime;

    protected String key;
    protected String title;
    private String message = "";

    private Handler mTimeoutHandler;


    protected abstract void setTestItemInfo();

    public void addMessage(String message) {

        if (message != null) {
            this.message += "\n" + message;
        }
    }

    public String getKey() {
        return key;
    }

    public String getTitle() {
        return title;
    }

    /**
     * Called in Activity to inject instance object for receiving Fragment callbacks
     */
    public final void setCallback(Callback callback) {
        this.callback = callback;
    }

    /**
     * Inflate the base layout.
     * Subclasses are not allowed to override to avoid losing the base layout.
     */
    @Override
    public final View onCreateView(LayoutInflater inflater, ViewGroup root, Bundle savedInstanceState) {
        //return super.onCreateView(inflater, container, savedInstanceState);
        View view = inflater.inflate(R.layout.fgmt_abs, root, false); //false here, cannot attach to root
        toolbar = view.findViewById(R.id.toolbar);
        btnFail = view.findViewById(R.id.btnFail);
        btnPass = view.findViewById(R.id.btnPass);

        inflateChildView(inflater, (ViewGroup) view.findViewById(R.id.container));

        int timeout = 30;

        if (timeout > 0) {
            Toast.makeText(getContext(), String.format("Please complete the operation within %d seconds", timeout), Toast.LENGTH_SHORT).show();
            mTimeoutHandler = new Handler(Looper.myLooper());
            mTimeoutHandler.postDelayed(timeoutRunnable, timeout * 1000);
        }

        return view;
    }


    private final Runnable timeoutRunnable = new Runnable() {
        @Override
        public void run() {
            autoPerformClick(false, 1000);
        }
    };

    /**
     * Allow subclasses to inflate their own layout.
     * <br/>Usage example: inflater.inflate(R.layout.fgmt_bluetooth, container, true)
     * This way the subclass layout can be attached to the base framework.
     */
    protected abstract void inflateChildView(LayoutInflater inflater, ViewGroup container);

    /**
     * Bind controls and set listeners.
     * Subclasses are not allowed to override to avoid losing base layout events.
     */
    @Override
    public final void onViewCreated(View view, Bundle savedInstanceState) {
        // Record the start time of the current test item
        testStartTime = System.currentTimeMillis();
        LogUtils.e(">>>>>>>>>> >>>>>>>>>>");

        btnFail.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                notifyCallback(false, message);
            }
        });
        btnPass.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                notifyCallback(true, message);
            }
        });
        onChildViewCreated(view, savedInstanceState);
    }

    /**
     * Provided for subclasses to handle control binding, event listening, etc.
     */
    protected abstract void onChildViewCreated(View view, Bundle savedInstanceState);

    /**
     * When destroying Fragment's layout, actively dismiss the confirmation dialog.
     */
    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // Actively release possible countdown to avoid a button counting down (in background)
        // while another button is manually clicked, which could lead to abnormal situations
        btnFail.cancelCountDown();
        btnPass.cancelCountDown();
        dismissConfirmDialog();
        if (mTimeoutHandler != null) {
            mTimeoutHandler.removeCallbacks(timeoutRunnable);
        }
    }

    /**
     * Mark whether the current test item has already triggered a callback to avoid
     * both buttons being clicked quickly at the same time and both callbacks being triggered
     */
    private boolean notified = false;

    public void notifyCallback(boolean pass) {
        notifyCallback(pass, null);
    }


    /**
     * Callback for test results
     */
    private void notifyCallback(boolean pass, String message) {
        if (notified) {
            return;
        }
        notified = true;

        // Record the end time of the current test item
        long delay = System.currentTimeMillis() - testStartTime;

        LogUtils.e("<<<<<<<<<< <<<<<<<<<<\n\n");

        if (null == callback) {
            return;
        }

        if (Looper.getMainLooper().isCurrentThread()) {
            handleCallback(callback, pass, message);
            return;
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                handleCallback(callback, pass, message);
            }
        });
    }

    /**
     * Handle test result callback.
     * <br/>Subclasses can override this method if they need to pass more information to Activity.
     * <br/>In Kotlin, methods modified by protected cannot be overridden by subclasses;
     * if override is needed, add open modifier or change to public.
     */
    protected void handleCallback(Callback callback, boolean pass, String message) {
        // Display prompt information
        callback.onDone(key, pass, message);
    }

    protected final void performClick(boolean pass, String message) {
        notifyCallback(pass, message);
    }

    protected final void performClick(boolean pass) {
        notifyCallback(pass, null);
    }


    /**
     * Trigger test failure
     */
    protected final void performFailClick(String message) {
        notifyCallback(false, message);
    }

    /**
     * Trigger test success
     */
    protected final void performPassClick(String message) {
        notifyCallback(true, message);
    }


    /**
     * Trigger test failure
     */
    protected final void performFailClick() {
        notifyCallback(false, null);
    }

    /**
     * Trigger test success
     */
    protected final void performPassClick() {
        notifyCallback(true, null);
    }

    /**
     * Automatically trigger button click event after countdown ends
     */
    protected final void autoPerformClick(boolean pass, long delay) {
        LogUtils.e("Auto judgment=%s, exit after %ss……", pass, delay / 1000);
        if (Looper.getMainLooper().isCurrentThread()) {
            if (pass) {
                btnPass.setEnabled(true);
                btnPass.startCountDown(delay);
            } else {
                btnFail.setEnabled(true);
                btnFail.startCountDown(delay);
            }
            return;
        }

        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (pass) {
                    btnPass.setEnabled(true);
                    btnPass.startCountDown(delay);
                } else {
                    btnFail.setEnabled(true);
                    btnFail.startCountDown(delay);
                }
            }
        });
    }

    /**
     * Control the visibility of base class buttons (some test items may need fullscreen, such as TP)
     */
    protected void setButtonVisible(final boolean fail, final boolean pass) {
        // Caller is on UI thread, directly operate UI
        if (Looper.getMainLooper().isCurrentThread()) {
            btnFail.setVisibility(fail ? View.VISIBLE : View.GONE);
            btnPass.setVisibility(pass ? View.VISIBLE : View.GONE);
            return;
        }

        // Caller is not on UI thread, switch to UI thread to operate
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                btnFail.setVisibility(fail ? View.VISIBLE : View.GONE);
                btnPass.setVisibility(pass ? View.VISIBLE : View.GONE);
            }
        });
    }

    /**
     * Set button enabled state
     */
    protected void setButtonEnabled(final boolean fail, final boolean pass) {
        // Caller is on UI thread, directly operate UI
        if (Looper.getMainLooper().isCurrentThread()) {
            btnFail.setEnabled(fail);
            btnPass.setEnabled(pass);
            return;
        }

        // Caller is not on UI thread, switch to UI thread to operate
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                btnFail.setEnabled(fail);
                btnPass.setEnabled(pass);
            }
        });
    }

    /**
     * Set whether buttons are clickable
     */
    protected void setButtonClickable(final boolean fail, final boolean pass) {
        // Caller is on UI thread, directly operate UI
        if (Looper.getMainLooper().isCurrentThread()) {
            btnFail.setClickable(fail);
            btnPass.setClickable(pass);
            return;
        }

        // Caller is not on UI thread, switch to UI thread to operate
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                btnFail.setClickable(fail);
                btnPass.setClickable(pass);
            }
        });
    }

    /**
     * Get system service.
     * Encapsulated Activity method.
     */
    @TargetApi(Build.VERSION_CODES.M)
    protected <T> T getSystemService(Class<T> clazz) {
        return getActivity().getSystemService(clazz);
    }

    /**
     * Get system service.
     * Encapsulated Activity method.
     */
    protected <T> T getSystemService(String name) {
        Object obj = getActivity().getSystemService(name);
        if (null == obj) {
            return null;
        } else {
            return (T) obj;
        }
    }

    /**
     * Get ContentResolver
     */
    protected ContentResolver getContentResolver() {
        return getActivity().getContentResolver();
    }

    /**
     * Register broadcast receiver
     */
    protected void registerReceiver(BroadcastReceiver receiver, IntentFilter filter) {
        getActivity().registerReceiver(receiver, filter);
    }

    /**
     * Unregister broadcast receiver
     */
    protected void unregisterReceiver(BroadcastReceiver receiver) {
        getActivity().unregisterReceiver(receiver);
    }

    /**
     * Register broadcast receiver to listen for multiple broadcasts
     */
    protected void registerReceiver(BroadcastReceiver receiver, String... actions) {
        if (null == actions || actions.length == 0) {
            throw new IllegalArgumentException("No Action information found");
        }
        IntentFilter filter = new IntentFilter();
        for (String a : actions) {
            filter.addAction(a);
        }
        getActivity().registerReceiver(receiver, filter);
    }

    /**
     * Run action on UI thread.
     * Subclasses with background threads that need to notify UI refresh can call this method.
     */
    protected void runOnUiThread(Runnable action) {
        getActivity().runOnUiThread(action);
    }

    /**
     * Control whether the current interface is displayed in fullscreen
     */
    protected void setFullscreen(boolean enable) {
        if (null != confirmDialog) {
            // If confirmation dialog is already built, reset Window
            Window window = confirmDialog.getWindow();
            if (null != window) {
                window.getDecorView().setSystemUiVisibility(FULL_SCREEN_UI);
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
        }
        setButtonVisible(!enable, !enable);
        toolbar.setVisibility(enable ? View.GONE : View.VISIBLE);
    }

    /**
     * Check permission
     */
    protected int checkSelfPermission(String permission) {
        return getActivity().checkSelfPermission(permission);
    }

    /**
     * Replace findViewById, for subclass use.
     * <br/>Cannot be used in {@link #onCreateView(LayoutInflater, ViewGroup, Bundle)} of this class.
     */
    protected <T extends View> T $(int id) {
        return getView().findViewById(id);
    }

    /**
     * Get Activity's WindowManager
     */
    protected WindowManager getWindowManager() {
        return getActivity().getWindowManager();
    }

    /**
     * Get default Display
     */
    protected Display getDefaultDisplay() {
        return getWindowManager().getDefaultDisplay();
    }


    /**
     * Execute after clicking the "Retry" button in the dialog
     */
    protected void onPerformDialogRetry() {
    }

    /**
     * Close confirmation dialog
     */
    protected void dismissConfirmDialog() {
        if (null != confirmDialog) {
            confirmDialog.dismiss();
            confirmDialog = null;
        }
    }

    @Override
    public void onDetach() {
        super.onDetach();
    }
}
