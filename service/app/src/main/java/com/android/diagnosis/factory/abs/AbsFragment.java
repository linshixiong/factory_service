/*
 * Copyright (c) 2019. All Rights Reserved.
 * 最后修改：2019-08-13 11:04
 * 作者昵称：Shawn.XiaFei
 * 办公邮箱：shawn.xia@emdoor.com
 * 个人邮箱：Shawn.XiaFei@foxmail.com
 * 个人博客：https://www.jianshu.com/u/22310adb59a8
 * 任职单位：深圳市亿道控股有限公司
 * Copyright (c) Emdoor-Group.
 */

package com.android.diagnosis.factory.abs;

import static com.android.diagnosis.factory.abs.AbsTestActivity.FULL_SCREEN_UI;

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

import com.android.diagnosis.R;
import com.android.diagnosis.utils.LogUtils;

/**
 * 具体测试界面的基础框架类
 */
public abstract class AbsFragment extends Fragment {

    public interface Callback {

        void onDone(final String key, final boolean passed, final String message);

        void onMessage(final String key, final String message);
    }


    /**
     * 回调对象，在 Activity 中注册
     */
    private Callback callback = null;

    private TextView toolbar;
    private CountDownButton btnFail, btnPass;

    //确认测试结果的对话框，某些情况下对话框更合适，比如全屏状态下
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
     * Activity 中调用，注入实例对象，用于接收 Fragment 的回调。
     */
    public final void setCallback(Callback callback) {
        this.callback = callback;
    }

