package go.oclone;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Izin kontekstual. Di awal aplikasi hanya notifikasi yang diminta,
 * sekali saja. Izin lain diminta sebelum clone dibuka, hanya yang
 * dideklarasikan aplikasi clone itu dan belum diberikan ke
 * G'Oclone. Engine memberi tahu clone bahwa izinnya diberikan,
 * tetapi akses nyatanya memakai izin host karena clone berbagi
 * identitas dengan G'Oclone; jadi izin host inilah yang menentukan.
 * Kelompok paling sensitif (SMS, riwayat panggilan, kalender,
 * akun, sensor tubuh, telepon) tidak pernah diminta otomatis;
 * bila clone membutuhkannya, pengguna mengizinkan manual di
 * Pengaturan. Akses kelola semua file juga tetap manual.
 */
final class Permissions {

    private static final int REQUEST_NOTIFICATION = 41;
    private static final int REQUEST_CLONE = 42;
    private static final int REQUEST_IMPORTANT = 43;
    private static final String KEY_IMPORTANT_ASKED = "important_permissions_asked";
    private static final String KEY_NOTIFICATION_ASKED = "notification_asked";

    private static Runnable pendingLaunch;

    private Permissions() {
    }

    /** Minta izin notifikasi sekali di awal, dengan alasan jelas. */
    static void maybeRequestNotification(Activity activity, Theme theme) {
        if (Build.VERSION.SDK_INT < 33) return;
        if (activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;
        if (Theme.prefs(activity).getBoolean(KEY_NOTIFICATION_ASKED, false)) return;
        // Tandai sebelum dialog tampil: ditolak atau dibatalkan,
        // tidak diminta lagi mengganggu di pembukaan berikutnya.
        Theme.prefs(activity).edit()
                .putBoolean(KEY_NOTIFICATION_ASKED, true).apply();
        M3.dialog(activity, theme, "Izinkan notifikasi?",
                M3.body(activity, theme,
                        "Notifikasi clone, misalnya pesan masuk, tampil "
                                + "atas nama G'Oclone. Izinkan agar pesan "
                                + "clone tidak terlewat. Kamu bisa "
                                + "mengubahnya kapan pun di Pengaturan."),
                "Izinkan", null,
                () -> activity.requestPermissions(
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        REQUEST_NOTIFICATION));
    }


    /** Popup izin penting sekali saat pertama kali install:
     *  media, mikrofon, kamera, lokasi. */
    static void maybeRequestImportant(Activity activity, Theme theme) {
        if (Theme.prefs(activity).getBoolean(KEY_IMPORTANT_ASKED, false)) return;
        Theme.prefs(activity).edit()
                .putBoolean(KEY_IMPORTANT_ASKED, true).apply();
        java.util.List<String> wanted = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) {
            wanted.add(Manifest.permission.READ_MEDIA_IMAGES);
            wanted.add(Manifest.permission.READ_MEDIA_VIDEO);
            wanted.add(Manifest.permission.READ_MEDIA_AUDIO);
        } else {
            wanted.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        wanted.add(Manifest.permission.RECORD_AUDIO);
        wanted.add(Manifest.permission.CAMERA);
        wanted.add(Manifest.permission.ACCESS_FINE_LOCATION);
        wanted.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        java.util.List<String> missing = new ArrayList<>();
        for (String permission : wanted) {
            if (activity.checkSelfPermission(permission)
                    != PackageManager.PERMISSION_GRANTED) {
                missing.add(permission);
            }
        }
        if (missing.isEmpty()) return;
        M3.dialog(activity, theme, "Izin penting",
                M3.body(activity, theme,
                        "Aplikasi clone membutuhkan izin media, "
                                + "mikrofon, kamera, dan lokasi agar "
                                + "berfungsi normal. Izin diberikan ke "
                                + "G'Oclone dan berlaku untuk semua "
                                + "aplikasi clone di dalamnya. Kamu bisa "
                                + "mengubahnya kapan pun di Pengaturan."),
                "Izinkan", null,
                () -> activity.requestPermissions(
                        missing.toArray(new String[0]),
                        REQUEST_IMPORTANT),
                () -> { }, "Lewati");
    }

    /**
     * Sebelum clone dibuka: minta izin relevan yang dideklarasikan
     * aplikasi clone itu dan belum diberikan ke G'Oclone, dengan
     * penjelasan izin berlaku untuk semua clone. Ditolak atau
     * dilewati, clone tetap dibuka.
     */
    static void beforeLaunch(Activity activity, Theme theme,
                             String label, String packageName,
                             Runnable launch) {
        List<String> missing = missingPermissions(activity, packageName);
        if (missing.isEmpty()) {
            launch.run();
            return;
        }
        // Sudah pernah ditanyakan untuk paket dan set izin yang sama:
        // jangan popup lagi tiap membuka clone. Izin yang sudah
        // diberikan tidak masuk daftar missing; yang ditolak atau
        // tidak bisa diberikan sistem tidak ditanyakan berulang.
        String askedKey = "perm_asked_" + packageName;
        String askedValue = String.join(",", missing);
        if (askedValue.equals(
                Theme.prefs(activity).getString(askedKey, ""))) {
            launch.run();
            return;
        }
        Theme.prefs(activity).edit()
                .putString(askedKey, askedValue).apply();
        StringBuilder names = new StringBuilder();
        for (String permission : missing) {
            if (names.length() > 0) names.append(", ");
            names.append(displayName(permission));
        }
        pendingLaunch = launch;
        SpannableStringBuilder message = new SpannableStringBuilder(
                "Aplikasi Clone ini membutuhkan izin :\n\n");
        int boldStart = message.length();
        message.append(names).append(".");
        message.setSpan(new StyleSpan(Typeface.BOLD), boldStart,
                message.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        message.append("\n\nJika izin diberikan ke G'Oclone ini "
                + "berlaku untuk semua aplikasi clone di "
                + "dalamnya, jadi jika ada aplikasi lain "
                + "yang membutuh izin yang sama maka kamu "
                + "tidak perlu mengaktifkan nya lagi.\n"
                + "Lewati bila tidak mau memberikan izin, "
                + "aplikasi clone tetap bisa dibuka.");
        TextView messageView = M3.body(activity, theme, "");
        messageView.setText(message);
        M3.dialog(activity, theme, "Izin untuk " + label, messageView,
                "Izinkan", null,
                () -> activity.requestPermissions(
                        missing.toArray(new String[0]), REQUEST_CLONE),
                () -> {
                    // Dilewati: clone tetap dibuka.
                    pendingLaunch = null;
                    launch.run();
                }, "Lewati");
    }

    /** Hasil permintaan izin clone: clone dibuka apa pun hasilnya. */
    static void handleResult(int requestCode) {
        if (requestCode != REQUEST_CLONE) return;
        Runnable launch = pendingLaunch;
        pendingLaunch = null;
        if (launch != null) launch.run();
    }

    private static List<String> missingPermissions(Activity activity,
                                                   String packageName) {
        List<String> missing = new ArrayList<>();
        try {
            PackageInfo info = activity.getPackageManager()
                    .getPackageInfo(packageName,
                            PackageManager.GET_PERMISSIONS);
            if (info.requestedPermissions == null) return missing;
            for (String permission : info.requestedPermissions) {
                if (!ALLOWED.contains(permission)) continue;
                if (missing.contains(permission)) continue;
                if (activity.checkSelfPermission(permission)
                        != PackageManager.PERMISSION_GRANTED) {
                    missing.add(permission);
                }
            }
        } catch (Throwable ignored) {
            // Package tidak terbaca: jangan halangi clone dibuka.
            return new ArrayList<>();
        }
        return missing;
    }

    /** Izin yang boleh diminta kontekstual. Dibangun sekali,
     *  bukan map baru tiap clone dibuka. */
    private static final java.util.Set<String> ALLOWED =
            allowedPermissions();

    private static java.util.Set<String> allowedPermissions() {
        java.util.Set<String> allowed = new java.util.HashSet<>();
        allowed.add(Manifest.permission.CAMERA);
        allowed.add(Manifest.permission.RECORD_AUDIO);
        allowed.add(Manifest.permission.ACCESS_FINE_LOCATION);
        allowed.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        allowed.add(Manifest.permission.READ_CONTACTS);
        if (Build.VERSION.SDK_INT >= 33) {
            allowed.add(Manifest.permission.READ_MEDIA_IMAGES);
            allowed.add(Manifest.permission.READ_MEDIA_VIDEO);
            allowed.add(Manifest.permission.READ_MEDIA_AUDIO);
            allowed.add(Manifest.permission.POST_NOTIFICATIONS);
            allowed.add(Manifest.permission.NEARBY_WIFI_DEVICES);
        } else {
            allowed.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        if (Build.VERSION.SDK_INT <= 28) {
            allowed.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        }
        if (Build.VERSION.SDK_INT >= 31) {
            allowed.add(Manifest.permission.BLUETOOTH_CONNECT);
            allowed.add(Manifest.permission.BLUETOOTH_SCAN);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            allowed.add(Manifest.permission.ACTIVITY_RECOGNITION);
        }
        return allowed;
    }

    private static String displayName(String permission) {
        switch (permission) {
            case Manifest.permission.CAMERA:
                return "kamera";
            case Manifest.permission.RECORD_AUDIO:
                return "mikrofon";
            case Manifest.permission.ACCESS_FINE_LOCATION:
                return "lokasi persis";
            case Manifest.permission.ACCESS_COARSE_LOCATION:
                return "lokasi perkiraan";
            case Manifest.permission.READ_CONTACTS:
                return "kontak";
            case Manifest.permission.READ_MEDIA_IMAGES:
                return "foto";
            case Manifest.permission.READ_MEDIA_VIDEO:
                return "video";
            case Manifest.permission.READ_MEDIA_AUDIO:
                return "audio";
            case Manifest.permission.READ_EXTERNAL_STORAGE:
                return "file dan media";
            case Manifest.permission.WRITE_EXTERNAL_STORAGE:
                return "menulis file";
            case Manifest.permission.POST_NOTIFICATIONS:
                return "notifikasi";
            case Manifest.permission.BLUETOOTH_CONNECT:
                return "perangkat Bluetooth";
            case Manifest.permission.BLUETOOTH_SCAN:
                return "memindai Bluetooth";
            case Manifest.permission.NEARBY_WIFI_DEVICES:
                return "perangkat Wi-Fi sekitar";
            case Manifest.permission.ACTIVITY_RECOGNITION:
                return "aktivitas fisik";
            default:
                return permission;
        }
    }
}
