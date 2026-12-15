package org.adham.azautomgr;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;

final class RepairApk {
    private static final long MAX_BYTES = 300L * 1024 * 1024;

    static File prepare(Context context, AppSpec spec) throws Exception {
        PackageManager manager = context.getPackageManager();
        PackageInfo installed = manager.getPackageInfo(spec.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES);
        if (installed.applicationInfo == null
                || (installed.applicationInfo.splitSourceDirs != null
                && installed.applicationInfo.splitSourceDirs.length != 0)) {
            throw new IOException("Repair is not available for split APK installs");
        }
        requireIdentity(spec, installed, installed.getLongVersionCode());
        File source = new File(installed.applicationInfo.sourceDir);
        File directory = ApkProvider.repairDirectory(context);
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("Could not create the repair folder");
        }
        File target = new File(directory,
                spec.packageName + "-" + installed.getLongVersionCode() + ".apk");
        File[] oldFiles = directory.listFiles();
        if (oldFiles != null) {
            for (File old : oldFiles) {
                if (!old.equals(target)) {
                    //noinspection ResultOfMethodCallIgnored
                    old.delete();
                }
            }
        }
        File partial = new File(directory, target.getName() + ".part");
        try {
            copyVerified(source, partial);
            PackageInfo archive = manager.getPackageArchiveInfo(partial.getAbsolutePath(),
                    PackageManager.GET_SIGNING_CERTIFICATES);
            requireIdentity(spec, archive, installed.getLongVersionCode());
            PackageInfo current = manager.getPackageInfo(spec.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES);
            requireIdentity(spec, current, installed.getLongVersionCode());
            if (current.lastUpdateTime != installed.lastUpdateTime
                    || current.applicationInfo == null
                    || !source.getAbsolutePath().equals(current.applicationInfo.sourceDir)) {
                throw new IOException("The app changed while repair was being prepared");
            }
            if (target.exists() && !target.delete()) {
                throw new IOException("Could not replace the repair APK");
            }
            if (!partial.renameTo(target)) {
                throw new IOException("Could not save the repair APK");
            }
            return target;
        } catch (Exception failure) {
            //noinspection ResultOfMethodCallIgnored
            partial.delete();
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            throw failure;
        }
    }

    private static void requireIdentity(AppSpec spec, PackageInfo info, long version)
            throws Exception {
        if (info == null || !spec.packageName.equals(info.packageName)
                || info.getLongVersionCode() != version) {
            throw new IOException("The installed APK package or version is incorrect");
        }
        Signature[] signers = info.signingInfo == null
                ? null : info.signingInfo.getApkContentsSigners();
        if (signers == null || signers.length != 1) {
            throw new IOException("The installed APK signer is unavailable");
        }
        String fingerprint = hex(MessageDigest.getInstance("SHA-256")
                .digest(signers[0].toByteArray()));
        if (!spec.signingCertSha256.equalsIgnoreCase(fingerprint)) {
            throw new IOException("The installed APK signer is incorrect");
        }
    }

    private static void copyVerified(File source, File target) throws Exception {
        long expected = source.length();
        if (expected <= 0 || expected > MAX_BYTES) {
            throw new IOException("Invalid installed APK size");
        }
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        long size = 0;
        try (InputStream input = new FileInputStream(source);
             FileOutputStream output = new FileOutputStream(target)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                size += count;
                if (size > expected) {
                    throw new IOException("The installed APK changed while copying");
                }
                digest.update(buffer, 0, count);
                output.write(buffer, 0, count);
            }
        }
        if (size != expected || target.length() != expected
                || !Arrays.equals(digest.digest(), sha256(target))) {
            throw new IOException("The copied APK does not match the installed APK");
        }
    }

    private static byte[] sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                digest.update(buffer, 0, count);
            }
        }
        return digest.digest();
    }

    private static String hex(byte[] bytes) {
        StringBuilder value = new StringBuilder(bytes.length * 2);
        for (byte item : bytes) {
            value.append(String.format(Locale.US, "%02x", item & 0xFF));
        }
        return value.toString();
    }

    private RepairApk() {
    }
}
