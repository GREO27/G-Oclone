package go.oclone;

import android.content.Context;
import android.os.SystemClock;

import java.io.File;
import java.io.BufferedReader;
import java.io.RandomAccessFile;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.ArrayDeque;
import java.util.Locale;

/**
 * Log aktivitas lokal. Bawaan mati, hanya file di penyimpanan internal
 * aplikasi, tidak ada upload ke mana pun. Export dan hapus dari
 * halaman Pengaturan.
 */
final class LogStore {

    static final String KEY_ENABLED = "activity_log_enabled";
    private static final String FILE_NAME = "activity.log";
    private static final long MAX_BYTES = 512 * 1024;

    /** Penulisan log selalu di thread latar: log() tidak pernah
     * memblokir thread utama (file IO + synchronized di UI thread
     * ikut dicurigai pada ANR Pengaturan v0.3.3). */
    private static final java.util.concurrent.ExecutorService WRITER =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    private LogStore() {
    }

    /** Catatan waktu tahap (ms) untuk bukti angka saat uji. */
    static void logTiming(Context context, String label, long startElapsedMs) {
        if (!isEnabled(context)) return;
        log(context, "WAKTU " + label + ": "
                + (SystemClock.elapsedRealtime() - startElapsedMs) + " ms");
    }

    static boolean isEnabled(Context context) {
        return Theme.prefs(context).getBoolean(KEY_ENABLED, false);
    }

    static void setEnabled(Context context, boolean enabled) {
        Theme.prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    static File file(Context context) {
        return new File(context.getFilesDir(), FILE_NAME);
    }

    static void log(Context context, String event) {
        if (!isEnabled(context)) return;
        final Context app = context.getApplicationContext();
        WRITER.execute(() -> write(app, event));
    }

    private static synchronized void write(Context context, String event) {
        try {
            File file = file(context);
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
     * Baris log terakhir, untuk pratinjau di Pengaturan. Hanya ekor
     * file yang dibaca (maksimal 64 KB terakhir), bukan seluruh file,
     * agar membuka Pengaturan tidak berat. Tetap panggil dari latar
     * belakang, bukan thread utama.
     */
    static String lastLines(Context context, int count) {
        File file = file(context);
        if (!file.exists() || file.length() == 0) return "";
        ArrayDeque<String> tail = new ArrayDeque<>();
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long length = raf.length();
            long start = Math.max(0, length - 64 * 1024);
            raf.seek(start);
            if (start > 0) raf.readLine(); // buang baris terpotong
            String line;
            while ((line = raf.readLine()) != null) {
                // RandomAccessFile membaca byte; log kita ASCII/UTF-8
                // sederhana, kembalikan ke UTF-8 agar tidak rusak.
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
        File file = file(context);
        return !file.exists() || file.delete();
    }
}
