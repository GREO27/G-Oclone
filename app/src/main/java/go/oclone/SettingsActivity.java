package go.oclone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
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
import android.widget.CheckBox;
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
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import top.niunaijun.blackbox.BlackBoxCore;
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
    /** Ruang berisi clone pengguna / layanan Google Play, urut menaik. */
    private List<Integer> relevantRooms = new ArrayList<>(Collections.singletonList(1));
    /** Ruang yang sudah terpasang layanan Google Play, urut menaik. */
    private List<Integer> gmsRooms = new ArrayList<>();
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

    /** Anak root selalu MATCH_PARENT x WRAP_CONTENT, tidak melar. */
    private void addToRoot(LinearLayout root, View view) {
        root.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /**
     * Tombol layanan Google Play: pill kecil di kiri sejajar judul,
     * tingginya sama
     * seperti pill nama aplikasi di halaman awal (48dp), tidak full
     * layar. Teks utuh, flat biru, target sentuh 48dp.
     */
    private Button gmsButton() {
        Button button = new Button(this);
        button.setText("Pasang layanan");
        button.setTextSize(15);
        button.setTextColor(theme.onPrimaryContainer);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(20), 0, dp(20), 0);
        button.setIncludeFontPadding(true);
        button.setSingleLine(true);
        button.setAllCaps(false);
        Theme.flat(button);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.primaryContainer);
        bg.setCornerRadius(dp(24));
        button.setBackground(bg);
        return button;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(theme.background);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(32));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("Pengaturan");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(theme.onSurface);
        addToRoot(root, title);

        // --- Tema ---
        addToRoot(root, sectionTitle("Tema"));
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
        addToRoot(root, themeGroup);

        // --- Layanan Google Play ---
        addToRoot(root, sectionTitle("Layanan Google Play"));
        addToRoot(root, body("Memasang layanan Google Play ke ruang clone. "
                + "Diperlukan aplikasi clone yang memeriksanya, misalnya WhatsApp. "
                + "Login akun Google di dalam clone tidak dijamin berhasil."));

        LinearLayout gmsRow = new LinearLayout(this);
        gmsRow.setOrientation(LinearLayout.HORIZONTAL);
        gmsRow.setGravity(Gravity.CENTER_VERTICAL);
        gmsButton = gmsButton();
        gmsButton.setEnabled(false);
        gmsButton.setOnClickListener(v -> {
            if (!gmsBusy) onInstallClicked();
        });
        gmsButton.setOnLongClickListener(v -> {
            if (gmsBusy) return false;
            onUninstallLongPressed();
            return true;
        });
        gmsRow.addView(gmsButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
        gmsProgress = Theme.loadingIndicator(this, theme.primary);
        gmsProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams =
                new LinearLayout.LayoutParams(dp(32), dp(32));
        progressParams.leftMargin = dp(12);
        gmsRow.addView(gmsProgress, progressParams);
        LinearLayout.LayoutParams gmsRowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        gmsRowParams.topMargin = dp(12);
        root.addView(gmsRow, gmsRowParams);

        // Keterangan ruang terpasang di bawah tombol, urut menaik.
        gmsStatus = body("Status: memeriksa…");
        gmsStatus.setPadding(0, dp(8), 0, 0);
        addToRoot(root, gmsStatus);
        TextView gmsHint = body("Tekan lama tombol di atas untuk menghapus "
                + "layanan Google Play dari ruang clone. Clone pengguna "
                + "tidak ikut terhapus.");
        gmsHint.setPadding(0, dp(4), 0, 0);
        addToRoot(root, gmsHint);

        // --- Log crash ---
        addToRoot(root, sectionTitle("Log crash"));
        addToRoot(root, body("Hanya mencatat proses yang mental kembali, "
                + "crash, atau force close. Tersimpan di "
                + "Android/data/go.oclone/files/crash.log dan tidak "
                + "dikirim ke mana pun. Nonaktif secara "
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
        addToRoot(root, logRow);

        logStatus = body("");
        addToRoot(root, logStatus);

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
        addToRoot(root, sectionTitle("Tentang"));
        TextView about = body("G'Oclone versi " + appVersion() + "\n"
                + "Pembuat: GREO27\n\n"
                + "Berbasis engine container MaxCloner, turunan "
                + "NewBlackbox/BlackBox, berlisensi Apache-2.0. "
                + "Antarmuka dan modifikasi oleh GREO27.\n\n"
                + "GitHub: https://github.com/GREO27");
        about.setMovementMethod(LinkMovementMethod.getInstance());
        about.setLinkTextColor(theme.primary);
        addToRoot(root, about);

        setContentView(scroll);
    }

    /** Ruang relevan yang belum terpasang layanan Google Play. */
    private List<Integer> roomsWithoutGms() {
        List<Integer> rooms = new ArrayList<>();
        for (int room : relevantRooms) {
            if (!gmsRooms.contains(room)) rooms.add(room);
        }
        return rooms;
    }

    /** Terapkan status ruang terpasang ke UI, urut menaik. */
    private void applyGmsState() {
        if (gmsRooms.isEmpty()) {
            gmsStatus.setText("Layanan belum terpasang di ruang mana pun.");
        } else {
            gmsStatus.setText("Layanan terpasang di ruang "
                    + Rooms.formatRooms(gmsRooms) + ".");
        }
        gmsButton.setEnabled(!gmsBusy);
        if (roomsWithoutGms().isEmpty()) {
            gmsButton.setText("Sudah terpasang");
        } else if (gmsRooms.isEmpty()) {
            gmsButton.setText("Pasang layanan");
        } else {
            gmsButton.setText("Pasang ke ruang lain");
        }
    }

    private void refreshGmsStatus() {
        executor.execute(() -> {
            List<Integer> relevant = new ArrayList<>();
            List<Integer> installed = new ArrayList<>();
            String error = null;
            try {
                for (int room : Rooms.existingRooms()) {
                    boolean hasClone = Rooms.hasUserClone(room, getPackageName());
                    boolean hasGms = Rooms.gmsInstalled(room);
                    if (hasClone || hasGms) relevant.add(room);
                    if (hasGms) installed.add(room);
                }
                if (relevant.isEmpty()) relevant.add(1);
            } catch (Throwable e) {
                error = e.getClass().getSimpleName()
                        + (e.getMessage() != null ? ": " + e.getMessage() : "");
            }
            final String failure = error;
            main.post(() -> {
                if (isFinishing() || isDestroyed() || gmsBusy) return;
                if (failure != null) {
                    gmsStatus.setText("Status tidak bisa dicek: " + failure);
                    gmsButton.setEnabled(true);
                    return;
                }
                relevantRooms = relevant;
                gmsRooms = installed;
                applyGmsState();
            });
        });
    }

    private void onInstallClicked() {
        List<Integer> targets = roomsWithoutGms();
        if (targets.isEmpty()) {
            toast("Layanan Google Play sudah terpasang di semua ruang. "
                    + "Tekan lama untuk menghapus.");
            return;
        }
        if (relevantRooms.size() <= 1) {
            installGmsRooms(targets);
        } else {
            showInstallPopup();
        }
    }

    private void onUninstallLongPressed() {
        if (gmsRooms.isEmpty()) {
            toast("Layanan Google Play belum terpasang di ruang mana pun.");
            return;
        }
        if (gmsRooms.size() == 1) {
            confirmUninstallGms(gmsRooms);
        } else {
            showUninstallPopup();
        }
    }

    /**
     * Popup pilihan ruang pemasangan (pilihan jamak). Ruang yang
     * sudah terpasang ditandai dan tidak bisa dipilih ulang.
     */
    private void showInstallPopup() {
        LinearLayout box = popupBox();
        box.addView(body("Pilih ruang yang akan dipasang layanan "
                + "Google Play. Setiap ruang berdiri sendiri, jadi "
                + "layanan ini dipasang per ruang.\n\n"
                + "Ruang setiap clone tertera pada keterangan di bawah "
                + "nama aplikasinya di halaman utama, misalnya "
                + "\"Ruang 1\" atau \"Ruang 2\".\n\n"
                + "Ukuran data layanan Google Play sekitar 200–500 MB "
                + "per ruang. Ukuran pastinya berbeda di setiap HP, "
                + "tergantung versi layanan Google Play yang terpasang."));
        List<CheckBox> checks = new ArrayList<>();
        for (int room : relevantRooms) {
            boolean installed = gmsRooms.contains(room);
            CheckBox check = roomCheckBox(room,
                    installed ? " (sudah terpasang)" : "");
            check.setChecked(installed);
            check.setEnabled(!installed);
            checks.add(check);
            box.addView(check);
        }
        showMaterialDialog("Pasang di ruang mana?", box, "Pasang",
                checks, () -> {
                    List<Integer> selected = selectedRooms(checks);
                    if (!selected.isEmpty()) installGmsRooms(selected);
                });
    }

    /** Popup pilihan ruang penghapusan (pilihan jamak). */
    private void showUninstallPopup() {
        LinearLayout box = popupBox();
        box.addView(body("Pilih ruang yang layanan Google Play-nya "
                + "akan dihapus.\n\n"
                + "Ruang setiap clone tertera pada keterangan di bawah "
                + "nama aplikasinya di halaman utama, misalnya "
                + "\"Ruang 1\" atau \"Ruang 2\".\n\n"
                + "Clone pengguna dan datanya tidak ikut terhapus. "
                + "Aplikasi clone yang memerlukannya dapat menampilkan "
                + "peringatan lagi."));
        List<CheckBox> checks = new ArrayList<>();
        for (int room : gmsRooms) {
            CheckBox check = roomCheckBox(room, "");
            checks.add(check);
            box.addView(check);
        }
        showMaterialDialog("Hapus dari ruang mana?", box, "Hapus",
                checks, () -> {
                    List<Integer> selected = selectedRooms(checks);
                    if (!selected.isEmpty()) uninstallGmsRooms(selected);
                });
    }

    private LinearLayout popupBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    /**
     * Dialog gaya Material 3: permukaan membulat 28dp mengikuti tema,
     * judul 24sp, isi 14sp, tombol aksi teks di kanan bawah dengan
     * target sentuh 48dp. Warna dari token tema yang kontrasnya
     * lulus WCAG AA (lihat Theme).
     */
    private void showMaterialDialog(String title, LinearLayout content,
                                    String positiveText,
                                    List<CheckBox> checks,
                                    Runnable onPositive) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(24), dp(24), dp(16));
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(theme.surfaceContainer);
        surface.setCornerRadius(dp(28));
        root.setBackground(surface);

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextSize(24);
        titleView.setTextColor(theme.onSurface);
        root.addView(titleView);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollParams.topMargin = dp(16);
        root.addView(scroll, scrollParams);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsParams.topMargin = dp(16);
        root.addView(actions, actionsParams);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(root)
                .create();

        Button cancel = dialogActionButton("Batal");
        cancel.setOnClickListener(v -> dialog.dismiss());
        actions.addView(cancel);
        Button positive = dialogActionButton(positiveText);
        positive.setOnClickListener(v -> {
            dialog.dismiss();
            onPositive.run();
        });
        actions.addView(positive);

        if (checks != null) {
            Runnable update = () -> positive.setEnabled(
                    !selectedRooms(checks).isEmpty());
            for (CheckBox check : checks) {
                check.setOnCheckedChangeListener(
                        (button, checked) -> update.run());
            }
            update.run();
        }

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(dp(420),
                    getResources().getDisplayMetrics().widthPixels - dp(48));
            dialog.getWindow().setLayout(width,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private Button dialogActionButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(theme.primary);
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setPadding(dp(12), 0, dp(12), 0);
        button.setBackgroundColor(Color.TRANSPARENT);
        Theme.flat(button);
        return button;
    }

    private CheckBox roomCheckBox(int room, String note) {
        CheckBox check = new CheckBox(this);
        check.setText("Ruang " + room + note);
        check.setTextSize(16);
        check.setTextColor(theme.onSurface);
        check.setMinHeight(dp(48));
        check.setButtonTintList(ColorStateList.valueOf(theme.primary));
        check.setTag(room);
        return check;
    }

    private List<Integer> selectedRooms(List<CheckBox> checks) {
        List<Integer> selected = new ArrayList<>();
        for (CheckBox check : checks) {
            if (check.isEnabled() && check.isChecked()) {
                selected.add((Integer) check.getTag());
            }
        }
        Collections.sort(selected);
        return selected;
    }

    private void setGmsBusy(boolean busy, String buttonText, String status) {
        gmsBusy = busy;
        gmsButton.setEnabled(!busy);
        if (buttonText != null) gmsButton.setText(buttonText);
        gmsProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (status != null) gmsStatus.setText(status);
    }

    private void installGmsRooms(List<Integer> rooms) {
        setGmsBusy(true, "Memasang…", "Memasang ke ruang "
                + Rooms.formatRooms(rooms) + "…");
        executor.execute(() -> {
            List<Integer> done = new ArrayList<>();
            List<String> failures = new ArrayList<>();
            for (int room : rooms) {
                main.post(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        gmsStatus.setText("Memasang ke ruang " + room + "…");
                    }
                });
                try {
                    Rooms.ensureRoom(room);
                    InstallResult install = BlackBoxCore.get()
                            .installGms(Rooms.engineUserId(room));
                    if (install != null && install.success) {
                        done.add(room);
                    } else {
                        failures.add("ruang " + room + ": "
                                + (install != null && install.msg != null
                                        ? install.msg : "alasan tidak diketahui"));
                    }
                } catch (Throwable e) {
                    failures.add("ruang " + room + ": "
                            + e.getClass().getSimpleName()
                            + (e.getMessage() != null ? ": " + e.getMessage() : ""));
                }
            }
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                setGmsBusy(false, null, null);
                if (!done.isEmpty()) {
                    toast("Layanan Google Play terpasang di ruang "
                            + Rooms.formatRooms(done)
                            + ". Buka ulang aplikasi clone yang memerlukannya.");
                }
                if (!failures.isEmpty()) {
                    toast("Gagal memasang di " + failures);
                }
                // Realtime: status ruang langsung diperbarui.
                refreshGmsStatus();
            });
        });
    }

    private void confirmUninstallGms(List<Integer> rooms) {
        LinearLayout box = popupBox();
        box.addView(body("Paket layanan Google Play akan dihapus dari "
                + "ruang " + Rooms.formatRooms(rooms) + ". Clone "
                + "pengguna dan datanya tidak ikut terhapus. "
                + "Aplikasi clone yang memerlukannya dapat "
                + "menampilkan peringatan lagi."));
        showMaterialDialog("Hapus layanan Google Play?", box, "Hapus",
                null, () -> uninstallGmsRooms(rooms));
    }

    private void uninstallGmsRooms(List<Integer> rooms) {
        setGmsBusy(true, "Menghapus…", "Menghapus dari ruang "
                + Rooms.formatRooms(rooms) + "…");
        executor.execute(() -> {
            List<Integer> done = new ArrayList<>();
            List<String> failures = new ArrayList<>();
            for (int room : rooms) {
                main.post(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        gmsStatus.setText("Menghapus dari ruang " + room + "…");
                    }
                });
                try {
                    // API engine: menghapus semua paket layanan Google
                    // dari ruang ini, bukan clone pengguna.
                    BlackBoxCore.get().uninstallGms(Rooms.engineUserId(room));
                    if (Rooms.gmsInstalled(room)) {
                        failures.add("ruang " + room + " belum tuntas");
                    } else {
                        done.add(room);
                    }
                } catch (Throwable e) {
                    failures.add("ruang " + room + ": "
                            + e.getClass().getSimpleName()
                            + (e.getMessage() != null ? ": " + e.getMessage() : ""));
                }
            }
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                setGmsBusy(false, null, null);
                if (!done.isEmpty()) {
                    toast("Layanan Google Play dihapus dari ruang "
                            + Rooms.formatRooms(done) + ".");
                }
                if (!failures.isEmpty()) {
                    toast("Penghapusan belum tuntas: " + failures);
                }
                // Realtime: status ruang langsung diperbarui.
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
