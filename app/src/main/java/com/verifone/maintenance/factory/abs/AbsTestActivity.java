package com.verifone.maintenance.factory.abs;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Fragment;
import android.app.StatusBarManager;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.Window;

import com.verifone.maintenance.utils.LogUtils;


/**
 * Test mode base Activity.
 */
public abstract class AbsTestActivity extends Activity implements View.OnSystemUiVisibilityChangeListener, AbsFragment.Callback {


    /**
     * Fullscreen parameters
     */
    public static final int FULL_SCREEN_UI = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_IMMERSIVE
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    );

    /**
     * Used to record test time
     */
    private long testStartTime;

    private StatusBarManager statusBarManager;

    protected void configWindow(Window window) {
        window.getDecorView().setSystemUiVisibility(FULL_SCREEN_UI);
        window.getDecorView().setOnSystemUiVisibilityChangeListener(this); // Listen for fullscreen display
    }


    @SuppressLint("MissingPermission")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configWindow(getWindow());
        //setContentView(R.layout.activity_abs);
        statusBarManager = (StatusBarManager) getSystemService(Context.STATUS_BAR_SERVICE);
//        int state = StatusBarManager.DISABLE_EXPAND | StatusBarManager.DISABLE_NAVIGATION | StatusBarManager.DISABLE_BACK;
        statusBarManager.disable(StatusBarManager.DISABLE_MASK);


        //startLockTask();    // Lock screen, disable navigation keys
        // Record the end time of the current test item
        testStartTime = System.currentTimeMillis();


        BluetoothAdapter.getDefaultAdapter().enable();

        onTestReady();
    }

    private void setFontScale(float fontScale) {
        Configuration configuration = getResources().getConfiguration();
        configuration.fontScale = (float) fontScale;
        DisplayMetrics metrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(metrics);
        metrics.scaledDensity = configuration.fontScale * metrics.density;
        configuration.densityDpi = (int) getResources().getDisplayMetrics().xdpi;
        getBaseContext().getResources().updateConfiguration(configuration, metrics);
    }


    /**
     * Request fullscreen after detecting navigation bar in UI
     */
    @Override
    public void onSystemUiVisibilityChange(int visibility) {
        LogUtils.w("visibility=%s, FULL_SCREEN_UI=%s", visibility, FULL_SCREEN_UI);
        if (visibility == 0) {  // 0 means navigation bar appears
            // Without adding delay here, there will be an illusion that the navigation bar is locked and cannot come out
            getWindow().getDecorView().setSystemUiVisibility(FULL_SCREEN_UI);
        }
    }

    /**
     * Test item base framework is ready, custom test item list can be loaded, start test process
     */
    protected abstract void onTestReady();

    @Override
    protected void onDestroy() {

        // Record the end time of current test item in file
        long delay = System.currentTimeMillis() - testStartTime;
        LogUtils.e("Test ended! Total time: %sms", delay);
        LogUtils.e("<<<<<<<<<< <<<<<<<<<< <<<<<<<<<< <<<<<<<<<<\n\n\n");
        // statusBarManager.disable(StatusBarManager.DISABLE_NONE); // Disable status bar locking
        statusBarManager.disable(StatusBarManager.DISABLE_NONE);
        super.onDestroy();
    }

    /**
     * 切换显示内容，即具体测试项的布局
     */
    protected void showFragment(Fragment fragment) {
        getFragmentManager().beginTransaction()
                //.replace(R.id.fgmtLayout, fragment)
                .replace(android.R.id.content, fragment)
                .commitAllowingStateLoss();
    }

}