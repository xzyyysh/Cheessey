package dev.xzyyysh.chessengine;

import android.content.Context;
import android.content.pm.PackageInfo;

public final class ChessyConfig {

    public static final String PACKAGE_NAME = "com.chess";
    public static final String LAUNCHER_ACTIVITY = "com.chess.splash.SplashActivity";
    public static final String HOME_ACTIVITY = "com.chess.home.HomeActivity";
    public static final String REQUIRED_ABI = "arm64-v8a";
    public static final long SUPPORTED_VERSION_CODE = 280171L;
    public static final String SUPPORTED_VERSION_NAME = "4.10.36-googleplay";
    public static final String ACTION_BOOT_FINISHED = "dev.xzyyysh.cheesseyloader.CHESSY_BOOT_FINISHED";
    public static final String ACTION_ACTIVITY_READY = "dev.xzyyysh.cheesseyloader.CHESSY_ACTIVITY_READY";
    public static final String ACTION_FIRST_FRAME = "dev.xzyyysh.cheesseyloader.CHESSY_FIRST_FRAME";
    public static final String ACTION_SPLASH_SHOWN = "dev.xzyyysh.cheesseyloader.CHESSY_SPLASH_SHOWN";

    public static volatile String LOADER_VERSION_NAME = "1.0";
    public static volatile long LOADER_VERSION_CODE = 1;

    public static void captureLoaderVersion(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            LOADER_VERSION_NAME = info.versionName;
            LOADER_VERSION_CODE = info.versionCode;
        } catch (Throwable ignored) {
        }
    }

    private ChessyConfig() {
    }
}
