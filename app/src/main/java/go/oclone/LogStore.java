package go.oclone;

import android.content.Context;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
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

    private LogStore() {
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

    static synchronized void log(Context context, String event) {
        if (!isEnabled(context)) return;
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

    static boolean delete(Context context) {
        File file = file(context);
        return !file.exists() || file.delete();
    }
}
