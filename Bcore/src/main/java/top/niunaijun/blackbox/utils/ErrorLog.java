package top.niunaijun.blackbox.utils;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import top.niunaijun.blackbox.app.BActivityThread;

/** Pencatat error lokal, bawaan mati. Aktif bila file penanda ada. */
public class ErrorLog {
    private static final String DIR =
            "/storage/emulated/0/Android/data/go.oclone/files/blackbox/logs";

    public static boolean enabled() {
        return new File(DIR, "error_log_enabled").exists();
    }

    public static synchronized void logText(String where, String text) {
        if (!enabled()) return;
        try {
            File dir = new File(DIR);
            if (!dir.exists()) dir.mkdirs();
            String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",
                    Locale.US).format(new Date());
            FileWriter writer = new FileWriter(
                    new File(dir, "error.log"), true);
            writer.write(time + " [" + where + "] " + text + "\n");
            writer.close();
        } catch (Throwable ignored) {
        }
    }

    public static synchronized void log(String where, Throwable error) {
        if (!enabled()) return;
        try {
            File dir = new File(DIR);
            if (!dir.exists()) dir.mkdirs();
            String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",
                    Locale.US).format(new Date());
            FileWriter writer = new FileWriter(
                    new File(dir, "error.log"), true);
            writer.write(time + " [" + where + "] package="
                    + BActivityThread.getAppPackageName()
                    + " user=" + BActivityThread.getUserId()
                    + " error=" + error
                    + " cause=" + (error == null ? null
                            : error.getCause()) + "\n");
            writer.close();
        } catch (Throwable ignored) {
        }
    }
}
