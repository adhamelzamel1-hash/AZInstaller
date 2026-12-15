package org.adham.azautomgr;

import android.os.Process;
import android.util.Log;

import androidx.annotation.Keep;

import org.adham.azautomgr.shizuku.IAzInstallerService;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

@Keep
public final class ShizukuUserService extends IAzInstallerService.Stub {
    private static final String TAG = "AzInstallerShizuku";
    private static final int MAX_OUTPUT_BYTES = 16 * 1024;

    @Override
    public int uid() {
        return Process.myUid();
    }

    @Override
    public String openInstaller(String uri, String component, int userId) {
        try {
            String authority = BuildConfig.APPLICATION_ID + ".downloads";
            String[] command = ShizukuInstallPolicy.buildOpenInstallerCommand(
                    authority, uri, component, userId);
            java.lang.Process process = new ProcessBuilder(command)
                    .redirectErrorStream(true).start();
            try {
                if (!process.waitFor(30, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    return "-1\nAndroid's installer did not open in time.";
                }
                String output = readLimited(process.getInputStream());
                return process.exitValue() + "\n" + output;
            } finally {
                if (process.isAlive()) {
                    process.destroyForcibly();
                }
            }
        } catch (Exception failure) {
            Log.e(TAG, "Could not open the system installer", failure);
            String message = failure.getMessage() == null
                    ? failure.getClass().getSimpleName() : failure.getMessage();
            return "-1\n" + message;
        }
    }

    private static String readLimited(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int count;
        while ((count = input.read(buffer)) != -1) {
            int keep = Math.min(count, MAX_OUTPUT_BYTES - output.size());
            if (keep > 0) {
                output.write(buffer, 0, keep);
            }
        }
        return output.toString(StandardCharsets.UTF_8.name()).trim();
    }

    @Override
    public void destroy() {
        System.exit(0);
    }
}
