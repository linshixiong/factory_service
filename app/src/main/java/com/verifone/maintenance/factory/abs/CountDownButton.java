package com.verifone.maintenance.factory.abs;

import android.content.Context;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.os.CountDownTimer;
import android.util.AttributeSet;
import android.widget.Button;

/**
 * Countdown button that automatically triggers click events
 * Can also be manually clicked to trigger
 */
public class CountDownButton extends Button {

    private final String text;      // Default text
    private final String textOn;    // Countdown text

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
        // Use ToggleButton attributes to set text information
        TypedArray array = theme.obtainStyledAttributes(attrs, com.android.internal.R.styleable.ToggleButton, defStyleAttr, defStyleRes);
        textOn = array.getText(com.android.internal.R.styleable.ToggleButton_textOn).toString();
        array.recycle();
    }

    @Override
    public boolean performClick() {
        // If not null, countdown has started. When user clicks manually, should cancel countdown first, then trigger click event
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
                // Countdown finished, set timer to null, restore text, trigger click event
                timer = null;
                setText(text);
                performClick();
            }
        };
        timer.start();  // Don't forget to start the countdown
    }

    /**
     * Stop countdown
     */
    public void cancelCountDown() {
        if (null != timer) {
            timer.cancel();
            timer = null;
        }
    }
}
