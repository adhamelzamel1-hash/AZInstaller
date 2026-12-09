package org.adham.azautomgr;

import android.Manifest;
import android.app.PendingIntent;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.ArrayList;
import java.util.List;

public final class UpdateCheckWorker extends Worker {
    private static final int NOTIFICATION_ID = 4100;
    private static final String PREFS = "update_checks";
    private static final String NOTIFIED_PREFIX = "notified:";

    public UpdateCheckWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<String> available = new ArrayList<>();
        boolean hasNew = false;

        for (AppSpec spec : Catalog.apps()) {
            try {
                long installed = GitHubUpdater.installedVersionCode(context, spec);
                GitHubUpdater.Release release = GitHubUpdater.checkNow(spec);
                if (release.versionCode > installed) {
                    available.add(spec.displayName + " " + release.versionName);
                    int notified = prefs.getInt(NOTIFIED_PREFIX + spec.key, 0);
                    if (release.versionCode > notified) {
                        hasNew = true;
                        prefs.edit()
                                .putInt(NOTIFIED_PREFIX + spec.key, release.versionCode)
                                .apply();
                    }
                } else {
                    prefs.edit().remove(NOTIFIED_PREFIX + spec.key).apply();
                }
            } catch (Exception ignored) {
                // A failed check must not block the other apps or trigger retries.
            }
        }

        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return Result.success();
        }
        if (available.isEmpty()) {
            manager.cancel(NOTIFICATION_ID);
            return Result.success();
        }
        if (hasNew) {
            showNotification(context, manager, available);
        }
        return Result.success();
    }

    private void showNotification(Context context, NotificationManager manager,
                                  List<String> available) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        Intent open = new Intent(context, ManagerActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending = PendingIntent.getActivity(context, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = available.size() == 1
                ? context.getString(R.string.notify_title_one)
                : context.getString(R.string.notify_title_many, available.size());
        String text = TextUtils.join(" · ", available);

        Notification notification = new NotificationCompat.Builder(context,
                InstallerApp.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build();
        manager.notify(NOTIFICATION_ID, notification);
    }
}
