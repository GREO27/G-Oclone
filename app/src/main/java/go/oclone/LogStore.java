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
 * Satu sumber kebenaran dengan pencatat bawaan engine
 * (CrashMonitor): toggle ini yang menentukan pencatat bawaan
 * aktif atau tidak, dan keduanya menulis ke folder yang sama,
 * Android/data/go.oclone/files/crash_log/ (getExternalFilesDir).
 *
 * Toggle dinyalakan: folder log dibuat dan catatan crash ditulis
 * ke folder itu. Toggle dimatikan: pencatat berhenti dan log
 * beserta file-nya dihapus. Tidak dikirim ke mana pun.
 */
final class LogStore {

    static final String KEY_ENABLED = "crash_log_enabled";
    private static final String OLD_KEY_ENABLED = "activity_log_enabled";
    private static final String DIR_NAME = "crash_log";
    private static final String OLD_FILE_NAME2 = "crash.log";
    private static final String OLD_DIR_NAME = "crash_logs";
    private static final String OLD_FILE_NAME = "activity.log";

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
            File dir = dir(context);
            if (!dir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
            }
            // Pindahkan log lama ke folder baru, lalu bersihkan
            // path lama agar tidak ada dua pencatat berjalan.
            moveInto(new File(context.getFilesDir(), OLD_DIR_NAME), dir);
            File oldExternal = oldExternalFile(context);
            if (oldExternal.exists()) {
                //noinspection ResultOfMethodCallIgnored
                oldExternal.renameTo(new File(dir, OLD_FILE_NAME2));
            }
            deleteFile(new File(context.getFilesDir(), OLD_FILE_NAME));
            deleteFile(new File(context.getFilesDir(), OLD_FILE_NAME2));
        } else {
            delete(context);
        }
    }

    /** Android/data/go.oclone/files/crash_log/ */
    static File dir(Context context) {
        File external = context.getExternalFilesDir(null);
        if (external == null) external = context.getFilesDir();
        return new File(external, DIR_NAME);
    }

    private static File oldExternalFile(Context context) {
        File external = context.getExternalFilesDir(null);
        if (external == null) external = context.getFilesDir();
        return new File(external, OLD_FILE_NAME2);
    }

    /** Total ukuran semua file log di folder crash_log. */
    static long totalBytes(Context context) {
        long total = 0;
        File[] files = dir(context).listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isFile()) total += file.length();
            }
        }
        return total;
    }

    private static void moveInto(File fromDir, File toDir) {
        File[] files = fromDir.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isFile()) {
                    File target = new File(toDir, file.getName());
                    if (!target.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        file.renameTo(target);
                    }
                }
            }
        }
        deleteTree(fromDir);
    }

    private static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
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
            File dir = dir(context);
            if (!dir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
            }
            String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)
                    .format(new Date());
            File file = new File(dir, "crash_" + stamp + ".log");
            String readable = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                    .format(new Date());
            try (FileWriter writer = new FileWriter(file, true)) {
                writer.write(readable + "  " + event + "\n");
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
        File file = null;
        File[] files = dir(context).listFiles();
        if (files != null) {
            for (File candidate : files) {
                if (candidate.isFile() && candidate.length() > 0
                        && (file == null
                        || candidate.lastModified() > file.lastModified())) {
                    file = candidate;
                }
            }
        }
        if (file == null) return "";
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
        deleteTree(dir(context));
        // Bersihkan juga log lama di path internal dan file lama.
        deleteTree(new File(context.getFilesDir(), OLD_DIR_NAME));
        deleteFile(oldExternalFile(context));
        deleteFile(new File(context.getFilesDir(), OLD_FILE_NAME));
        deleteFile(new File(context.getFilesDir(), OLD_FILE_NAME2));
        return !dir(context).exists();
    }

    private static boolean deleteFile(File file) {
        return !file.exists() || file.delete();
    }
}
