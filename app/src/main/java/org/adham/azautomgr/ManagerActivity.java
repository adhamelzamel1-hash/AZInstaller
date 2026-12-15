package org.adham.azautomgr;

import android.app.Activity;
import android.app.AlertDialog;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

public final class ManagerActivity extends Activity {
    private static final int SHIZUKU_PERMISSION_REQUEST = 7021;
    private static final int NOTES_LIMIT = 240;

    private final List<AppCard> cards = new ArrayList<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler pollHandler = new Handler(Looper.getMainLooper());
    private Button checkAllButton;
    private boolean checkingAll;
    private boolean polling;
    private boolean awaitingRepair;
    private AppCard awaitingShizukuCard;
    private final Shizuku.OnRequestPermissionResultListener permissionResultListener =
            (requestCode, grantResult) -> runOnUiThread(
                    () -> onShizukuPermissionResult(requestCode, grantResult));

    private final class AppCard {
        final AppSpec spec;
        final TextView state;
        final TextView notes;
        final TextView source;
        final TextView pending;
        final ProgressBar progress;
        final Button installButton;
        final Button shizukuButton;
        final Button repairButton;
        GitHubUpdater.Release release;
        File pendingInstall;
        boolean checking;
        boolean busy;
        boolean repairBusy;
        boolean refreshAfterInstaller;
        boolean awaitingInstall;
        long installedCode;
        String installedName;

        AppCard(AppSpec spec, TextView state, TextView notes, TextView source,
                TextView pending, ProgressBar progress, Button installButton,
                Button shizukuButton, Button repairButton) {
            this.spec = spec;
            this.state = state;
            this.notes = notes;
            this.source = source;
            this.pending = pending;
            this.progress = progress;
            this.installButton = installButton;
            this.shizukuButton = shizukuButton;
            this.repairButton = repairButton;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.manager_background));
        scroll.setFillViewport(true);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(20);
        content.setPadding(padding, padding, padding, dp(28));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = text(getString(R.string.manager_title), 28, true);
        content.addView(title, fullWidth());
        TextView subtitle = text(getString(R.string.manager_subtitle), 15, false);
        subtitle.setTextColor(getColor(R.color.manager_muted));
        subtitle.setPadding(0, dp(8), 0, dp(16));
        content.addView(subtitle, fullWidth());

        checkAllButton = button(getString(R.string.manager_check_all), false);
        checkAllButton.setOnClickListener(view -> checkAll());
        content.addView(checkAllButton, fullWidth());

        for (AppSpec spec : Catalog.apps()) {
            content.addView(buildCard(spec), fullWidth());
        }

        TextView trustNote = text(getString(R.string.manager_modes_note), 13, false);
        trustNote.setTextColor(getColor(R.color.manager_muted));
        trustNote.setPadding(0, dp(18), 0, 0);
        content.addView(trustNote, fullWidth());

