package com.android.diagnosis.factory.abs;

import android.content.Context;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.os.CountDownTimer;
import android.util.AttributeSet;
import android.widget.Button;

/**
 * 倒计时自动触发点击事件，同时也可以手动点击触发
 */
public class CountDownButton extends Button {

    private String text;      //默认文本
    private String textOn;    //计时文本

    private CountDownTimer timer;

    public CountDownButton(Context context) {
        this(context, null);
    }

    public CountDownButton(Context context, AttributeSet attrs) {
        this(context, attrs, com.android.internal.R.attr.buttonStyle);
    }

    public CountDownButton(Context context, AttributeSet attrs, int defStyleAttr) {
        this(context, attrs, defStyleAttr, 0);
    }

    public CountDownButton(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
        text = getText().toString();

        Resources.Theme theme = getContext().getTheme();
        //借用ToggleButton的属性设置文本信息
        TypedArray array = theme.obtainStyledAttributes(attrs, com.android.internal.R.styleable.ToggleButton, defStyleAttr, defStyleRes);
        textOn = array.getText(com.android.internal.R.styleable.ToggleButton_textOn).toString();
        array.recycle();
    }

    @Override
    public boolean performClick() {
        //如果不为null，说明已经开始倒计时，测试用户手动点击时，应该先停止计时，然后触发点击事件
        cancelCountDown();
        return super.performClick();
    }

    /**
     * 开始倒计时，倒计时结束自动触发点击事件
     */
    public void startCountDown(long delay) {
        if (null != timer) {
            return;
        }
        timer = new CountDownTimer(delay, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                setText(String.format(textOn, millisUntilFinished / 1000 + 1));
            }

            @Override
            public void onFinish() {
                //计时结束，timer置null，还原文本信息，触发点击事件
                timer = null;
                setText(text);
                performClick();
            }
        };
        timer.start();  //别忘了开始计时
    }

    /**
     * 停止计时
     */
    public void cancelCountDown() {
        if (null != timer) {
            timer.cancel();
            timer = null;
        }
    }
}
