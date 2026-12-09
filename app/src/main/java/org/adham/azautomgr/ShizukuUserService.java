package org.adham.azautomgr;

import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import android.util.Log;

import androidx.annotation.Keep;

import org.adham.azautomgr.shizuku.IAzInstallCallback;
import org.adham.azautomgr.shizuku.IAzInstallerService;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Keep
public final class ShizukuUserService extends IAzInstallerService.Stub {
    private static final String TAG = "AzInstallerShizuku";
    private static final long MAX_APK_BYTES = 300L * 1024 * 1024;
    private static final int MAX_OUTPUT_BYTES = 8192;
    private final AtomicBoolean installing = new AtomicBoolean();

    @Override
    public void install(ParcelFileDescriptor apkData, long apkSize, int userId,
                        IAzInstallCallback callback) throws RemoteException {
        if (apkData == null || callback == null || userId < 0 || apkSize < 1
                || apkSize > MAX_APK_BYTES || !installing.compareAndSet(false, true)) {
            closeQuietly(apkData);
            if (callback != null) {
                callback.onFinished(false, "Invalid or concurrent installation request");
            }
            return;
        }
        new Thread(() -> runInstall(apkData, apkSize, userId, callback),
                "AzInstallerShizukuInstall").start();
    }

    private void runInstall(ParcelFileDescriptor apkData, long apkSize, int userId,
                            IAzInstallCallback callback) {
        boolean success = false;
        String message = "Shizuku package installation failed";
        java.lang.Process process = null;
        try (InputStream apkInput = new ParcelFileDescriptor.AutoCloseInputStream(apkData)) {
            String[] command = ShizukuInstallPolicy.buildInstallCommand(userId, apkSize);
            process = new ProcessBuilder(command).start();
            try (OutputStream installerInput = process.getOutputStream()) {
                copyExact(apkInput, installerInput, apkSize);
            }
            if (!process.waitFor(120, TimeUnit.SECONDS)) {
                throw new IOException("Shizuku package installation timed out");
            }
            String output = readOutput(process.getInputStream());
            String errorOutput = readOutput(process.getErrorStream());
            if (process.exitValue() != 0 || !"Success".equals(output)) {
                message = output.isEmpty() ? errorOutput : output;
                if (message.isEmpty()) {
                    message = "Shizuku package installation failed";
                }
            } else {
                success = true;
                message = "Success";
            }
        } catch (Exception failure) {
            message = failure.getMessage() == null
                    ? failure.getClass().getSimpleName() : failure.getMessage();
            Log.e(TAG, "Installation failed", failure);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
            installing.set(false);
        }
        try {
            callback.onFinished(success, message);
        } catch (RemoteException callbackFailure) {
            Log.w(TAG, "Could not report installation result", callbackFailure);
        }
    }

    private static void copyExact(InputStream input, OutputStream output, long expectedBytes)
            throws IOException {
        byte[] buffer = new byte[128 * 1024];
        long remaining = expectedBytes;
        while (remaining > 0) {
            int count = input.read(buffer, 0, (int) Math.min(buffer.length, remaining));
            if (count < 0) {
                throw new IOException("APK stream ended before all bytes were sent");
            }
            output.write(buffer, 0, count);
            remaining -= count;
        }
        if (input.read() != -1) {
            throw new IOException("APK stream was longer than expected");
        }
    }

    private static String readOutput(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > MAX_OUTPUT_BYTES) {
                throw new IOException("Installer returned too much output");
            }
            output.write(buffer, 0, count);
        }
        return output.toString(java.nio.charset.StandardCharsets.UTF_8.name()).trim();
    }

    private static void closeQuietly(ParcelFileDescriptor descriptor) {
        if (descriptor == null) {
            return;
        }
        try {
            descriptor.close();
        } catch (IOException closeFailure) {
            Log.w(TAG, "Could not close rejected APK descriptor", closeFailure);
        }
    }

    @Override
    public void destroy() {
        System.exit(0);
    }
}
