package org.adham.azautomgr;

import android.content.Context;
import android.content.pm.InstallSourceInfo;
import android.content.pm.PackageManager;

final class InstallSource {
    private static final String SHELL = "com.android.shell";

    final boolean installed;
    final String installing;
    final String initiating;
    final String originating;

    private InstallSource(boolean installed, String installing, String initiating,
                          String originating) {
        this.installed = installed;
        this.installing = installing;
        this.initiating = initiating;
        this.originating = originating;
    }

    static InstallSource read(Context context, String packageName) {
        try {
            InstallSourceInfo info = context.getPackageManager()
                    .getInstallSourceInfo(packageName);
            return new InstallSource(true, info.getInstallingPackageName(),
                    info.getInitiatingPackageName(), info.getOriginatingPackageName());
        } catch (PackageManager.NameNotFoundException missing) {
            return new InstallSource(false, null, null, null);
        }
    }

    boolean matchesExpected(PackageManager manager, String authority) {
        return installed && matchesExpectedPair(installing, initiating,
                SystemInstallerResolver.isSystemInstaller(manager, initiating, authority));
    }

    static boolean matchesExpectedPair(String installing, String initiating,
                                       boolean systemInstaller) {
        return ShizukuInstallPolicy.PLAY_STORE.equals(installing)
                && initiating != null
                && !SHELL.equals(initiating)
                && (ShizukuInstallPolicy.PLAY_STORE.equals(initiating) || systemInstaller);
    }
}
