package com.example.captureviewer;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.usb.UsbDevice;
import android.os.Bundle;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.herohan.uvcapp.CameraHelper;
import com.herohan.uvcapp.ICameraHelper;
import com.serenegiant.usb.Size;
import com.serenegiant.widget.AspectRatioSurfaceView;

import java.util.Collections;
import java.util.List;

/** يعرض فيديو بطاقة الالتقاط بملء الشاشة، ولا شيء غير ذلك. */
public class MainActivity extends Activity {

    private static final int REQUEST_CAMERA = 1;
    private static final int TYPE_MJPEG = 7;

    private ICameraHelper helper;
    private AspectRatioSurfaceView preview;
    private TextView message;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        preview = new AspectRatioSurfaceView(this);
        preview.setAspectRatio(16, 9);
        root.addView(preview, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        message = new TextView(this);
        message.setTextColor(Color.WHITE);
        message.setTextSize(18);
        message.setText("وصّل بطاقة التقاط الفيديو");
        root.addView(message, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        setContentView(root);

        preview.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override
            public void surfaceCreated(SurfaceHolder holder) {
                if (helper != null) helper.addSurface(holder.getSurface(), false);
            }

            @Override
            public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            }

            @Override
            public void surfaceDestroyed(SurfaceHolder holder) {
                if (helper != null) helper.removeSurface(holder.getSurface());
            }
        });

        // أندرويد يشترط إذن الكاميرا للوصول إلى أجهزة الفيديو عبر USB
        if (!hasCameraPermission()) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        startHelper();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (helper != null) {
            helper.release();
            helper = null;
        }
        message.setVisibility(View.VISIBLE);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (hasCameraPermission()) {
            startHelper();
        } else {
            message.setText("لازم تسمح بإذن الكاميرا من إعدادات التطبيق");
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    private boolean hasCameraPermission() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    private void startHelper() {
        if (helper == null && hasCameraPermission()) {
            message.setText("وصّل بطاقة التقاط الفيديو");
            helper = new CameraHelper();
            helper.setStateCallback(callback);
        }
    }

    /** أعلى دقة حتى 1080p، مع تفضيل MJPEG لأنه أسلس على USB. */
    private static Size bestSize(List<Size> sizes) {
        if (sizes == null) return null;
        Size best = null;
        long bestScore = -1;
        for (Size s : sizes) {
            if (s.width > 1920 || s.height > 1080) continue;
            long score = (s.type == TYPE_MJPEG ? 1_000_000_000_000L : 0)
                    + (long) s.width * s.height * 1000 + maxFps(s);
            if (score > bestScore) {
                best = s;
                bestScore = score;
            }
        }
        return best;
    }

    private static int maxFps(Size s) {
        return s.fpsList == null || s.fpsList.isEmpty() ? s.fps : Collections.max(s.fpsList);
    }

    private final ICameraHelper.StateCallback callback = new ICameraHelper.StateCallback() {
        @Override
        public void onAttach(UsbDevice device) {
            if (helper != null) helper.selectDevice(device);
        }

        @Override
        public void onDeviceOpen(UsbDevice device, boolean isFirstOpen) {
            if (helper != null) helper.openCamera();
        }

        @Override
        public void onCameraOpen(UsbDevice device) {
            if (helper == null) return;
            Size size = bestSize(helper.getSupportedSizeList());
            if (size != null) {
                helper.setPreviewSize(new Size(size.type, size.width, size.height,
                        maxFps(size), size.fpsList));
                preview.setAspectRatio(size.width, size.height);
            }
            helper.startPreview();
            helper.addSurface(preview.getHolder().getSurface(), false);
            message.setVisibility(View.GONE);
        }

        @Override
        public void onCameraClose(UsbDevice device) {
            if (helper != null) helper.removeSurface(preview.getHolder().getSurface());
            message.setVisibility(View.VISIBLE);
        }

        @Override
        public void onDeviceClose(UsbDevice device) {
        }

        @Override
        public void onDetach(UsbDevice device) {
            message.setVisibility(View.VISIBLE);
        }

        @Override
        public void onCancel(UsbDevice device) {
            message.setText("لازم توافق على إذن USB. افصل البطاقة ووصّلها من جديد");
        }
    };
}
