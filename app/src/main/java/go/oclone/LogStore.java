package go.oclone;

import android.content.Context;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * Log crash lokal. Bawaan mati. Hanya mencatat proses yang mental
 * kembali, crash, atau force close; aktivitas biasa dan catatan
 * waktu tidak dicatat.
 *
 * Toggle dinyalakan: file log dibuat dan catatan crash ditulis ke
 * file itu. Toggle dimatikan: log beserta file-nya dihapus.
 *
 * File disimpan di Android/data/go.oclone/files/crash.log
 * (getExternalFilesDir) agar mudah diakses pengguna, bukan di path
 * internal /data/user/. Tidak dikirim ke mana pun.
 */
final class LogStore {

    static final String KEY_ENABLED = "crash_log_enabled";
    private static final String OLD_KEY_ENABLED = "activity_log_enabled";
    private static final String FILE_NAME = "crash.log";
    private static final String OLD_FILE_NAME = "activity.log";
    private static final long MAX_BYTES = 512 * 1024;

    private static boolean handlerInstalled;

    private LogStore() {
    }

    static boolean isEnabled(Context context) {
        return Theme.prefs(context).getBoolean(KEY_ENABLED, false);
    }

    /**
     * Nyalakan: file log langsung dibuat agar catatan crash otomatis
     * tersimpan. Matikan: log beserta file-nya dihapus.
     */
    static void setEnabled(Context context, boolean enabled) {
        Theme.prefs(context).edit()
                .putBoolean(KEY_ENABLED, enabled)
                .remove(OLD_KEY_ENABLED)
                .apply();
        if (enabled) {
            try {
                File file = file(context);
                File parent = file.getParentFile();
                if (parent != null && !parent.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    parent.mkdirs();
                }
                // Pindahkan log lama dari path internal bila ada, lalu
                // bersihkan path internalnya.
                File internal = internalFile(context);
                if (internal.exists() && !file.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    internal.renameTo(file);
                }
                if (!file.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    file.createNewFile();
                }
            } catch (IOException ignored) {
            }
            deleteFile(internalFile(context));
            deleteFile(new File(context.getFilesDir(), OLD_FILE_NAME));
        } else {
            delete(context);
        }
    }

    /** Android/data/go.oclone/files/crash.log */
    static File file(Context context) {
        File dir = context.getExternalFilesDir(null);
        if (dir == null) dir = context.getFilesDir();
        return new File(dir, FILE_NAME);
    }

    /** Lokasi lama di path internal, hanya untuk dibersihkan. */
    private static File internalFile(Context context) {
        return new File(context.getFilesDir(), FILE_NAME);
    }

    /**
     * Pasang penangkap crash/force close proses host. Catatan ditulis
     * sinkron sebelum handler bawaan dijalankan, karena proses akan
     * mati. Hanya menulis bila toggle log crash menyala.
     */
    static synchronized void installCrashHandler(Context context) {
        if (handlerInstalled) return;
        handlerInstalled = true;
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                if (isEnabled(app)) {
                    writeNow(app, "Crash/force close di thread "
                            + thread.getName() + ": " + stackTrace(error));
                }
            } catch (Throwable ignored) {
            }
            if (previous != null) {
                previous.uncaughtException(thread, error);
            }
        });
    }

    /** Catat proses mental kembali / gagal dibuka. */
    static void logCrash(Context context, String event) {
        if (!isEnabled(context)) return;
        final Context app = context.getApplicationContext();
        // Penulisan di latar belakang agar tidak memblokir UI.
        new Thread(() -> writeNow(app, event), "crash-log").start();
    }

    private static String stackTrace(Throwable error) {
        StringWriter sw = new StringWriter();
        error.printStackTrace(new PrintWriter(sw));
        return sw.toString().trim();
    }

    private static synchronized void writeNow(Context context, String event) {
        try {
            File file = file(context);
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            if (file.exists() && file.length() > MAX_BYTES) {
                // Jaga ukuran: mulai ulang file bila sudah terlalu besar.
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
            String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                    .format(new Date());
            try (FileWriter writer = new FileWriter(file, true)) {
                writer.write(stamp + "  " + event + "\n");
            }
        } catch (IOException ignored) {
            // Log tidak boleh mengganggu fungsi utama.
        }
    }

    /**
     * Baris log terakhir untuk pratinjau di Pengaturan. Hanya ekor
     * file yang dibaca (maksimal 64 KB terakhir).
     */
    static String lastLines(Context context, int count) {
        File file = file(context);
        if (!file.exists() || file.length() == 0) return "";
        ArrayDeque<String> tail = new ArrayDeque<>();
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long length = raf.length();
            long start = Math.max(0, length - 64 * 1024);
            raf.seek(start);
            if (start > 0) raf.readLine();
            String line;
            while ((line = raf.readLine()) != null) {
                line = new String(line.getBytes("ISO-8859-1"), "UTF-8");
                if (line.trim().isEmpty()) continue;
                tail.addLast(line);
                while (tail.size() > count) tail.removeFirst();
            }
        } catch (IOException ignored) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String line : tail) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(line);
        }
        return sb.toString();
    }

    static boolean delete(Context context) {
        boolean ok = deleteFile(file(context));
        // Bersihkan juga file lama di path internal bila masih ada.
        deleteFile(internalFile(context));
        deleteFile(new File(context.getFilesDir(), OLD_FILE_NAME));
        return ok;
    }

    private static boolean deleteFile(File file) {
        return !file.exists() || file.delete();
    }
}
