package org.adham.azautomgr;

final class ShizukuInstallPolicy {
    private static final long MAX_APK_BYTES = 300L * 1024 * 1024;

    static String[] buildInstallCommand(int userId, long apkSize) {
        if (userId < 0 || apkSize < 1 || apkSize > MAX_APK_BYTES) {
            throw new IllegalArgumentException("Invalid install parameters");
        }
        // Leave installer attribution unset; never claim this came from a store.
        return new String[] {
                "/system/bin/cmd", "package", "install", "-r", "--user",
                Integer.toString(userId), "-S", Long.toString(apkSize)
        };
    }

    private ShizukuInstallPolicy() {
    }
}
