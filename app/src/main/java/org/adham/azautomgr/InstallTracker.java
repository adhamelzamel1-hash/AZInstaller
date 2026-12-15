package org.adham.azautomgr;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;

import java.io.File;

final class InstallTracker {
    static final long TIMEOUT_MS = 30L * 60L * 1000L;
    private static final String PREFS = "shizuku_install";

    enum Status {
        NONE, WAITING, FINISHED, EXPIRED
    }

    static final class Pending {
        final Status status;
        final boolean repair;
        final int oldVersionCode;

        Pending(Status status, boolean repair, int oldVersionCode) {
            this.status = status;
            this.repair = repair;
            this.oldVersionCode = oldVersionCode;
        }
    }

    static void record(Context context, AppSpec spec, boolean repair, int oldVersionCode,
                       long oldUpdateTime, Uri uri) {
        prefs(context).edit()
                .putLong(spec.packageName + ".started", System.currentTimeMillis())
                .putLong(spec.packageName + ".update_time", oldUpdateTime)
                .putInt(spec.packageName + ".version", oldVersionCode)
                .putBoolean(spec.packageName + ".repair", repair)
                .putString(spec.packageName + ".uri", uri == null ? null : uri.toString())
                .commit();
    }

    static Pending poll(Context context, AppSpec spec) {
        SharedPreferences prefs = prefs(context);
        String prefix = spec.packageName + ".";
        long started = prefs.getLong(prefix + "started", 0);
        if (started == 0) {
            return new Pending(Status.NONE, false, 0);
        }
        boolean repair = prefs.getBoolean(prefix + "repair", false);
        int oldVersion = prefs.getInt(prefix + "version", 0);
        long oldUpdateTime = prefs.getLong(prefix + "update_time", 0);
        if (System.currentTimeMillis() - started > TIMEOUT_MS) {
            clear(context, spec);
            return new Pending(Status.EXPIRED, repair, oldVersion);
        }
        try {
            PackageInfo current = context.getPackageManager()
                    .getPackageInfo(spec.packageName, 0);
            if (oldVersion == 0 || current.getLongVersionCode() != oldVersion
                    || current.lastUpdateTime != oldUpdateTime) {
                clear(context, spec);
                return new Pending(Status.FINISHED, repair, oldVersion);
            }
        } catch (PackageManager.NameNotFoundException missing) {
            if (oldVersion != 0) {
                clear(context, spec);
                return new Pending(Status.EXPIRED, repair, oldVersion);
            }
        }
        return new Pending(Status.WAITING, repair, oldVersion);
    }

    static void clear(Context context, AppSpec spec) {
        SharedPreferences prefs = prefs(context);
        String prefix = spec.packageName + ".";
        String uri = prefs.getString(prefix + "uri", null);
        boolean repair = prefs.getBoolean(prefix + "repair", false);
        prefs.edit()
                .remove(prefix + "started")
                .remove(prefix + "update_time")
                .remove(prefix + "version")
                .remove(prefix + "repair")
                .remove(prefix + "uri")
                .apply();
        if (uri != null) {
            try {
                context.revokeUriPermission(Uri.parse(uri),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (RuntimeException ignored) {
            }
        }
        if (repair && uri != null) {
            String name = Uri.parse(uri).getLastPathSegment();
            if (name != null) {
                //noinspection ResultOfMethodCallIgnored
                new File(ApkProvider.repairDirectory(context), name).delete();
            }
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private InstallTracker() {
    }
}
