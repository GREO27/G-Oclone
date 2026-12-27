package go.oclone;

import android.app.Application;
import android.content.Context;
import android.util.Log;

import java.io.File;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.configuration.ClientConfiguration;

/**
 * Inisialisasi engine container. Urutan mengikuti aplikasi basis
 * (MaxCloner/NewBlackbox): closeCodeInit -> onBeforeMainApplicationAttach
 * -> doAttachBaseContext -> onAfterMainApplicationAttach -> doCreate.
 */
public class CloneApp extends Application {

    private static final String TAG = "GOclone";

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        try {
            BlackBoxCore.get().closeCodeInit();
        } catch (Throwable e) {
            Log.e(TAG, "closeCodeInit gagal", e);
        }
        try {
            BlackBoxCore.get().onBeforeMainApplicationAttach(this, base);
        } catch (Throwable e) {
            Log.e(TAG, "onBeforeMainApplicationAttach gagal", e);
        }
        try {
            BlackBoxCore.get().doAttachBaseContext(base, new ClientConfiguration() {
                @Override
                public String getHostPackageName() {
                    return base.getPackageName();
                }

                @Override
                public boolean isHideRoot() {
                    return false;
                }

                @Override
                public boolean isEnableDaemonService() {
                    return false;
                }

                @Override
                public boolean isEnableLauncherActivity() {
                    // Tanpa splash LauncherActivity engine: activity itu
                    // menutup dirinya saat resume dan menelan error launch,
                    // sehingga clone kadang mental kembali ke halaman awal.
                    // Clone dibuka langsung lewat BActivityManager.
                    return false;
                }

                @Override
                public boolean isUseVpnNetwork() {
                    return false;
                }

                @Override
                public boolean isDisableFlagSecure() {
                    return false;
                }

                @Override
                public boolean requestInstallPackage(File file, int userId) {
                    // Clone hanya dari aplikasi yang sudah terpasang di v0.1.
                    return false;
                }
            });
        } catch (Throwable e) {
            Log.e(TAG, "doAttachBaseContext gagal", e);
        }
        try {
            BlackBoxCore.get().onAfterMainApplicationAttach(this, base);
        } catch (Throwable e) {
            Log.e(TAG, "onAfterMainApplicationAttach gagal", e);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        // Log crash: hanya crash/force close yang tercatat, dan hanya
        // bila toggle-nya dinyalakan di Pengaturan.
        LogStore.installCrashHandler(this);
        try {
            BlackBoxCore.get().doCreate();
        } catch (Throwable e) {
            Log.e(TAG, "doCreate gagal", e);
        }
    }
}
