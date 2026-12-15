package org.adham.azautomgr;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.util.Log;

import org.adham.azautomgr.shizuku.IAzInstallerService;

import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import rikka.shizuku.Shizuku;

public final class ShizukuInstaller {
    public static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface Callback {
        void onComplete(String error);
    }

    private ShizukuInstaller() {
    }

    public static void install(Context context, AppSpec spec, File apk, Callback callback) {
        openInstaller(context, spec, apk, false, callback);
    }

    public static void repair(Context context, AppSpec spec, File apk, Callback callback) {
        openInstaller(context, spec, apk, true, callback);
    }

    public static void openInstaller(Context context, AppSpec spec, File apk, boolean repair,
                                     Callback callback) {
        Context appContext = context.getApplicationContext();
        WORKER.execute(() -> {
            String error = null;
            try {
                launchSystemInstaller(appContext, spec, apk, repair);
            } catch (Exception failure) {
                error = failure.getMessage() == null
                        ? failure.getClass().getSimpleName() : failure.getMessage();
            }
            String result = error;
            MAIN.post(() -> callback.onComplete(result));
        });
    }

    private static void launchSystemInstaller(Context context, AppSpec spec, File apk,
                                              boolean repair) throws Exception {
        if (spec == null || apk == null || !apk.isFile()) {
            throw new IOException("The verified APK is missing");
        }
        verifyApk(context, spec, apk);
        if (!Shizuku.pingBinder()) {
            throw new IOException("Shizuku is not running");
        }
        Uri uri = repair
                ? ApkProvider.repairUri(context, spec, apk)
                : ApkProvider.updateUri(context, spec, apk);
        String authority = context.getPackageName() + ".downloads";
        ComponentName component = SystemInstallerResolver.resolve(
                context.getPackageManager(), authority);
        grantRead(context, uri, component.getPackageName());
        grantRead(context, uri, "com.android.shell");

        int oldVersion = 0;
        long oldUpdateTime = 0;
        try {
            PackageInfo current = context.getPackageManager()
                    .getPackageInfo(spec.packageName, 0);
            oldVersion = (int) current.getLongVersionCode();
            oldUpdateTime = current.lastUpdateTime;
        } catch (PackageManager.NameNotFoundException notInstalled) {
        }
        InstallTracker.record(context, spec, repair, oldVersion, oldUpdateTime, uri);

        CountDownLatch connected = new CountDownLatch(1);
        AtomicReference<IAzInstallerService> remoteService = new AtomicReference<>();
        ServiceConnection connection = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder binder) {
                remoteService.set(IAzInstallerService.Stub.asInterface(binder));
                connected.countDown();
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
                connected.countDown();
            }
        };
        Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                new ComponentName(context, ShizukuUserService.class))
                .daemon(false)
                .processNameSuffix("installer")
                .debuggable(BuildConfig.DEBUG)
                .version(BuildConfig.VERSION_CODE);
        boolean bound = false;
        try {
            Shizuku.bindUserService(args, connection);
            bound = true;
            if (!connected.await(30, TimeUnit.SECONDS)) {
                throw new IOException("Timed out connecting to the Shizuku installer service");
            }
            IAzInstallerService service = remoteService.get();
            if (service == null) {
                throw new IOException("The Shizuku installer service disconnected");
            }
            int uid = service.uid();
            if (uid != 2000 && uid != 0) {
                throw new IOException("The Shizuku installer service is not running as shell");
            }
            int userId = Process.myUid() / 100000;
            String result = service.openInstaller(uri.toString(),
                    component.flattenToString(), userId);
            if (!activityStarted(result)) {
                throw new IOException(explain(result));
            }
        } catch (Exception failure) {
            InstallTracker.clear(context, spec);
            throw failure;
        } finally {
            if (bound) {
                try {
                    Shizuku.unbindUserService(args, connection, true);
                } catch (RuntimeException cleanupFailure) {
                    Log.w("AzInstaller", "Could not stop the Shizuku installer service",
                            cleanupFailure);
                }
            }
        }
    }

    private static void verifyApk(Context context, AppSpec spec, File apk) throws Exception {
        PackageInfo info = context.getPackageManager().getPackageArchiveInfo(
                apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
        if (info == null || !spec.packageName.equals(info.packageName)) {
            throw new IOException("The APK belongs to a different app");
        }
        Signature[] signers = info.signingInfo == null
                ? null : info.signingInfo.getApkContentsSigners();
        if (signers == null || signers.length == 0) {
            throw new IOException("The APK signer is unavailable");
        }
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (Signature signature : signers) {
            String actual = hex(digest.digest(signature.toByteArray()));
            if (!spec.signingCertSha256.equalsIgnoreCase(actual)) {
                throw new IOException("The APK signer is incorrect");
            }
        }
    }

    private static void grantRead(Context context, Uri uri, String packageName) {
        try {
            context.grantUriPermission(packageName, uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (RuntimeException ignored) {
            // The launch fails with a readable message if the installer cannot read it.
        }
    }

    private static boolean activityStarted(String result) {
        if (result == null) {
            return false;
        }
        int newline = result.indexOf('\n');
        String head = newline < 0 ? result : result.substring(0, newline);
        String body = newline < 0 ? "" : result.substring(newline + 1);
        int exit;
        try {
            exit = Integer.parseInt(head.trim());
        } catch (NumberFormatException invalid) {
            return false;
        }
        String lower = body.toLowerCase(Locale.US);
        return exit == 0
                && body.contains("Starting: Intent")
                && !lower.contains("error")
                && !lower.contains("exception")
                && !lower.contains("permission denial");
    }

    private static String explain(String result) {
        if (result == null || result.trim().isEmpty()) {
            return "Android's installer did not open";
        }
        int newline = result.indexOf('\n');
        String body = newline < 0 ? result : result.substring(newline + 1);
        body = body.trim();
        if (body.isEmpty()) {
            return "Android's installer did not open";
        }
        return body.length() > 240 ? body.substring(0, 240) : body;
    }

    private static String hex(byte[] bytes) {
        StringBuilder value = new StringBuilder(bytes.length * 2);
        for (byte item : bytes) {
            value.append(String.format(Locale.US, "%02x", item & 0xFF));
        }
        return value.toString();
    }
}
