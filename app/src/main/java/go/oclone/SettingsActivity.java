package go.oclone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.core.GmsCore;
import top.niunaijun.blackbox.core.system.user.BUserInfo;
import top.niunaijun.blackbox.entity.pm.InstallResult;

/**
 * Pengaturan: tema, layanan Google Play di ruang clone, log crash
 * lokal, dan Tentang. Basis kode versi 0.3.1 yang terbukti tidak
 * crash; perubahan hanya tombol/status layanan Google Play dan
 * log crash.
 */
public class SettingsActivity extends Activity {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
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
        try {
            BlackBoxCore.get().onBeforeMainActivityOnCreate(this);
        } catch (Throwable ignored) {
        }
        super.onCreate(savedInstanceState);
        theme = Theme.current(this);
        theme.applyTo(this);
        buildUi();
        try {
            BlackBoxCore.get().onAfterMainActivityOnCreate(this);
        } catch (Throwable ignored) {
        }
        refreshGmsStatus();
        refreshLogStatus();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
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

    /**
     * Tombol layanan Google Play dibuat ulang: tinggi dan padding
     * longgar agar teks tidak terpotong di bawah, tetap flat biru,
     * target sentuh jauh di atas 48dp.
     */
    private Button gmsButton() {
        Button button = new Button(this);
        button.setText("Pasang layanan Google Play");
        button.setTextSize(15);
        button.setTextColor(theme.onPrimaryContainer);
        button.setMinHeight(dp(72));
        button.setMinimumHeight(dp(72));
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(20), dp(18), dp(20), dp(18));
        button.setIncludeFontPadding(true);
        button.setLineSpacing(0, 1.2f);
        button.setAllCaps(false);
        Theme.flat(button);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.primaryContainer);
        bg.setCornerRadius(dp(28));
        button.setBackground(bg);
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
        gmsButton = gmsButton();
        gmsButton.setEnabled(false);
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
        gmsProgress = Theme.loadingIndicator(this, theme.primary);
        gmsProgress.setVisibility(View.GONE);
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

        // --- Log crash ---
        root.addView(sectionTitle("Log crash"));
        root.addView(body("Hanya mencatat proses yang mental kembali, "
                + "crash, atau force close. Tersimpan lokal di perangkat "
                + "ini dan tidak dikirim ke mana pun. Nonaktif secara "
                + "bawaan. Mematikan opsi ini menghapus log beserta "
                + "file-nya."));

        LinearLayout logRow = new LinearLayout(this);
        logRow.setOrientation(LinearLayout.HORIZONTAL);
        logRow.setGravity(Gravity.CENTER_VERTICAL);
        logRow.setMinimumHeight(dp(48));
        TextView logLabel = new TextView(this);
        logLabel.setText("Catat log crash");
        logLabel.setTextSize(16);
        logLabel.setTextColor(theme.onSurface);
        logRow.addView(logLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch logSwitch = new Switch(this);
        logSwitch.setChecked(LogStore.isEnabled(this));
        logSwitch.setThumbTintList(ColorStateList.valueOf(theme.primary));
        logSwitch.setTrackTintList(ColorStateList.valueOf(theme.primaryContainer));
        logSwitch.setContentDescription("Catat log crash");
        logSwitch.setOnCheckedChangeListener((button, checked) -> {
            // Nyalakan: file log dibuat dan catatan crash otomatis
            // tersimpan. Matikan: log beserta file-nya terhapus.
            LogStore.setEnabled(this, checked);
            refreshLogStatus();
            toast(checked
                    ? "Log crash dinyalakan."
                    : "Log crash dimatikan dan file log dihapus.");
        });
        logRow.addView(logSwitch);
        root.addView(logRow);

        logStatus = body("");
        root.addView(logStatus);

        logPreview = new TextView(this);
        logPreview.setTextSize(12);
        logPreview.setTypeface(Typeface.MONOSPACE);
        logPreview.setTextColor(theme.onSurfaceVariant);
        logPreview.setMinLines(2);
        logPreview.setMaxLines(2);
        logPreview.setEllipsize(TextUtils.TruncateAt.END);
        GradientDrawable previewBg = new GradientDrawable();
        previewBg.setColor(theme.surfaceContainer);
        previewBg.setCornerRadius(dp(12));
        logPreview.setBackground(previewBg);
        logPreview.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        previewParams.topMargin = dp(8);
        root.addView(logPreview, previewParams);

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

    /**
     * Status terpasang diverifikasi dari daftar paket ruang clone,
     * bukan hanya isInstallGms yang bisa basi sampai aplikasi
     * dibuka ulang. Inilah yang membuat status realtime sesudah
     * pasang/hapus tanpa keluar aplikasi.
     */
    private boolean gmsActuallyInstalled(int userId) {
        try {
            if (BlackBoxCore.get().isInstallGms(userId)) return true;
        } catch (Throwable ignored) {
        }
        List<ApplicationInfo> installed =
                BlackBoxCore.get().getInstalledApplications(0, userId);
        if (installed != null) {
            for (ApplicationInfo info : installed) {
                if ("com.google.android.gms".equals(info.packageName)
                        || "com.android.vending".equals(info.packageName)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Terapkan status ke UI seketika dari hasil operasi. */
    private void applyGmsState(boolean installed, String status) {
        gmsInstalled = installed;
        gmsStatus.setText(status);
        gmsButton.setEnabled(!gmsBusy);
        gmsButton.setText(installed
                ? "Sudah terpasang"
                : "Pasang layanan Google Play");
    }

    private void refreshGmsStatus() {
        executor.execute(() -> {
            String status;
            boolean installed = false;
            try {
                installed = gmsActuallyInstalled(cloneUserId());
                status = installed
                        ? "Status: terpasang di ruang clone."
                        : "Status: belum terpasang.";
            } catch (Throwable e) {
                status = "Status tidak bisa dicek: " + e.getClass().getSimpleName()
                        + (e.getMessage() != null ? ": " + e.getMessage() : "");
            }
            final String text = status;
            final boolean done = installed;
            main.post(() -> {
                if (isFinishing() || isDestroyed() || gmsBusy) return;
                // Tetap aktif saat terpasang agar tekan lama untuk
                // menghapus bisa diterima; ketukan biasa hanya petunjuk.
                applyGmsState(done, text);
            });
        });
    }

    private void installGms() {
        gmsBusy = true;
        gmsButton.setEnabled(false);
        gmsButton.setText("Memasang…");
        gmsProgress.setVisibility(View.VISIBLE);
        gmsStatus.setText("Memasang ke ruang clone…");
        executor.execute(() -> {
            String result;
            try {
                InstallResult install = BlackBoxCore.get().installGms(cloneUserId());
                if (install != null && install.success) {
                    result = "Terpasang. Buka ulang aplikasi clone yang memerlukannya.";
                } else {
                    String msg = install != null && install.msg != null
                            ? install.msg : "alasan tidak diketahui";
                    result = "Gagal memasang: " + msg;
                }
            } catch (Throwable e) {
                result = "Gagal memasang: " + e.getClass().getSimpleName()
                        + (e.getMessage() != null ? ": " + e.getMessage() : "");
            }
            final String text = result;
            final boolean success = text.startsWith("Terpasang");
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                gmsBusy = false;
                gmsProgress.setVisibility(View.GONE);
                // Realtime: status dan tombol langsung berubah dari
                // hasil operasi, lalu diverifikasi ulang di latar.
                applyGmsState(success, text);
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
        gmsButton.setText("Menghapus…");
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
                } else {
                    result = "Penghapusan belum tuntas. Paket yang masih "
                            + "ada: " + remaining;
                }
            } catch (Throwable e) {
                result = "Gagal menghapus: " + e.getClass().getSimpleName()
                        + (e.getMessage() != null ? ": " + e.getMessage() : "");
            }
            final String text = result;
            final boolean gone = text.startsWith("Status: belum terpasang");
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                gmsBusy = false;
                gmsProgress.setVisibility(View.GONE);
                // Realtime: status dan tombol langsung berubah dari
                // hasil operasi, lalu diverifikasi ulang di latar.
                applyGmsState(!gone, text);
                refreshGmsStatus();
            });
        });
    }

    private void refreshLogStatus() {
        File file = LogStore.file(this);
        if (!LogStore.isEnabled(this)) {
            logStatus.setText("Log crash nonaktif. File log tidak ada.");
        } else if (file.exists() && file.length() > 0) {
            logStatus.setText("Ukuran file log crash: " + file.length() + " byte.");
        } else {
            logStatus.setText("Log crash aktif. Belum ada catatan crash.");
        }
        String preview = LogStore.lastLines(this, 2);
        logPreview.setText(preview.isEmpty() ? "Belum ada catatan crash." : preview);
    }

    private String appVersion() {
        try {
            PackageInfo info = getPackageManager()
                    .getPackageInfo(getPackageName(), 0);
            return info.versionName != null ? info.versionName : "-";
        } catch (Throwable e) {
            return "-";
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
