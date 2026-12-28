package go.oclone;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.entity.pm.InstallResult;

/**
 * MicroG resmi terbundel sebagai asset: GmsCore, GsfProxy, dan
 * FakeStore (microG Companion). Nama paketnya sama dengan layanan
 * Google asli, jadi satu ruang hanya boleh berisi salah satunya.
 *
 * Asset diisi CI dari rilis resmi microG terpin versi dan hash
 * (lihat ci/build.yml); file biner tidak ikut push snapshot.
 */
final class MicroG {

    static final String GMS_PKG = "com.google.android.gms";
    static final String GSF_PKG = "com.google.android.gsf";
    static final String VENDING_PKG = "com.android.vending";

    private static final String[] ASSETS = {
            "microg/gms.apk", "microg/gsf.apk", "microg/vending.apk"};
    private static final String[] PACKAGES = {GMS_PKG, GSF_PKG, VENDING_PKG};

    private MicroG() {
    }

    /**
     * MicroG terpasang di ruang ini atau tidak. Dibedakan dari
     * layanan Google asli lewat label APK terpasang di ruang itu:
     * label MicroG mengandung "microG", label asli tidak.
     */
    static boolean installedInRoom(Context context, int room) {
        for (ApplicationInfo info : Rooms.installedInRoom(room)) {
            if (!GMS_PKG.equals(info.packageName)
                    && !VENDING_PKG.equals(info.packageName)) {
                continue;
            }
            String label = archiveLabel(context, info.sourceDir);
            if (label != null && label.toLowerCase().contains("microg")) {
                return true;
            }
        }
        return false;
    }

    private static String archiveLabel(Context context, String sourceDir) {
        if (sourceDir == null) return null;
        try {
            PackageInfo info = context.getPackageManager()
                    .getPackageArchiveInfo(sourceDir, 0);
            if (info == null || info.applicationInfo == null) return null;
            info.applicationInfo.sourceDir = sourceDir;
            info.applicationInfo.publicSourceDir = sourceDir;
            CharSequence label = info.applicationInfo
                    .loadLabel(context.getPackageManager());
            return label != null ? label.toString() : null;
        } catch (Throwable e) {
            return null;
        }
    }

    /** Pasang ketiga paket MicroG ke ruang ini dari asset terbundel. */
    static String install(Context context, int room) {
        int userId = Rooms.engineUserId(room);
        for (int i = 0; i < ASSETS.length; i++) {
            if (BlackBoxCore.get().isInstalled(PACKAGES[i], userId)) {
                continue;
            }
            File apk;
            try {
                apk = extractAsset(context, ASSETS[i]);
            } catch (Throwable e) {
                return "asset " + ASSETS[i] + " tidak bisa disiapkan: "
                        + e.getMessage();
            }
            InstallResult result = BlackBoxCore.get()
                    .installPackageAsUser(apk, userId);
            if (result == null || !result.success) {
                return PACKAGES[i] + ": " + (result != null
                        && result.msg != null ? result.msg
                        : "alasan tidak diketahui");
            }
        }
        return installedInRoom(context, room) ? null
                : "MicroG belum terdeteksi sesudah dipasang";
    }

    /** Copot ketiga paket MicroG dari ruang ini. */
    static void uninstall(int room) {
        int userId = Rooms.engineUserId(room);
        for (String pkg : PACKAGES) {
            BlackBoxCore.get().uninstallPackageAsUser(pkg, userId);
        }
    }

    private static File extractAsset(Context context, String asset)
            throws Exception {
        File dir = new File(context.getCacheDir(), "microg");
        if (!dir.exists()) dir.mkdirs();
        File out = new File(dir, new File(asset).getName());
        long expected;
        try (InputStream in = context.getAssets().open(asset)) {
            expected = in.available();
        }
        if (out.exists() && out.length() == expected && expected > 0) {
            return out;
        }
        try (InputStream in = context.getAssets().open(asset);
             OutputStream os = new FileOutputStream(out)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                os.write(buffer, 0, read);
            }
        }
        return out;
    }
}
