package org.adham.azautomgr;

import java.util.Arrays;
import java.util.List;

public final class Catalog {
    private static final String DEBUG_CERT =
            "851e3ed661ebaa239b7d86eecf24a2d8ae2b117dc5c05a22f40336c4bbecaeb5";

    public static final AppSpec AZ_AUTO = new AppSpec(
            "azauto",
            "AZ Auto",
            "org.adham.drivdeck",
            "adhamelzamel1-hash",
            "AZAuto",
            "AZAuto-release.json",
            "3a0fdaef96f7cec5326fc092909bb2b12c890e47e8e9c5d6b93c52142e4946e3",
            R.drawable.ic_azauto,
            "YouTube, IPTV and phone media for your car screen.");

    public static final AppSpec AZ_DOWNLOADER = new AppSpec(
            "azdownloader",
            "AZ Downloader",
            "com.adham.playlist_downloader_android",
            "adhamelzamel1-hash",
            "AZDownloader",
            "AZDownloader-release.json",
            DEBUG_CERT,
            R.drawable.ic_azdownloader,
            "YouTube videos and playlists as MP4 or MP3.");

    public static final AppSpec AZ_INSTALLER = new AppSpec(
            "azinstaller",
            "Az installer",
            "org.adham.azautomgr",
            "adhamelzamel1-hash",
            "AZInstaller",
            "AzInstaller-release.json",
            DEBUG_CERT,
            R.drawable.ic_manager,
            "This app. Keeps the whole AZ family up to date.");

    private Catalog() {
    }

    public static List<AppSpec> apps() {
        return Arrays.asList(AZ_AUTO, AZ_DOWNLOADER, AZ_INSTALLER);
    }
}
