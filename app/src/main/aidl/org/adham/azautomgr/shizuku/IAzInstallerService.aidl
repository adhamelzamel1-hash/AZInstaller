package org.adham.azautomgr.shizuku;

interface IAzInstallerService {
    int uid() = 1;
    String openInstaller(String uri, String component, int userId) = 2;
    void destroy() = 16777114;
}
