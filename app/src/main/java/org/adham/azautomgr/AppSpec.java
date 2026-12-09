package org.adham.azautomgr;

public final class AppSpec {
    public final String key;
    public final String displayName;
    public final String packageName;
    public final String repoOwner;
    public final String repoName;
    public final String manifestAsset;
    public final String signingCertSha256;
    public final int iconRes;
    public final String summary;

    public AppSpec(String key, String displayName, String packageName, String repoOwner,
                   String repoName, String manifestAsset, String signingCertSha256,
                   int iconRes, String summary) {
        this.key = key;
        this.displayName = displayName;
        this.packageName = packageName;
        this.repoOwner = repoOwner;
        this.repoName = repoName;
        this.manifestAsset = manifestAsset;
        this.signingCertSha256 = signingCertSha256;
        this.iconRes = iconRes;
        this.summary = summary;
    }

    public String latestReleaseApi() {
        return "https://api.github.com/repos/" + repoOwner + "/" + repoName + "/releases/latest";
    }

    public String latestReleasePage() {
        return "https://github.com/" + repoOwner + "/" + repoName + "/releases/latest";
    }
}
