package org.adham.azautomgr;

import android.app.Activity;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;

public final class SplashActivity extends Activity {
    // Extra safety net in case the player never reports completion.
    private static final long FALLBACK_MS = 6500;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private TextureView textureView;
    private int videoWidth;
    private int videoHeight;
    private boolean launchedManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(0xFF0B0F17);
        getWindow().setNavigationBarColor(0xFF0B0F17);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B0F17);
        root.setOnClickListener(v -> openManager());
        setContentView(root);

        textureView = new TextureView(this);
        root.addView(textureView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
                startPlayback(new Surface(surface));
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
                applyCenterCrop();
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture surface) {
            }
        });

        handler.postDelayed(this::openManager, FALLBACK_MS);
    }

    private void startPlayback(Surface surface) {
        try {
            AssetFileDescriptor afd = getResources().openRawResourceFd(R.raw.splash);
            player = new MediaPlayer();
            player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            player.setSurface(surface);
            player.setVolume(0f, 0f);
            player.setOnPreparedListener(mp -> mp.start());
            player.setOnCompletionListener(mp -> openManager());
            player.setOnErrorListener((mp, what, extra) -> {
                openManager();
                return true;
            });
            player.setOnVideoSizeChangedListener((mp, width, height) -> {
                videoWidth = width;
                videoHeight = height;
                applyCenterCrop();
            });
            player.prepareAsync();
        } catch (Exception e) {
            openManager();
        }
    }

    private void applyCenterCrop() {
        if (videoWidth == 0 || videoHeight == 0
                || textureView.getWidth() == 0 || textureView.getHeight() == 0) {
            return;
        }
        // TextureView first stretches the frame across the whole view; the matrix
        // then corrects it back to a uniform scale that fills the screen.
        float viewWidth = textureView.getWidth();
        float viewHeight = textureView.getHeight();
        float scale = Math.max(viewWidth / videoWidth, viewHeight / videoHeight);
        float fx = videoWidth * scale / viewWidth;
        float fy = videoHeight * scale / viewHeight;
        float dx = (viewWidth - videoWidth * scale) / 2f;
        float dy = (viewHeight - videoHeight * scale) / 2f;
        Matrix matrix = new Matrix();
        matrix.setScale(fx, fy);
        matrix.postTranslate(dx, dy);
        textureView.setTransform(matrix);
    }

    private void openManager() {
        if (launchedManager) {
            return;
        }
        launchedManager = true;
        releasePlayer();
        startActivity(new Intent(this, ManagerActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    private void releasePlayer() {
        if (player != null) {
            try {
                player.release();
            } catch (Exception ignored) {
            }
            player = null;
        }
    }

    @Override
    protected void onDestroy() {
        releasePlayer();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        openManager();
    }
}
