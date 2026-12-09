package org.adham.azautomgr.shizuku;

import android.os.ParcelFileDescriptor;
import org.adham.azautomgr.shizuku.IAzInstallCallback;

interface IAzInstallerService {
    void install(in ParcelFileDescriptor apkData, long apkSize, int userId,
            IAzInstallCallback callback) = 1;
    void destroy() = 16777114;
}
