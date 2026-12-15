package org.adham.azautomgr;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import java.util.List;

final class SystemInstallerResolver {
    private static final String SHELL = "com.android.shell";

    static ComponentName resolve(PackageManager manager, String authority) {
        Intent probe = intent(Uri.parse("content://" + authority
                + "/update/azauto/AZAuto-0.apk"));
        ResolveInfo preferred = manager.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY);
        ActivityInfo selected = null;
        List<ResolveInfo> handlers = manager.queryIntentActivities(probe, 0);
        for (ResolveInfo handler : handlers) {
            ActivityInfo info = handler.activityInfo;
            if (!trusted(info)) {
                continue;
            }
            if (selected == null || sameActivity(info, preferred == null ? null : preferred.activityInfo)) {
                selected = info;
            }
        }
        if (selected == null) {
            throw new IllegalStateException("No system package installer is available");
        }
        return new ComponentName(selected.packageName, selected.name);
    }

    static boolean isSystemInstaller(PackageManager manager, String packageName, String authority) {
        if (packageName == null || SHELL.equals(packageName)) {
            return false;
        }
        try {
            Intent probe = intent(Uri.parse("content://" + authority
                    + "/update/azauto/AZAuto-0.apk"));
            for (ResolveInfo handler : manager.queryIntentActivities(probe, 0)) {
                ActivityInfo info = handler.activityInfo;
                if (trusted(info) && packageName.equals(info.packageName)) {
                    return true;
                }
            }
        } catch (RuntimeException unavailable) {
            return false;
        }
        return false;
    }

    static Intent intent(Uri apk) {
        Intent intent = new Intent(Intent.ACTION_INSTALL_PACKAGE);
        intent.setDataAndType(apk, ShizukuInstallPolicy.APK_MIME);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, ShizukuInstallPolicy.PLAY_STORE);
        intent.putExtra("android.intent.extra.NOT_UNKNOWN_SOURCE", true);
        intent.putExtra(Intent.EXTRA_REFERRER_NAME,
                "android-app://" + ShizukuInstallPolicy.PLAY_STORE);
        intent.putExtra("android.content.pm.extra.INSTALL_REASON",
                PackageManager.INSTALL_REASON_USER);
        return intent;
    }

    private static boolean trusted(ActivityInfo info) {
        return info != null && info.enabled && info.exported
                && info.applicationInfo != null && info.applicationInfo.enabled
                && !SHELL.equals(info.packageName)
                && (info.applicationInfo.flags
                & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
    }

    private static boolean sameActivity(ActivityInfo first, ActivityInfo second) {
        return second != null
                && first.packageName.equals(second.packageName)
                && first.name.equals(second.name);
    }

    private SystemInstallerResolver() {
    }
}
