package com.android.diagnosis.factory.abs;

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

import com.android.diagnosis.utils.LogUtils;


/**
 * 测试模式基础Activity。
 */
public abstract class AbsTestActivity extends Activity implements View.OnSystemUiVisibilityChangeListener, AbsFragment.Callback {


    /**
     * 全屏参数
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
     * 用于记录测试时间
     */
    private long testStartTime;

    private StatusBarManager statusBarManager;

    protected void configWindow(Window window) {
        window.getDecorView().setSystemUiVisibility(FULL_SCREEN_UI);
        window.getDecorView().setOnSystemUiVisibilityChangeListener(this); //监听是否全屏显示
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


        //startLockTask();    //固定屏幕，禁用导航按键
        //文件记录当前测试项结束时间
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
     * 监听到UI出现导航栏后，申请全屏
     */
    @Override
    public void onSystemUiVisibilityChange(int visibility) {
        LogUtils.w("visibility=%s, FULL_SCREEN_UI=%s", visibility, FULL_SCREEN_UI);
        if (visibility == 0) {  //0出现导航栏
            //此处未加延时，将会有导航栏被锁死出不来的假象
            getWindow().getDecorView().setSystemUiVisibility(FULL_SCREEN_UI);
        }
    }

    /**
     * 测试项基础框架已准备好，可以加载自定义的测试项列表，开始测试流程
     */
    protected abstract void onTestReady();

    @Override
    protected void onDestroy() {

        //文件记录当前测试项结束时间
        long delay = System.currentTimeMillis() - testStartTime;
        LogUtils.e("测试结束！总用时：%sms", delay);
        LogUtils.e("<<<<<<<<<< <<<<<<<<<< <<<<<<<<<< <<<<<<<<<<\n\n\n");
        //stopLockTask(); //取消屏幕固定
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