        setContentView(scroll);
        Shizuku.addRequestPermissionResultListener(permissionResultListener);
        requestNotificationPermission();
        checkAll();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7022);
        }
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionResultListener);
        pollHandler.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        polling = false;
        pollHandler.removeCallbacksAndMessages(null);
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        for (AppCard card : cards) {
            if (card.pendingInstall != null && GitHubUpdater.canInstall(this)) {
                installDownloadedApk(card);
            } else if (card.refreshAfterInstaller) {
                card.refreshAfterInstaller = false;
                InstallerApp.requestImmediateCheck(this);
                checkCard(card, null);
            } else {
                updateSource(card);
            }
        }
        startPolling();
    }

    private View buildCard(AppSpec spec) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xFFFFFFFF);
        background.setCornerRadius(dp(18));
        background.setStroke(dp(1), 0xFFE2E7F0);
        card.setBackground(background);
        LinearLayout.LayoutParams cardParams = fullWidth();
        cardParams.topMargin = dp(12);
        card.setLayoutParams(cardParams);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);

        ImageView icon = new ImageView(this);
        icon.setImageResource(spec.iconRes);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable iconTile = new GradientDrawable();
        iconTile.setColor(0xFFF2F4F8);
        iconTile.setCornerRadius(dp(14));
        icon.setBackground(iconTile);
        icon.setClipToOutline(true);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(56), dp(56));
        header.addView(icon, iconParams);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(14), 0, 0, 0);
        TextView name = text(spec.displayName, 19, true);
        titles.addView(name, fullWidth());
        TextView summary = text(spec.summary, 13, false);
        summary.setTextColor(getColor(R.color.manager_muted));
        summary.setPadding(0, dp(2), 0, 0);
        titles.addView(summary, fullWidth());
        header.addView(titles, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(header, fullWidth());

        TextView state = text(getString(R.string.manager_checking), 14, false);
        state.setPadding(0, dp(12), 0, 0);
        card.addView(state, fullWidth());

        TextView notes = text("", 13, false);
        notes.setTextColor(getColor(R.color.manager_muted));
        notes.setPadding(0, dp(6), 0, 0);
        notes.setVisibility(View.GONE);
        card.addView(notes, fullWidth());

        TextView source = text("", 13, false);
        source.setTextColor(getColor(R.color.manager_muted));
        source.setPadding(0, dp(6), 0, 0);
        source.setVisibility(View.GONE);
        card.addView(source, fullWidth());

        TextView pending = text("", 13, false);
        pending.setTextColor(getColor(R.color.manager_primary));
        pending.setPadding(0, dp(6), 0, 0);
        pending.setVisibility(View.GONE);
        card.addView(pending, fullWidth());

        ProgressBar progress = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams = fullWidth();
        progressParams.topMargin = dp(10);
        card.addView(progress, progressParams);

        Button installButton = button(getString(R.string.manager_install), true);
        installButton.setVisibility(View.GONE);
        LinearLayout.LayoutParams installParams = fullWidth();
        installParams.topMargin = dp(12);
        card.addView(installButton, installParams);

        Button shizukuButton = button(getString(R.string.manager_install_shizuku), false);
        shizukuButton.setVisibility(View.GONE);
        LinearLayout.LayoutParams shizukuParams = fullWidth();
        shizukuParams.topMargin = dp(8);
        card.addView(shizukuButton, shizukuParams);

        Button repairButton = button(getString(R.string.manager_repair), false);
        repairButton.setVisibility(View.GONE);
        LinearLayout.LayoutParams repairParams = fullWidth();
        repairParams.topMargin = dp(8);
        card.addView(repairButton, repairParams);

        AppCard model = new AppCard(spec, state, notes, source, pending, progress,
                installButton, shizukuButton, repairButton);
        installButton.setOnClickListener(view -> downloadAndInstall(model, false));
        shizukuButton.setOnClickListener(view -> confirmShizukuInstall(model));
        repairButton.setOnClickListener(view -> confirmRepair(model));
        cards.add(model);
        return card;
    }

    private void checkAll() {
        if (checkingAll) {
            return;
        }
        checkingAll = true;
        checkAllButton.setEnabled(false);
        final int[] remaining = {cards.size()};
        Runnable done = () -> {
            remaining[0] -= 1;
            if (remaining[0] <= 0) {
                checkingAll = false;
                checkAllButton.setEnabled(true);
            }
        };
        for (AppCard card : cards) {
            checkCard(card, done);
        }
    }

    private void checkCard(AppCard card, Runnable done) {
        if (card.checking || card.busy) {
            if (done != null) {
                done.run();
            }
            return;
        }
        card.checking = true;
        card.state.setText(R.string.manager_checking);
        card.installButton.setVisibility(View.GONE);
        card.shizukuButton.setVisibility(View.GONE);
        card.notes.setVisibility(View.GONE);
        GitHubUpdater.check(this, card.spec, (latest, error) -> {
            card.checking = false;
            if (isDestroyed()) {
                return;
            }
            if (done != null) {
                done.run();
            }
            if (error != null) {
                card.release = null;
                card.state.setText(getString(R.string.manager_check_failed, error));
                updateSource(card);
                return;
            }
            card.release = latest;
            card.installedCode = GitHubUpdater.installedVersionCode(this, card.spec);
            card.installedName = GitHubUpdater.installedVersionName(this, card.spec);
            updateSource(card);
            boolean actionable = card.installedCode == 0
                    || latest.versionCode > card.installedCode;
            if (card.installedCode == 0) {
                card.state.setText(getString(R.string.manager_not_installed,
                        latest.versionName));
                card.installButton.setText(R.string.manager_install);
            } else if (actionable) {
                card.state.setText(getString(R.string.manager_update_available,
                        card.installedName, latest.versionName));
                card.installButton.setText(R.string.manager_update);
            } else {
                card.state.setText(getString(R.string.manager_up_to_date,
                        card.installedName));
            }
            if (actionable) {
                card.installButton.setVisibility(View.VISIBLE);
                card.installButton.setEnabled(true);
                card.shizukuButton.setVisibility(Shizuku.pingBinder()
                        && !Shizuku.isPreV11() ? View.VISIBLE : View.GONE);
                card.shizukuButton.setEnabled(true);
                if (!latest.notes.isEmpty()) {
                    card.notes.setText(trimNotes(latest.notes));
                    card.notes.setVisibility(View.VISIBLE);
                }
            }
        });
    }

    private String trimNotes(String notes) {
        String compact = notes.replaceAll("\\s+", " ").trim();
        return compact.length() <= NOTES_LIMIT
                ? compact
                : compact.substring(0, NOTES_LIMIT).trim() + "…";
    }

    private void downloadAndInstall(AppCard card, boolean useShizuku) {
        if (card.release == null || card.busy) {
            return;
        }
        card.busy = true;
        card.installButton.setEnabled(false);
        card.shizukuButton.setEnabled(false);
        card.progress.setIndeterminate(false);
        card.progress.setVisibility(View.VISIBLE);
        card.progress.setProgress(0);
        card.state.setText(getString(R.string.manager_download_start,
                card.release.versionName));
        GitHubUpdater.download(this, card.spec, card.release,
                new GitHubUpdater.DownloadCallback() {
                    @Override
                    public void onProgress(int percent) {
                        if (isDestroyed() || !card.busy) {
                            return;
                        }
                        card.progress.setProgress(Math.max(0, Math.min(100, percent)));
                        if (percent >= 0) {
                            card.state.setText(getString(R.string.manager_downloading,
                                    percent));
                        }
                    }

                    @Override
                    public void onComplete(File apk, String error) {
                        if (isDestroyed()) {
                            return;
                        }
                        card.busy = false;
                        card.progress.setVisibility(View.GONE);
                        card.installButton.setEnabled(true);
                        card.shizukuButton.setEnabled(true);
                        if (error != null) {
                            card.state.setText(getString(
                                    R.string.manager_download_failed, error));
                            return;
                        }
                        card.pendingInstall = apk;
                        if (useShizuku) {
                            installWithShizuku(card, apk);
                        } else {
                            installDownloadedApk(card);
                        }
                    }
                });
    }

    private void confirmShizukuInstall(AppCard card) {
        if (card.release == null || card.busy) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.manager_shizuku_title)
                .setMessage(getString(R.string.manager_shizuku_confirmation,
                        card.spec.displayName))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.manager_shizuku_continue,
                        (dialog, which) -> requestShizukuPermission(card))
                .show();
    }

    private void requestShizukuPermission(AppCard card) {
        awaitingRepair = false;
        if (!Shizuku.pingBinder()) {
            showShizukuSetup(card);
            return;
        }
        try {
            if (Shizuku.isPreV11()) {
                card.state.setText(R.string.manager_shizuku_unsupported);
                return;
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                downloadAndInstall(card, true);
                return;
            }
            awaitingShizukuCard = card;
            card.state.setText(R.string.manager_shizuku_permission_request);
            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST);
        } catch (IllegalStateException unavailable) {
            awaitingShizukuCard = null;
            card.state.setText(R.string.manager_shizuku_not_running);
        }
    }

    private void onShizukuPermissionResult(int requestCode, int grantResult) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (requestCode != SHIZUKU_PERMISSION_REQUEST || awaitingShizukuCard == null) {
            return;
        }
        AppCard card = awaitingShizukuCard;
        boolean repair = awaitingRepair;
        awaitingShizukuCard = null;
        awaitingRepair = false;
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            if (repair) {
                repairNow(card);
            } else {
                downloadAndInstall(card, true);
            }
        } else {
            card.state.setText(R.string.manager_shizuku_permission_denied);
        }
    }

    private void showShizukuSetup(AppCard card) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.manager_shizuku_setup_title)
                .setMessage(R.string.manager_shizuku_not_running)
                .setPositiveButton(R.string.manager_shizuku_open,
                        (dialog, which) -> openShizuku(card))
                .setNeutralButton(R.string.manager_shizuku_guide,
                        (dialog, which) -> openUrl("https://shizuku.rikka.app/guide/setup/",
                                card))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void openShizuku(AppCard card) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(
                ShizukuInstaller.SHIZUKU_PACKAGE);
        if (launch != null) {
            startActivity(launch);
        } else {
            openUrl("https://shizuku.rikka.app/download/", card);
        }
    }

    private void openUrl(String url, AppCard card) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException unavailable) {
            if (card != null) {
                card.state.setText(R.string.manager_no_browser);
            }
        }
    }

    private void installWithShizuku(AppCard card, File apk) {
        card.state.setText(getString(R.string.manager_shizuku_installing,
                card.spec.displayName));
        card.installButton.setEnabled(false);
        card.shizukuButton.setEnabled(false);
        card.progress.setIndeterminate(true);
        card.progress.setVisibility(View.VISIBLE);
        card.pendingInstall = null;
        ShizukuInstaller.install(this, card.spec, apk, error -> {
            if (isDestroyed()) {
                return;
            }
            card.progress.setIndeterminate(false);
            card.progress.setVisibility(View.GONE);
            card.installButton.setEnabled(true);
            card.shizukuButton.setEnabled(true);
            if (error != null) {
                card.state.setText(getString(R.string.manager_shizuku_failed, error));
                return;
            }
            card.state.setText(getString(R.string.manager_install_started,
                    card.spec.displayName));
            card.refreshAfterInstaller = true;
            card.awaitingInstall = true;
            showPending(card, getString(R.string.manager_pending_waiting,
                    card.spec.displayName));
            startPolling();
        });
    }

    private void installDownloadedApk(AppCard card) {
        if (card.pendingInstall == null) {
            return;
        }
        if (!GitHubUpdater.canInstall(this)) {
            card.state.setText(R.string.manager_install_permission);
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        if (GitHubUpdater.install(this, card.pendingInstall)) {
            card.state.setText(getString(R.string.manager_install_started,
                    card.spec.displayName));
            card.pendingInstall = null;
            card.refreshAfterInstaller = true;
        } else {
            card.state.setText(R.string.manager_no_installer);
        }
    }

    private void confirmRepair(AppCard card) {
        if (card.repairBusy) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.manager_repair_title, card.spec.displayName))
                .setMessage(getString(R.string.manager_repair_confirmation,
                        card.spec.displayName))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.manager_repair_continue,
                        (dialog, which) -> requestRepairPermission(card))
                .show();
    }

    private void requestRepairPermission(AppCard card) {
        if (!Shizuku.pingBinder()) {
            showShizukuSetup(card);
            return;
        }
        try {
            if (Shizuku.isPreV11()) {
                card.state.setText(R.string.manager_shizuku_unsupported);
                return;
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                repairNow(card);
                return;
            }
            awaitingShizukuCard = card;
            awaitingRepair = true;
            card.state.setText(R.string.manager_shizuku_permission_request);
            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST);
        } catch (IllegalStateException unavailable) {
            awaitingShizukuCard = null;
            awaitingRepair = false;
            card.state.setText(R.string.manager_shizuku_not_running);
        }
    }

    private void repairNow(AppCard card) {
        if (card.repairBusy) {
            return;
        }
        card.repairBusy = true;
        card.installButton.setEnabled(false);
        card.shizukuButton.setEnabled(false);
        card.repairButton.setEnabled(false);
        card.progress.setIndeterminate(true);
        card.progress.setVisibility(View.VISIBLE);
        card.state.setText(getString(R.string.manager_repair_preparing,
                card.spec.displayName));
        worker.execute(() -> {
            File apk;
            try {
                apk = RepairApk.prepare(this, card.spec);
            } catch (Exception failure) {
                String message = failure.getMessage() == null
                        ? failure.getClass().getSimpleName() : failure.getMessage();
                runOnUiThread(() -> finishRepair(card,
                        getString(R.string.manager_repair_failed, message)));
                return;
            }
            ShizukuInstaller.repair(this, card.spec, apk, error -> {
                if (isDestroyed()) {
                    return;
                }
                if (error != null) {
                    finishRepair(card, getString(R.string.manager_repair_failed, error));
                    return;
                }
                finishRepair(card, getString(R.string.manager_install_started,
                        card.spec.displayName));
                card.refreshAfterInstaller = true;
                card.awaitingInstall = true;
                showPending(card, getString(R.string.manager_pending_waiting,
                        card.spec.displayName));
                startPolling();
            });
        });
    }

    private void finishRepair(AppCard card, String message) {
        if (isDestroyed()) {
            return;
        }
        card.repairBusy = false;
        card.progress.setIndeterminate(false);
        card.progress.setVisibility(View.GONE);
        card.installButton.setEnabled(true);
        card.shizukuButton.setEnabled(true);
        card.repairButton.setEnabled(true);
        card.state.setText(message);
    }

    private void updateSource(AppCard card) {
        InstallSource source = InstallSource.read(this, card.spec.packageName);
        if (!source.installed) {
            card.source.setVisibility(View.GONE);
            card.repairButton.setVisibility(View.GONE);
            return;
        }
        boolean expected = source.matchesExpected(getPackageManager(),
                getPackageName() + ".downloads");
        card.source.setVisibility(View.VISIBLE);
        boolean carApp = Catalog.AZ_AUTO.packageName.equals(card.spec.packageName);
        if (expected) {
            card.source.setText(carApp
                    ? R.string.manager_source_ok : R.string.manager_source_ok_generic);
            card.source.setTextColor(getColor(R.color.manager_primary));
        } else {
            card.source.setText(getString(carApp
                            ? R.string.manager_source_other
                            : R.string.manager_source_other_generic,
                    label(source.installing), label(source.initiating)));
            card.source.setTextColor(0xFFB45309);
        }
        card.repairButton.setVisibility(View.VISIBLE);
        card.repairButton.setEnabled(!card.repairBusy);
    }

    private String label(String packageName) {
        return packageName == null || packageName.isEmpty()
                ? getString(R.string.manager_source_unknown) : packageName;
    }

    private void showPending(AppCard card, String message) {
        card.pending.setText(message);
        card.pending.setVisibility(View.VISIBLE);
    }

    private void startPolling() {
        if (polling || isFinishing() || isDestroyed()) {
            return;
        }
        polling = true;
        pollHandler.post(pollRunnable);
    }

    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!polling || isFinishing() || isDestroyed()) {
                return;
            }
            boolean again = false;
            for (AppCard card : cards) {
                InstallTracker.Pending pending = InstallTracker.poll(
                        ManagerActivity.this, card.spec);
                switch (pending.status) {
                    case WAITING:
                        card.awaitingInstall = true;
                        showPending(card, getString(R.string.manager_pending_waiting,
                                card.spec.displayName));
                        again = true;
                        break;
                    case FINISHED:
                        card.awaitingInstall = false;
                        card.refreshAfterInstaller = false;
                        showPending(card, getString(R.string.manager_pending_finished,
                                card.spec.displayName));
                        InstallerApp.requestImmediateCheck(ManagerActivity.this);
                        checkCard(card, null);
                        break;
                    case EXPIRED:
                        card.awaitingInstall = false;
                        card.refreshAfterInstaller = false;
                        showPending(card, getString(R.string.manager_pending_expired,
                                card.spec.displayName));
                        updateSource(card);
                        break;
                    default:
                        if (card.awaitingInstall) {
                            card.awaitingInstall = false;
                            card.pending.setVisibility(View.GONE);
                        }
                        break;
                }
            }
            if (again) {
                pollHandler.postDelayed(this, 2000);
            } else {
                polling = false;
            }
        }
    };

    private Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        if (primary) {
            button.setTextColor(0xFFFFFFFF);
            button.setBackgroundTintList(ColorStateList.valueOf(
                    getColor(R.color.manager_primary)));
        }
        return button;
    }

    private TextView text(String value, int sizeSp, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(sizeSp);
        text.setTextColor(getColor(R.color.manager_text));
        if (bold) {
            text.setTypeface(null, Typeface.BOLD);
        }
        return text;
    }

    private LinearLayout.LayoutParams fullWidth() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
