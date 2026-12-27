package go.oclone;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.method.LinkMovementMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.progressindicator.CircularProgressIndicator;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.core.system.user.BUserInfo;
import top.niunaijun.blackbox.entity.pm.InstallResult;

/**
 * Pengaturan: tema, layanan Google Play di ruang clone, log aktivitas
 * lokal, dan Tentang.
 */
public class SettingsActivity extends Activity {

    private static final int REQUEST_EXPORT_LOG = 42;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private Theme theme;
    private TextView gmsStatus;
    private Button gmsButton;
    private CircularProgressIndicator gmsProgress;
    private TextView logStatus;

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

    private Button tonalButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(14);
        button.setTextColor(theme.onPrimaryContainer);
        button.setMinHeight(dp(48));
        button.setAllCaps(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.primaryContainer);
        bg.setCornerRadius(dp(24));
        button.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(8);
        button.setLayoutParams(params);
        return button;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(theme.background);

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
        root.addView(body("Ruang clone awalnya tidak punya layanan Google Play. "
                + "Aplikasi clone seperti WhatsApp memeriksanya di dalam ruang clone, "
                + "jadi muncul notifikasi bahwa layanan itu tidak ada, walaupun di HP "
                + "sebenarnya ada. Pasang layanan Google Play ke ruang clone agar "
                + "pemeriksaan itu lolos. Login Google di dalam clone tetap tidak "
                + "dijamin berhasil."));
        gmsStatus = body("");
        gmsStatus.setPadding(0, dp(8), 0, 0);
        root.addView(gmsStatus);

        LinearLayout gmsRow = new LinearLayout(this);
        gmsRow.setOrientation(LinearLayout.HORIZONTAL);
        gmsRow.setGravity(Gravity.CENTER_VERTICAL);
        gmsButton = tonalButton("Pasang layanan Google Play");
        gmsButton.setOnClickListener(v -> installGms());
        LinearLayout.LayoutParams gmsButtonParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        gmsButtonParams.topMargin = dp(8);
        gmsRow.addView(gmsButton, gmsButtonParams);
        gmsProgress = new CircularProgressIndicator(this);
        gmsProgress.setIndeterminate(true);
        gmsProgress.setIndicatorColor(theme.primary);
        gmsProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams =
                new LinearLayout.LayoutParams(dp(32), dp(32));
        progressParams.leftMargin = dp(12);
        gmsRow.addView(gmsProgress, progressParams);
        root.addView(gmsRow);

        // --- Log aktivitas ---
        root.addView(sectionTitle("Log aktivitas"));
        root.addView(body("Mencatat aktivitas G'Oclone ke file lokal di HP ini. "
                + "Tidak dikirim ke mana pun. Bawaan mati."));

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

        Button exportButton = tonalButton("Export log");
        exportButton.setOnClickListener(v -> exportLog());
        root.addView(exportButton);

        Button deleteButton = tonalButton("Hapus log");
        deleteButton.setTextColor(theme.error);
        deleteButton.setOnClickListener(v -> {
            boolean ok = LogStore.delete(this);
            toast(ok ? "Log dihapus." : "Log gagal dihapus.");
            refreshLogStatus();
        });
        root.addView(deleteButton);

        // --- Tentang ---
        root.addView(sectionTitle("Tentang"));
        TextView about = body("G'Oclone versi 0.2\n"
                + "Pembuat: GREO27\n\n"
                + "Source yang dipakai: engine container MaxCloner, turunan "
                + "NewBlackbox/BlackBox, lisensi Apache-2.0. UI dan modifikasi "
                + "oleh GREO27.\n\n"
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
        executor.execute(() -> {
            String status;
            boolean installed = false;
            try {
                installed = BlackBoxCore.get().isInstallGms(cloneUserId());
                status = installed
                        ? "Status: sudah terpasang di ruang clone."
                        : "Status: belum terpasang di ruang clone.";
            } catch (Throwable e) {
                status = "Status tidak bisa dicek: " + e.getClass().getSimpleName()
                        + (e.getMessage() != null ? ": " + e.getMessage() : "");
            }
            final String text = status;
            final boolean done = installed;
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                gmsStatus.setText(text);
                gmsButton.setEnabled(!done);
                gmsButton.setText(done
                        ? "Layanan Google Play sudah terpasang"
                        : "Pasang layanan Google Play");
            });
        });
    }

    private void installGms() {
        gmsButton.setEnabled(false);
        gmsProgress.setVisibility(View.VISIBLE);
        gmsStatus.setText("Memasang layanan Google Play ke ruang clone…");
        executor.execute(() -> {
            String result;
            try {
                InstallResult install = BlackBoxCore.get().installGms(cloneUserId());
                if (install != null && install.success) {
                    result = "Layanan Google Play terpasang di ruang clone. "
                            + "Buka ulang clone WhatsApp-nya.";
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
                gmsProgress.setVisibility(View.GONE);
                gmsStatus.setText(text);
                refreshGmsStatus();
            });
        });
    }

    private void refreshLogStatus() {
        File file = LogStore.file(this);
        if (file.exists() && file.length() > 0) {
            logStatus.setText("File log: " + file.length() + " byte.");
        } else {
            logStatus.setText("File log masih kosong.");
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
        executor.execute(() -> {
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
