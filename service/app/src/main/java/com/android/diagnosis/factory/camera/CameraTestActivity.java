package com.android.diagnosis.factory.camera;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CameraMetadata;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Size;
import android.util.SparseIntArray;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import com.android.diagnosis.R;
import com.android.diagnosis.jsonrpc.MaintenanceModeImpl;
import com.android.diagnosis.utils.LogUtils;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class CameraTestActivity extends Activity implements TextureView.SurfaceTextureListener, ImageReader.OnImageAvailableListener {
    private static final SparseIntArray ORIENTATION = new SparseIntArray();

    static {

        ORIENTATION.append(Surface.ROTATION_0, 90);
        ORIENTATION.append(Surface.ROTATION_90, 0);
        ORIENTATION.append(Surface.ROTATION_180, 270);
        ORIENTATION.append(Surface.ROTATION_270, 180);
    }

    private AutoFitTextureView textureView;

    private CameraManager cameraManager;
    private String cameraId;    //一般：0主摄，即后摄；1前摄。音箱类一般只有一个摄像头，即为0。
    private Size previewSize, captureSize;
    private Handler cameraHandler;
    private CameraDevice cameraDevice;
    private ImageReader imageReader;
    private CaptureRequest.Builder captureRequestBuilder;
    private CameraCaptureSession cameraCaptureSession;
    private Bitmap bitmap;     //临时保存拍照结果

    private Button btnCapture;
    private TextView tvMsg;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.layout_camera);

        textureView = findViewById(R.id.textureView);
        btnCapture = findViewById(R.id.btnCapture);
        btnCapture.setVisibility(View.GONE);
        tvMsg = findViewById(R.id.tvMsg);

        cameraId = getIntent().getExtra("camera_id", "0").toString();

        cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        cameraHandler = new Handler(Looper.getMainLooper());

        tvMsg.setVisibility(View.GONE);
        if (textureView.isAvailable()) {
            startPreview();
        } else {
            textureView.setSurfaceTextureListener(this);
        }
    }


    @Override
    public void onResume() {
        super.onResume();
    }

    @Override
    public void onDestroy() {

        super.onDestroy();
        if (cameraCaptureSession != null) {
            cameraCaptureSession.close();
            cameraCaptureSession = null;
        }

        if (cameraDevice != null) {
            cameraDevice.close();
            cameraDevice = null;
        }

        if (imageReader != null) {
            imageReader.close();
            imageReader = null;
        }

        if (null != bitmap && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    /**
     * 统一处理各种异常
     */
    private void onError(Exception e) {
        Toast.makeText(this, "相机不可用\n" + e.getMessage(), Toast.LENGTH_SHORT).show();
        this.finish();
        Intent intent = new Intent(MaintenanceModeImpl.ACTION_CAMERA_TEST_COMPLETED);
        intent.putExtra("result", false);
        sendBroadcast(intent);
    }

    public void startCapture() {
        try {
            LogUtils.e("尝试拍照……");
            captureRequestBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START);
            cameraCaptureSession.capture(captureRequestBuilder.build(), captureCallback, cameraHandler);
        } catch (Exception e) {
            LogUtils.e("拍照异常……");
            onError(e);
        }
    }

    /**
     * SurfaceTexture 已准备好，可以使用了
     */
    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
        setupCamera(width, height);
        onSurfaceTextureSizeChanged(surface, width, height);
        openCamera();
    }

    /**
     * SurfaceTexture 大小变化了
     */
    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
        if (null == textureView || null == previewSize) {
            return;
        }

        //矩阵变换，修正部分情况下，预览角度异常问题
        final Matrix matrix = new Matrix();
        RectF viewRect = new RectF(0, 0, width, height);
        RectF bufferRect = new RectF(0, 0, previewSize.getHeight(), previewSize.getWidth());
        float centerX = viewRect.centerX();
        float centerY = viewRect.centerY();


        WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);

        int rotation = wm.getDefaultDisplay().getRotation();
        if (Surface.ROTATION_90 == rotation || Surface.ROTATION_270 == rotation) {
            bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY());
            matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL);
            float scale = Math.max(1.0f * height / previewSize.getHeight(), 1.0f * width / previewSize.getWidth());
            matrix.postScale(scale, scale, centerX, centerY);
            matrix.postRotate(90 * (rotation - 2), centerX, centerY);
        } else if (Surface.ROTATION_180 == rotation) {
            matrix.postRotate(180, centerX, centerY);
        }
        textureView.setTransform(matrix);
    }

    /**
     * SurfaceTexture 即将销毁
     */
    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
        return false;
    }

    /**
     * SurfaceTexture 通过 updateTexImage 发生了更新
     */
    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture surface) {
    }

    private void setupCamera(int width, int height) {
        try {
            final String[] ids = cameraManager.getCameraIdList();
            LogUtils.e("已挂载Camera模组：");
            if (null == ids || 0 == ids.length) {
                throw new IllegalAccessException("未检测到Camera模组，请检查硬件……");
            }
            LogUtils.e("尝试启动相机……");
            // 若知道CameraID，可直接使用 ID 访问。
            CameraCharacteristics characteristics = cameraManager.getCameraCharacteristics(cameraId);
            StreamConfigurationMap map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            previewSize = getOptimalSize(map.getOutputSizes(SurfaceTexture.class), width, height);
            captureSize = Collections.max(Arrays.asList(map.getOutputSizes(ImageFormat.JPEG)), new CompareSizeByArea());

            int orientation = getResources().getConfiguration().orientation;
            LogUtils.d("orientation = %s", orientation);
            if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
                textureView.setAspectRatio(previewSize.getWidth(), previewSize.getHeight());
            } else {
                textureView.setAspectRatio(previewSize.getHeight(), previewSize.getWidth());
            }

            imageReader = ImageReader.newInstance(captureSize.getWidth(), captureSize.getHeight(), ImageFormat.JPEG, 2);
            imageReader.setOnImageAvailableListener(this, cameraHandler);
        } catch (Exception e) {
            LogUtils.e("启动相机失败……");
            onError(e);
        }
    }

    /**
     * 获取最佳尺寸
     */
    private Size getOptimalSize(Size[] sizes, int width, int height) {
        List<Size> sizeList = new ArrayList<>();
        for (Size option : sizes) {
            if (width < height) {
                if (option.getWidth() > width && option.getHeight() > height) {
                    sizeList.add(option);
                }
            } else {
                if (option.getWidth() > height && option.getHeight() > width) {
                    sizeList.add(option);
                }
            }
        }

        if (sizeList.isEmpty()) {
            return sizes[0];
        }

        return Collections.min(sizeList, new Comparator<Size>() {
            @Override
            public int compare(Size lhs, Size rhs) {
                return Long.signum(lhs.getWidth() * lhs.getHeight() - rhs.getWidth() * rhs.getHeight());
            }
        });
    }

    /**
     * 打开相机
     */
    private void openCamera() {
        try {
            LogUtils.e("尝试打开相机……");
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                // 系统级APP，uid=system，可忽略此权限检查
                LogUtils.e("没有相机权限");
                return;
            }
            cameraManager.openCamera(cameraId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice camera) {
                    LogUtils.e("相机已打开");
                    cameraDevice = camera;
                    startPreview();
                }

                @Override
                public void onDisconnected(CameraDevice camera) {
                    LogUtils.e("相机已断开");
                    camera.close();
                    cameraDevice = null;
                }

                @Override
                public void onError(CameraDevice camera, int error) {
                    LogUtils.e("相机open异常，error=%s", error);
                    camera.close();
                    cameraDevice = null;
                }
            }, cameraHandler);
        } catch (Exception e) {
            LogUtils.e("打开相机异常：");
            onError(e);
        }
    }

    /**
     * 开始预览
     */
    private void startPreview() {
        SurfaceTexture surfaceTexture = textureView.getSurfaceTexture();
        surfaceTexture.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
        Surface previewSurface = new Surface(surfaceTexture);
        try {
            LogUtils.e("尝试开启预览……");
            btnCapture.setEnabled(true);
            captureRequestBuilder = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            captureRequestBuilder.addTarget(previewSurface);
            cameraDevice.createCaptureSession(Arrays.asList(previewSurface, imageReader.getSurface()), new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession session) {
                    LogUtils.e("预览已开启");
                    try {
                        cameraCaptureSession = session;
                        cameraCaptureSession.setRepeatingRequest(captureRequestBuilder.build(), null, cameraHandler);
                    } catch (CameraAccessException e) {
                        LogUtils.e("setRepeatingRequest失败：");
                        onError(e);
                    }
                    startCapture();
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession session) {
                    LogUtils.e("预览未开启");
                }
            }, cameraHandler);
        } catch (CameraAccessException e) {
            LogUtils.e("开启预览失败：");
            onError(e);
        }
    }


    /**
     * 拍照回调
     */
    private CameraCaptureSession.CaptureCallback captureCallback = new CameraCaptureSession.CaptureCallback() {
        @Override
        public void onCaptureCompleted(CameraCaptureSession session, CaptureRequest request, TotalCaptureResult result) {
            super.onCaptureCompleted(session, request, result);
            try {
                final CaptureRequest.Builder builder = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                builder.addTarget(imageReader.getSurface());
                builder.set(CaptureRequest.JPEG_ORIENTATION, 0);
                //曝光锁定，不打开的话生成照片全黑
                builder.set(CaptureRequest.CONTROL_AE_LOCK, true);
                cameraCaptureSession.stopRepeating();
                cameraCaptureSession.capture(builder.build(), new CameraCaptureSession.CaptureCallback() {
                    @Override
                    public void onCaptureCompleted(CameraCaptureSession session, CaptureRequest request, TotalCaptureResult result) {
                        super.onCaptureCompleted(session, request, result);

                    }
                }, null);
            } catch (CameraAccessException e) {
                LogUtils.e("拍照异常2：");
                onError(e);
            }
        }
    };

    /**
     * ImageReader 捕获到图像后将图像保存起来
     */
    @Override
    public void onImageAvailable(ImageReader reader) {
        final Image image = reader.acquireNextImage();

        ByteBuffer byteBuffer = image.getPlanes()[0].getBuffer();
        byte[] bytes = new byte[byteBuffer.remaining()];
        byteBuffer.get(bytes);
        bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);

        LogUtils.e("拍照成功");
        Intent intent = new Intent(MaintenanceModeImpl.ACTION_CAMERA_TEST_COMPLETED);
        intent.putExtra("result", true);
        sendBroadcast(intent);
        this.finish();
    }
}