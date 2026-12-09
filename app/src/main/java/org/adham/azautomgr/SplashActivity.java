package org.adham.azautomgr;

import android.app.Activity;
import android.content.Intent;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.VideoView;

public final class SplashActivity extends Activity {
    // Extra safety net in case the prepared callback never fires.
    private static final long FALLBACK_MS = 6000;

    private final Handler handler = new Handler(Looper.getMainLooper());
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

        VideoView video = new VideoView(this);
        video.setBackgroundColor(0xFF0B0F17);
        root.addView(video, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        final Runnable fallback = this::openManager;
        handler.postDelayed(fallback, FALLBACK_MS);

        video.setOnPreparedListener(mp -> {
            mp.setVolume(0f, 0f);
            mp.setLooping(false);
            video.start();
        });
        video.setOnCompletionListener(mp -> {
            handler.removeCallbacks(fallback);
            openManager();
        });
        video.setOnErrorListener((mp, what, extra) -> {
            handler.removeCallbacks(fallback);
            openManager();
            return true;
        });
        video.setVideoURI(Uri.parse("android.resource://" + getPackageName() + "/" + R.raw.splash));
    }

    private void openManager() {
        if (launchedManager) {
            return;
        }
        launchedManager = true;
        startActivity(new Intent(this, ManagerActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    @Override
    public void onBackPressed() {
        openManager();
    }
}
