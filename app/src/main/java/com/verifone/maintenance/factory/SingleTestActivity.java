package com.verifone.maintenance.factory;

import android.app.Activity;
import android.app.Fragment;
import android.content.Intent;
import android.hardware.camera2.CameraManager;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import com.verifone.maintenance.R;
import com.verifone.maintenance.factory.abs.AbsFragment;


public class SingleTestActivity extends Activity implements AbsFragment.Callback {

    private static final String TAG = "SingleTestActivity";
    private AbsFragment fragment;
    private boolean isTestRunning;
    public static final String ACTION_CLOSE_TEST_ACTIVITY = "emdoor.test.factory.action.ACTION_CLOSE_TEST_ACTIVITY";
    private Class<? extends AbsFragment> cls;
    public static final String ACTION_TEST_ITEM_DONE = "emdoor.test.factory.action.ACTION_TEST_ITEM_DONE";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_single);

        findViewById(R.id.btn_exit).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        String action = getIntent().getStringExtra("action");
        if (action != null) {
            if ("close".equals(action)) {
                this.finish();
            }
        }
        String key = getIntent().getStringExtra("key");
        key = "WifiAuto";
        if (key != null) {
            startTest(key);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
    }

    @Override
    protected void onStop() {
        super.onStop();
    }

    private void updateUIStatus() {
        if (isTestRunning) {
            findViewById(R.id.btn_exit).setVisibility(View.GONE);
            findViewById(R.id.btnPass).setVisibility(View.VISIBLE);
            findViewById(R.id.btnFail).setVisibility(View.VISIBLE);
            findViewById(R.id.single_test_defalut).setVisibility(View.GONE);
        } else {
            findViewById(R.id.btn_exit).setVisibility(View.VISIBLE);
            findViewById(R.id.btnPass).setVisibility(View.GONE);
            findViewById(R.id.btnFail).setVisibility(View.GONE);
            findViewById(R.id.single_test_defalut).setVisibility(View.VISIBLE);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);

        String key = intent.getStringExtra("key");

        if (key != null) {
            startTest(key);
        }

        String action = intent.getStringExtra("action");
        if (action != null) {
            if ("close".equals(action)) {
                this.finish();
            }
        }
    }

    public void startTest(String key) {
        fragment = getFragmentClass(key);
        if (fragment != null) {

            fragment.setCallback(this);
            ((TextView) findViewById(R.id.toolbar)).setText(fragment.getTitle());

            showFragment(fragment);
        } else {
            Toast.makeText(this, "Invalid test item name", Toast.LENGTH_SHORT).show();
        }
    }

    public AbsFragment getFragmentClass(String key) {
        String packageName = this.getClass().getPackageName();

        String name = String.format("%s.testcase.%sFgmt", packageName, key);
        Log.d(TAG, "getFragmentClass " + name);

        try {
            Class<?> aClass = Class.forName(name);
            // Use getDeclaredConstructor() instead of deprecated newInstance()
            return (AbsFragment) aClass.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            Log.e(TAG, "Failed to instantiate fragment class: " + name, e);
            return null;
        }
    }


    protected void showFragment(Fragment fragment) {
        getFragmentManager().beginTransaction()
                //.replace(R.id.fgmtLayout, fragment)
                .replace(android.R.id.content, fragment)
                .commitAllowingStateLoss();
        findViewById(R.id.single_test_defalut).setVisibility(View.GONE);
        isTestRunning = true;
        updateUIStatus();
    }


    @Override
    protected void onDestroy() {
        super.onDestroy();
    }


    @Override
    protected void onResume() {
        super.onResume();
    }


    @Override
    public void onDone(String key, boolean passed, String message) {
        isTestRunning = false;

        Intent intent = new Intent(ACTION_TEST_ITEM_DONE);
        intent.putExtra("key", key);
        intent.putExtra("pass", passed);
        /*
        Object response = optFrom.getTestDataList().get("response");
        if (response != null) {
            Log.d(TAG, "response is " + response.toString());
            intent.putExtra("response", response.toString());
            sendBroadcast(intent);
        } else {
            Log.d(TAG, "response is null");
        }*/

        getFragmentManager().beginTransaction().remove(fragment).commit();

        this.finish();
    }

    @Override
    public void onMessage(String key, String message) {
        // Called when test fragment sends a message
        // Override in subclass to handle custom messages
    }
}