    /**
     * 填充基础布局。
     * 不允许子类重写，避免丢失基础布局。
     */
    @Override
    public final View onCreateView(LayoutInflater inflater, ViewGroup root, Bundle savedInstanceState) {
        //return super.onCreateView(inflater, container, savedInstanceState);
        View view = inflater.inflate(R.layout.fgmt_abs, root, false); //这里是 false，不能附到 root。
        toolbar = view.findViewById(R.id.toolbar);
        btnFail = view.findViewById(R.id.btnFail);
        btnPass = view.findViewById(R.id.btnPass);

        inflateChildView(inflater, (ViewGroup) view.findViewById(R.id.container));

        int timeout = 30;

        if (timeout > 0) {
            Toast.makeText(getContext(), String.format("请在 %d 秒内完成操作", timeout), Toast.LENGTH_SHORT).show();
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
     * 给子类去填充自己的布局。
     * <br/>使用示例：inflater.inflate(R.layout.fgmt_bluetooth, container, true)
     * 这样子类的布局就能附到基类框架上。
     */
    protected abstract void inflateChildView(LayoutInflater inflater, ViewGroup container);

    /**
     * 控件绑定，设置监听。
     * 不允许子类重载，避免基础布局事件丢失。
     */
    @Override
    public final void onViewCreated(View view, Bundle savedInstanceState) {
        //文件记录当前测试项结束时间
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
     * 提供给子类去处理控件绑定，事件监听等。
     */
    protected abstract void onChildViewCreated(View view, Bundle savedInstanceState);

    /**
     * 销毁 Fragment 的布局时，主动将确认框dismiss掉。
     */
    @Override
    public void onDestroyView() {
        super.onDestroyView();
        //主动释放可能存在的倒计时，避免一个按钮在倒计时（后台），实际手动点了另一个按钮，导致异常情况。
        btnFail.cancelCountDown();
        btnPass.cancelCountDown();
        dismissConfirmDialog();
        if (mTimeoutHandler != null) {
            mTimeoutHandler.removeCallbacks(timeoutRunnable);
        }
    }

    /**
     * 标记当前测试项是否已经触发过回调，避免两个按钮同时快速点击时，两个回调都被触发
     */
    private boolean notified = false;

    public void notifyCallback(boolean pass) {
        notifyCallback(pass, null);
    }


    /**
     * 回调测试结果
     */
    private void notifyCallback(boolean pass, String message) {
        if (notified) {
            return;
        }
        notified = true;

        //文件记录当前测试项结束时间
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
     * 处理测试结果回调。
     * <br/>子类如需要给 Activity 传递更多信息，可重载此方法实现。
     * <br/>在 Kotlin 中 protected 修饰的方法，子类无法重载；如需要重载，可加上 open 修饰，或者改用 public。
     */
    protected void handleCallback(Callback callback, boolean pass, String message) {
        // 显示提示信息
        callback.onDone(key, pass, message);
    }

    protected final void performClick(boolean pass, String message) {
        notifyCallback(pass, message);
    }

    protected final void performClick(boolean pass) {
        notifyCallback(pass, null);
    }


    /**
     * 触发测试失败
     */
    protected final void performFailClick(String message) {
        notifyCallback(false, message);
    }

    /**
     * 触发测试成功
     */
    protected final void performPassClick(String message) {
        notifyCallback(true, message);
    }


    /**
     * 触发测试失败
     */
    protected final void performFailClick() {
        notifyCallback(false, null);
    }

    /**
     * 触发测试成功
     */
    protected final void performPassClick() {
        notifyCallback(true, null);
    }

    /**
     * 倒计时结束自动触发按钮点击事件
     */
    protected final void autoPerformClick(boolean pass, long delay) {
        LogUtils.e("自动判断=%s，%ss后退出……", pass, delay / 1000);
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
     * 控制基类按钮的显示（某些测试项可能需要全屏，如 TP）
     */
    protected void setButtonVisible(final boolean fail, final boolean pass) {
        //调用者在UI线程，直接操作UI
        if (Looper.getMainLooper().isCurrentThread()) {
            btnFail.setVisibility(fail ? View.VISIBLE : View.GONE);
            btnPass.setVisibility(pass ? View.VISIBLE : View.GONE);
            return;
        }

        //调用者不在UI线程，切换到UI线程操作
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                btnFail.setVisibility(fail ? View.VISIBLE : View.GONE);
                btnPass.setVisibility(pass ? View.VISIBLE : View.GONE);
            }
        });
    }

    /**
     * 设置按钮使能状态
     */
    protected void setButtonEnabled(final boolean fail, final boolean pass) {
        //调用者在UI线程，直接操作UI
        if (Looper.getMainLooper().isCurrentThread()) {
            btnFail.setEnabled(fail);
            btnPass.setEnabled(pass);
            return;
        }

        //调用者不在UI线程，切换到UI线程操作
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                btnFail.setEnabled(fail);
                btnPass.setEnabled(pass);
            }
        });
    }

    /**
     * 设置按钮是否可点击
     */
    protected void setButtonClickable(final boolean fail, final boolean pass) {
        //调用者在UI线程，直接操作UI
        if (Looper.getMainLooper().isCurrentThread()) {
            btnFail.setClickable(fail);
            btnPass.setClickable(pass);
            return;
        }

        //调用者不在UI线程，切换到UI线程操作
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                btnFail.setClickable(fail);
                btnPass.setClickable(pass);
            }
        });
    }

    /**
     * 获取系统服务。
     * 封装的 Activity 的方法。
     */
    @TargetApi(Build.VERSION_CODES.M)
    protected <T> T getSystemService(Class<T> clazz) {
        return getActivity().getSystemService(clazz);
    }

    /**
     * 获取系统服务。
     * 封装的 Activity 的方法。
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
     * 获取 ContentResolver
     */
    protected ContentResolver getContentResolver() {
        return getActivity().getContentResolver();
    }

    /**
     * 注册广播接收器
     */
    protected void registerReceiver(BroadcastReceiver receiver, IntentFilter filter) {
        getActivity().registerReceiver(receiver, filter);
    }

    /**
     * 注销广播接收器
     */
    protected void unregisterReceiver(BroadcastReceiver receiver) {
        getActivity().unregisterReceiver(receiver);
    }

    /**
     * 注册广播接收器，监听多个广播
     */
    protected void registerReceiver(BroadcastReceiver receiver, String... actions) {
        if (null == actions || actions.length == 0) {
            throw new IllegalArgumentException("没有发现 Action 信息");
        }
        IntentFilter filter = new IntentFilter();
        for (String a : actions) {
            filter.addAction(a);
        }
        getActivity().registerReceiver(receiver, filter);
    }

    /**
     * 在 UI 线程运行 action。
     * 子类如有子线程，需要通知 UI 刷新，可调用次方法。
     */
    protected void runOnUiThread(Runnable action) {
        getActivity().runOnUiThread(action);
    }

    /**
     * 控制当前界面是否全屏显示
     */
    protected void setFullscreen(boolean enable) {
        if (null != confirmDialog) {
            // 如果确认框已经构建，则重新设置Window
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
     * 检查权限
     */
    protected int checkSelfPermission(String permission) {
        return getActivity().checkSelfPermission(permission);
    }

    /**
     * 替代 findViewById，供子类使用。
     * <br/>在当前类{@link #onCreateView(LayoutInflater, ViewGroup, Bundle)}不可使用。
     */
    protected <T extends View> T $(int id) {
        return getView().findViewById(id);
    }

    /**
     * 获取 Activity 的 WindowManager
     */
    protected WindowManager getWindowManager() {
        return getActivity().getWindowManager();
    }

    /**
     * 获取默认 Display
     */
    protected Display getDefaultDisplay() {
        return getWindowManager().getDefaultDisplay();
    }


    /**
     * 点击对话框中的“重试”按钮后执行
     */
    protected void onPerformDialogRetry() {
    }

    /**
     * 关闭确认对话框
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
