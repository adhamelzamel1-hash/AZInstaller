package org.adham.azautomgr;

import java.net.URI;
import java.util.regex.Pattern;

final class ShizukuInstallPolicy {
    static final String PLAY_STORE = "com.android.vending";
    static final String APK_MIME = "application/vnd.android.package-archive";
    private static final Pattern COMPONENT =
            Pattern.compile("[A-Za-z][A-Za-z0-9_.]*/[A-Za-z_.][A-Za-z0-9_.$]*");
    private static final Pattern APK_PATH = Pattern.compile(
            "/(?:update/[a-z0-9_]+/[A-Za-z0-9][A-Za-z0-9._-]*\\.apk"
                    + "|repair/[A-Za-z][A-Za-z0-9._]*-\\d+\\.apk)");

    static String[] buildOpenInstallerCommand(String authority, String uri, String component,
                                              int userId) {
        if (!isAllowedApkUri(authority, uri)) {
            throw new IllegalArgumentException("Invalid AZ app APK URI");
        }
        if (component == null || !COMPONENT.matcher(component).matches()) {
            throw new IllegalArgumentException("Invalid system installer component");
        }
        if (userId < 0 || userId > 21474) {
            throw new IllegalArgumentException("Invalid Android user");
        }
        return new String[]{
                "/system/bin/am", "start", "--user", Integer.toString(userId),
                "-n", component,
                "-a", "android.intent.action.INSTALL_PACKAGE",
                "--grant-read-uri-permission",
                "-d", uri,
                "-t", APK_MIME,
                "--es", "android.intent.extra.INSTALLER_PACKAGE_NAME", PLAY_STORE,
                "--ez", "android.intent.extra.NOT_UNKNOWN_SOURCE", "true",
                "--es", "android.intent.extra.REFERRER_NAME", "android-app://" + PLAY_STORE,
                "--ei", "android.content.pm.extra.INSTALL_REASON", "4"
        };
    }

    static boolean isAllowedApkUri(String authority, String uri) {
        if (authority == null || authority.isEmpty() || uri == null) {
            return false;
        }
        try {
            URI parsed = new URI(uri);
            String path = parsed.getPath();
            return "content".equals(parsed.getScheme())
                    && authority.equals(parsed.getAuthority())
                    && parsed.getRawQuery() == null
                    && parsed.getRawFragment() == null
                    && path != null
                    && parsed.getRawPath().equals(path)
                    && APK_PATH.matcher(path).matches();
        } catch (Exception invalid) {
            return false;
        }
    }

    private ShizukuInstallPolicy() {
    }
}
