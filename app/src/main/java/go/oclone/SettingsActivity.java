package go.oclone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.method.ScrollingMovementMethod;
import android.text.method.LinkMovementMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.core.GmsCore;
import top.niunaijun.blackbox.core.system.user.BUserInfo;
import top.niunaijun.blackbox.entity.pm.InstallResult;

/**
 * Pengaturan: tema, layanan Google Play di ruang clone, log aktivitas
 * lokal, dan Tentang.
 */
public class SettingsActivity extends Activity {

    private static final int REQUEST_EXPORT_LOG = 42;

    /** Status/pasang/hapus layanan Google: bisa lama, jangan antre di UI. */
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    /** Baca/hapus/export file log, terpisah dari pekerjaan layanan Google. */
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private Theme theme;
    private TextView gmsStatus;
    private Button gmsButton;
    private ProgressBar gmsProgress;
    private TextView logStatus;
    private TextView logPreview;
    private boolean gmsInstalled;
    private boolean gmsBusy;

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        final long start = android.os.SystemClock.elapsedRealtime();
        super.onCreate(savedInstanceState);
        theme = Theme.current(this);
        theme.applyTo(this);
        buildUi();
        LogStore.logTiming(this, "Pengaturan onCreate+buildUi", start);
        // Bukti angka frame pertama tampil.
        getWindow().getDecorView().post(() ->
                LogStore.logTiming(this, "Pengaturan frame pertama", start));
        // Pekerjaan berat (status layanan Google, baca file log)
        // dimulai sesudah layar tampil, semuanya di latar belakang.
        // Membuka Pengaturan tidak boleh menunggu pekerjaan itu.
        main.post(() -> {
            refreshGmsStatus();
            refreshLogStatus();
        });
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        ioExecutor.shutdownNow();
        super.onDestroy();
    }

    private TextView sectionTitle(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(14);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setTextColor(theme.primary);
        view.setPadding(0, dp(24), 0, dp(8));
        return view;
    }

    private TextView body(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(14);
        view.setTextColor(theme.onSurfaceVariant);
        view.setLineSpacing(0, 1.3f);
        return view;
    }

    private Button tonalButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(14);
        button.setTextColor(theme.onPrimaryContainer);
        button.setMinHeight(dp(64));
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(16), dp(16), dp(16), dp(16));
        button.setSingleLine(true);
        button.setLineSpacing(0, 1.2f);
        button.setIncludeFontPadding(true);
        button.setAllCaps(false);
        Theme.flat(button);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.primaryContainer);
        bg.setCornerRadius(dp(24));
        button.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(8);
        button.setLayoutParams(params);
        return button;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(theme.background);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(32));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("Pengaturan");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(theme.onSurface);
        root.addView(title);

        // --- Tema ---
        root.addView(sectionTitle("Tema"));
        RadioGroup themeGroup = new RadioGroup(this);
        String[] themeLabels = {"Sesuai sistem", "Terang", "Gelap"};
        int currentMode = Theme.mode(this);
        for (int i = 0; i < themeLabels.length; i++) {
            RadioButton radio = new RadioButton(this);
            radio.setText(themeLabels[i]);
            radio.setTextSize(16);
            radio.setTextColor(theme.onSurface);
            radio.setMinHeight(dp(48));
            radio.setButtonTintList(ColorStateList.valueOf(theme.primary));
            radio.setId(i);
            radio.setChecked(i == currentMode);
            themeGroup.addView(radio);
        }
        themeGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == Theme.mode(this)) return;
            Theme.setMode(this, checkedId);
            LogStore.log(this, "Tema diubah ke " + themeLabels[checkedId]);
            recreate();
        });
        root.addView(themeGroup);

        // --- Layanan Google Play ---
        root.addView(sectionTitle("Layanan Google Play"));
        root.addView(body("Memasang layanan Google Play ke ruang clone. "
                + "Diperlukan aplikasi clone yang memeriksanya, misalnya WhatsApp. "
                + "Login akun Google di dalam clone tidak dijamin berhasil."));
        gmsStatus = body("Status: memeriksa…");
        gmsStatus.setPadding(0, dp(8), 0, 0);
        root.addView(gmsStatus);

        LinearLayout gmsRow = new LinearLayout(this);
        gmsRow.setOrientation(LinearLayout.HORIZONTAL);
        gmsRow.setGravity(Gravity.CENTER_VERTICAL);
        gmsButton = tonalButton("Pasang layanan Google Play");
        gmsButton.setOnClickListener(v -> {
            if (gmsBusy) return;
            if (gmsInstalled) {
                toast("Tekan lama untuk menghapus layanan Google Play "
                        + "dari ruang clone.");
            } else {
                installGms();
            }
        });
        gmsButton.setOnLongClickListener(v -> {
            if (!gmsBusy && gmsInstalled) {
                confirmUninstallGms();
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams gmsButtonParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        gmsButtonParams.topMargin = dp(8);
        gmsRow.addView(gmsButton, gmsButtonParams);
        gmsButton.setEnabled(false);
        gmsProgress = new ProgressBar(this);
        gmsProgress.setIndeterminate(true);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
            gmsProgress.setIndeterminateTintList(
                    ColorStateList.valueOf(theme.primary));
        }
        gmsProgress.setVisibility(View.VISIBLE);
        LinearLayout.LayoutParams progressParams =
                new LinearLayout.LayoutParams(dp(32), dp(32));
        progressParams.leftMargin = dp(12);
        gmsRow.addView(gmsProgress, progressParams);
        LinearLayout.LayoutParams gmsRowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        gmsRowParams.bottomMargin = dp(8);
        root.addView(gmsRow, gmsRowParams);
        TextView gmsHint = body("Tekan lama tombol di atas untuk menghapus "
                + "layanan Google Play dari ruang clone. Clone pengguna "
                + "tidak ikut terhapus.");
        gmsHint.setTextSize(12);
        root.addView(gmsHint);

        // --- Log aktivitas ---
        root.addView(sectionTitle("Log aktivitas"));
        root.addView(body("Catatan aktivitas tersimpan lokal di perangkat ini "
                + "dan tidak dikirim ke mana pun. Nonaktif secara bawaan."));

        LinearLayout logRow = new LinearLayout(this);
        logRow.setOrientation(LinearLayout.HORIZONTAL);
        logRow.setGravity(Gravity.CENTER_VERTICAL);
        logRow.setMinimumHeight(dp(48));
        TextView logLabel = new TextView(this);
        logLabel.setText("Catat log aktivitas");
        logLabel.setTextSize(16);
        logLabel.setTextColor(theme.onSurface);
        logRow.addView(logLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch logSwitch = new Switch(this);
        logSwitch.setChecked(LogStore.isEnabled(this));
        logSwitch.setThumbTintList(ColorStateList.valueOf(theme.primary));
        logSwitch.setTrackTintList(ColorStateList.valueOf(theme.primaryContainer));
        logSwitch.setContentDescription("Catat log aktivitas");
        logSwitch.setOnCheckedChangeListener((button, checked) -> {
            LogStore.setEnabled(this, checked);
            if (checked) LogStore.log(this, "Log aktivitas dinyalakan");
            refreshLogStatus();
        });
        logRow.addView(logSwitch);
        root.addView(logRow);

        logStatus = body("");
        root.addView(logStatus);

        logPreview = new TextView(this);
        logPreview.setTextSize(12);
        logPreview.setTypeface(Typeface.MONOSPACE);
        logPreview.setTextColor(theme.onSurfaceVariant);
        // Kotak log 4 baris yang dapat di-scroll; disembunyikan
        // bila opsi log dimatikan (di refreshLogStatus).
        logPreview.setMinLines(4);
        logPreview.setMaxLines(4);
        logPreview.setMovementMethod(new ScrollingMovementMethod());
        logPreview.setVerticalScrollBarEnabled(true);
        logPreview.setScrollbarFadingEnabled(false);
        logPreview.setOnTouchListener((v, event) -> {
            // Scroll di dalam kotak log tidak ikut menggeser halaman.
            v.getParent().requestDisallowInterceptTouchEvent(true);
            return false;
        });
        GradientDrawable previewBg = new GradientDrawable();
        previewBg.setColor(theme.surfaceContainer);
        previewBg.setCornerRadius(dp(12));
        logPreview.setBackground(previewBg);
        logPreview.setPadding(dp(12), dp(12), dp(12), dp(12));
        logPreview.setLineSpacing(0, 1.3f);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        previewParams.topMargin = dp(8);
        root.addView(logPreview, previewParams);

        Button exportButton = tonalButton("Export log");
        exportButton.setOnClickListener(v -> exportLog());
        root.addView(exportButton);

        Button deleteButton = tonalButton("Hapus log");
        deleteButton.setTextColor(theme.error);
        deleteButton.setOnClickListener(v -> ioExecutor.execute(() -> {
            boolean ok = LogStore.delete(this);
            main.post(() -> {
                toast(ok ? "Log dihapus." : "Log gagal dihapus.");
                refreshLogStatus();
            });
        }));
        root.addView(deleteButton);

        // --- Tentang ---
        root.addView(sectionTitle("Tentang"));
        TextView about = body("G'Oclone versi " + appVersion() + "\n"
                + "Pembuat: GREO27\n\n"
                + "Berbasis engine container MaxCloner, turunan "
                + "NewBlackbox/BlackBox, berlisensi Apache-2.0. "
                + "Antarmuka dan modifikasi oleh GREO27.\n\n"
                + "GitHub: https://github.com/GREO27");
        about.setMovementMethod(LinkMovementMethod.getInstance());
        about.setLinkTextColor(theme.primary);
        root.addView(about);

        setContentView(scroll);
    }

    private int cloneUserId() {
        List<BUserInfo> users = BlackBoxCore.get().getUsers();
        if (users == null || users.isEmpty()) {
            BlackBoxCore.get().createUser(0);
            return 0;
        }
        return users.get(0).id;
    }

    private void refreshGmsStatus() {
        if (!gmsBusy) {
            gmsProgress.setVisibility(View.VISIBLE);
            gmsButton.setEnabled(false);
        }
        final long gmsStart = android.os.SystemClock.elapsedRealtime();
        executor.execute(() -> {
            String status;
            boolean installed = false;
            try {
                installed = BlackBoxCore.get().isInstallGms(cloneUserId());
                status = installed
                        ? "Status: terpasang di ruang clone."
                        : "Status: belum terpasang.";
            } catch (Throwable e) {
                status = "Status tidak bisa dicek: " + e.getClass().getSimpleName()
                        + (e.getMessage() != null ? ": " + e.getMessage() : "");
            }
            LogStore.logTiming(this, "Pengaturan status layanan Google", gmsStart);
            final String text = status;
            final boolean done = installed;
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                gmsInstalled = done;
                if (!gmsBusy) gmsProgress.setVisibility(View.GONE);
                gmsStatus.setText(text);
                // Tetap aktif saat terpasang agar tekan lama untuk
                // menghapus bisa diterima; ketukan biasa hanya petunjuk.
                gmsButton.setEnabled(!gmsBusy);
                gmsButton.setText(done
                        ? "Sudah terpasang"
                        : "Pasang layanan Google Play");
            });
        });
    }

    private void installGms() {
        gmsBusy = true;
        gmsButton.setEnabled(false);
        gmsProgress.setVisibility(View.VISIBLE);
        gmsStatus.setText("Memasang ke ruang clone…");
        executor.execute(() -> {
            String result;
            try {
                InstallResult install = BlackBoxCore.get().installGms(cloneUserId());
                if (install != null && install.success) {
                    result = "Terpasang. Buka ulang aplikasi clone yang memerlukannya.";
                    LogStore.log(this, "Layanan Google Play dipasang ke ruang clone");
                } else {
                    String msg = install != null && install.msg != null
                            ? install.msg : "alasan tidak diketahui";
                    result = "Gagal memasang: " + msg;
                    LogStore.log(this, "Gagal memasang layanan Google Play: " + msg);
                }
            } catch (Throwable e) {
                result = "Gagal memasang: " + e.getClass().getSimpleName()
                        + (e.getMessage() != null ? ": " + e.getMessage() : "");
                LogStore.log(this, "Gagal memasang layanan Google Play: " + result);
            }
            final String text = result;
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                gmsBusy = false;
                gmsProgress.setVisibility(View.GONE);
                gmsStatus.setText(text);
                refreshGmsStatus();
            });
        });
    }

    private void confirmUninstallGms() {
        new AlertDialog.Builder(this, theme.dialogTheme())
                .setTitle("Hapus layanan Google Play?")
                .setMessage("Paket layanan Google Play akan dihapus dari "
                        + "ruang clone. Clone pengguna dan datanya tidak "
                        + "ikut terhapus. Aplikasi clone yang memerlukannya "
                        + "dapat menampilkan peringatan lagi.")
                .setPositiveButton("Hapus", (dialog, which) -> uninstallGms())
                .setNegativeButton("Batal", null)
                .show();
    }

    private void uninstallGms() {
        gmsBusy = true;
        gmsButton.setEnabled(false);
        gmsProgress.setVisibility(View.VISIBLE);
        gmsStatus.setText("Menghapus dari ruang clone…");
        executor.execute(() -> {
            String result;
            try {
                int userId = cloneUserId();
                // API engine: menghapus semua paket GOOGLE_SERVICE dan
                // GOOGLE_APP dari ruang clone, bukan clone pengguna.
                boolean removed = BlackBoxCore.get().uninstallGms(userId);
                List<String> remaining = new ArrayList<>();
                List<ApplicationInfo> installed =
                        BlackBoxCore.get().getInstalledApplications(0, userId);
                if (installed != null) {
                    for (ApplicationInfo info : installed) {
                        if (GmsCore.isGoogleAppOrService(info.packageName)) {
                            remaining.add(info.packageName);
                        }
                    }
                }
                if (removed && remaining.isEmpty()) {
                    result = "Status: belum terpasang. Layanan Google Play "
                            + "sudah dihapus dari ruang clone.";
                    LogStore.log(this,
                            "Layanan Google Play dihapus dari ruang clone");
                } else {
                    result = "Penghapusan belum tuntas. Paket yang masih "
                            + "ada: " + remaining;
                    LogStore.log(this, "Penghapusan layanan Google Play "
                            + "belum tuntas, tersisa: " + remaining);
                }
            } catch (Throwable e) {
                result = "Gagal menghapus: " + e.getClass().getSimpleName()
                        + (e.getMessage() != null ? ": " + e.getMessage() : "");
                LogStore.log(this,
                        "Gagal menghapus layanan Google Play: " + result);
            }
            final String text = result;
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                gmsBusy = false;
                gmsProgress.setVisibility(View.GONE);
                gmsStatus.setText(text);
                refreshGmsStatus();
            });
        });
    }

    /**
     * Status dan pratinjau log dibaca di latar belakang. Di v0.3.2
     * pembacaan ini berjalan di thread utama saat Pengaturan dibuka
     * (seluruh file log + 100 baris ke kotak teks) dan membuat layar
     * tidak ada tanggapan. Sekarang layar tampil dulu dengan teks
     * memuat, hasilnya menyusul.
     */
    private void refreshLogStatus() {
        boolean enabled = LogStore.isEnabled(this);
        logPreview.setVisibility(enabled ? View.VISIBLE : View.GONE);
        if (enabled) logPreview.setText("Memuat catatan log…");
        logStatus.setText("Memeriksa file log…");
        final long logStart = android.os.SystemClock.elapsedRealtime();
        ioExecutor.execute(() -> {
            File file = LogStore.file(this);
            long size = file.exists() ? file.length() : 0;
String preview = enabled ? truncateLines(LogStore.lastLines(this, 20)) : "";
            LogStore.logTiming(this, "Pengaturan pratinjau log", logStart);
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                logStatus.setText(size > 0
                        ? "Ukuran file log: " + size + " byte."
                        : "Belum ada catatan log.");
                boolean nowEnabled = LogStore.isEnabled(this);
                logPreview.setVisibility(nowEnabled ? View.VISIBLE : View.GONE);
                if (nowEnabled) {
                    logPreview.setText(preview.isEmpty()
                            ? "Belum ada catatan." : preview);
                    // Mulai dari baris terakhir.
                    logPreview.post(() -> {
                        if (logPreview.getLayout() != null) {
                            int y = logPreview.getLayout().getLineTop(
                                    logPreview.getLineCount())
                                    - logPreview.getHeight();
                            logPreview.scrollTo(0, Math.max(0, y));
                        }
                    });
                }
            });
        });
    }

    /** Batasi panjang baris pratinjau agar pengukuran teks di thread
     * utama ringan (100 baris panjang di ScrollView bersarang ikut
     * dicurigai pada ANR v0.3.3). */
    private static String truncateLines(String text) {
        if (text == null || text.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String line : text.split("\n")) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(line.length() > 120 ? line.substring(0, 120) + "…" : line);
        }
        return sb.toString();
    }

    private static String cachedVersion;

    private String appVersion() {
        if (cachedVersion != null) return cachedVersion;
        try {
            PackageInfo info = getPackageManager()
                    .getPackageInfo(getPackageName(), 0);
            cachedVersion = info.versionName != null ? info.versionName : "-";
            return cachedVersion;
        } catch (Throwable e) {
            return "-";
        }
    }

    private void exportLog() {
        File file = LogStore.file(this);
        if (!file.exists() || file.length() == 0) {
            toast("Log masih kosong, tidak ada yang diexport.");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TITLE, "goclone-log.txt");
        startActivityForResult(intent, REQUEST_EXPORT_LOG);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_EXPORT_LOG || resultCode != RESULT_OK || data == null) {
            return;
        }
        Uri uri = data.getData();
        if (uri == null) return;
        ioExecutor.execute(() -> {
            boolean ok = false;
            try (InputStream in = new FileInputStream(LogStore.file(this));
                 OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out != null) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) > 0) {
                        out.write(buffer, 0, read);
                    }
                    ok = true;
                }
            } catch (Throwable ignored) {
            }
            final boolean success = ok;
            main.post(() -> toast(success
                    ? "Log diexport."
                    : "Export log gagal."));
        });
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
