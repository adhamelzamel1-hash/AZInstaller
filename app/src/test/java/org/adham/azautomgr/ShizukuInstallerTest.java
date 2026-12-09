package org.adham.azautomgr;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.util.Arrays;

public final class ShizukuInstallerTest {
    @Test
    public void commandInstallsForCurrentUserWithoutSpoofingInstallerIdentity() {
        String[] command = ShizukuInstallPolicy.buildInstallCommand(10, 4096);

        assertArrayEquals(new String[] {
                "/system/bin/cmd", "package", "install", "-r", "--user", "10", "-S", "4096"
        }, command);
        assertFalse(Arrays.asList(command).contains("-i"));
        assertFalse(Arrays.asList(command).contains("com.android.vending"));
    }

    @Test
    public void commandRejectsInvalidUserAndApkSize() {
        assertThrows(IllegalArgumentException.class,
                () -> ShizukuInstallPolicy.buildInstallCommand(-1, 4096));
        assertThrows(IllegalArgumentException.class,
                () -> ShizukuInstallPolicy.buildInstallCommand(0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> ShizukuInstallPolicy.buildInstallCommand(0, 300L * 1024 * 1024 + 1));
    }
}
