package go.oclone;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.StatFs;
import android.os.Looper;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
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
        view.setPadding(0, dp(12), 0, dp(8));
        return view;
    }

    private View divider() {
        View line = new View(this);
        line.setBackgroundColor(theme.outlineVariant);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        params.topMargin = dp(12);
        line.setLayoutParams(params);
        return line;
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
        if (view.getLayoutParams() != null) {
            root.addView(view);
        } else {
            root.addView(view, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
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

        // Bar atas: judul kiri, tombol kembali kanan atas dengan
        // posisi dan bentuk sama seperti ikon titik tiga halaman
        // utama (pill 48dp).
        LinearLayout appBar = new LinearLayout(this);
        appBar.setOrientation(LinearLayout.HORIZONTAL);
        appBar.setGravity(Gravity.CENTER_VERTICAL);
        // Judul pill sama style dan warnanya seperti nama aplikasi
        // "G'Oclone" di halaman utama: teks 20sp bold di atas pill
        // surfaceContainer setinggi 48dp.
        TextView title = new TextView(this);
        title.setText("Pengaturan");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(theme.onSurface);
        title.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable titleBg = new GradientDrawable();
        titleBg.setColor(theme.surfaceContainer);
        titleBg.setCornerRadius(dp(24));
        title.setBackground(titleBg);
        title.setPadding(dp(20), 0, dp(20), 0);
        // Halaman log tersembunyi: tekan judul 7 kali.
        final int[] titleTaps = {0};
        title.setOnClickListener(v -> {
            titleTaps[0]++;
            if (titleTaps[0] >= 7) {
                titleTaps[0] = 0;
                startActivity(new android.content.Intent(this,
                        LogActivity.class));
            }
        });
        appBar.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
        View titleSpacer = new View(this);
        appBar.addView(titleSpacer, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_arrow_back);
        back.setColorFilter(theme.onSurface);
        GradientDrawable backBg = new GradientDrawable();
        backBg.setColor(theme.surfaceContainer);
        backBg.setCornerRadius(dp(24));
        back.setBackground(backBg);
        back.setContentDescription("Kembali");
        back.setOnClickListener(v -> finish());
        appBar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(appBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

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

        // --- Izin aplikasi ---
        addToRoot(root, divider());
        addToRoot(root, sectionTitle("Izin aplikasi"));
        addToRoot(root, body("Atur izin yang dipakai aplikasi clone. Tekan untuk mengaktifkan, lalu tekan lagi izin yang sudah aktif jika ingin menonaktifkan izinnya"));
        LinearLayout permRow = new LinearLayout(this);
        permRow.setOrientation(LinearLayout.HORIZONTAL);
        permRow.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.Button permButton = gmsButton();
        permButton.setText("Izin aplikasi");
        permButton.setOnClickListener(v -> startActivity(
                new android.content.Intent(this,
                        PermissionsActivity.class)));
        permRow.addView(permButton);
        permRow.setPadding(0, dp(12), 0, 0);
        addToRoot(root, permRow);

        // --- Layanan Google Play ---
        addToRoot(root, divider());
        addToRoot(root, sectionTitle("Layanan Google Play"));
        addToRoot(root, body("Diperlukan oleh beberapa aplikasi "
                + "(mis. WhatsApp) di ruang clone. Login akun Google "
                + "tidak dijamin berhasil."));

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
        gmsStatus.setPadding(0, dp(12), 0, 0);
        addToRoot(root, gmsStatus);
        TextView gmsHint = body("Tekan lama tombol untuk mencopot "
                + "layanan (aplikasi clone tetap aman).");
        gmsHint.setPadding(0, dp(4), 0, 0);
        addToRoot(root, gmsHint);

        // --- Penyimpanan (di atas Tentang) ---
        addToRoot(root, divider());
        addToRoot(root, sectionTitle("Penyimpanan"));
        addStorageSection(root);

        // --- Tentang ---
        addToRoot(root, divider());
        addToRoot(root, sectionTitle("Tentang"));
        TextView about = body("G'Oclone \u2022 Versi " + appVersion() + "\n\n"
                + "Pengembang : GREO27\n"
                + "Repo : https://github.com/GREO27/G-Oclone\n"
                + "Dibangun menggunakan container engine MaxCloner "
                + "(turunan dari NewBlackbox/BlackBox) di bawah lisensi "
                + "Apache-2.0.");
        about.setAutoLinkMask(Linkify.WEB_URLS);
        about.setMovementMethod(LinkMovementMethod.getInstance());
        about.setLinkTextColor(theme.primary);
        addToRoot(root, about);

        setContentView(scroll);
    }


    /**
     * Penyimpanan internal HP: Bebas, Terpakai + persen, Total, dan
     * bar progres, mirip tampilan Device Info HW. Angka sebenarnya
     * dari StatFs penyimpanan internal; eksternal tidak ditampilkan.
     */
    private void addStorageSection(LinearLayout root) {
        long total = 0;
        long free = 0;
        try {
            StatFs stat = new StatFs(
                    Environment.getDataDirectory().getPath());
            total = stat.getTotalBytes();
            free = stat.getAvailableBytes();
        } catch (Throwable ignored) {
        }
        long used = Math.max(0, total - free);
        int percent = total > 0
                ? (int) Math.round(used * 100.0 / total) : 0;

        TextView label = body("Penyimpanan Internal");
        label.setTextColor(theme.onSurface);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        addToRoot(root, label);

        addStorageRow(root, "Bebas:", formatGib(free));
        addStorageRow(root, "Terpakai:",
                formatGib(used) + "  " + percent + "%");
        addStorageRow(root, "Total:", formatGib(total));

        // Bar progres: bagian terpakai berwarna primary di atas
        // jalur surfaceContainer, sudut membulat.
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable track = new GradientDrawable();
        track.setColor(theme.surfaceContainer);
        track.setCornerRadius(dp(3));
        bar.setBackground(track);
        View fill = new View(this);
        GradientDrawable fillBg = new GradientDrawable();
        fillBg.setColor(theme.primary);
        fillBg.setCornerRadius(dp(3));
        fill.setBackground(fillBg);
        bar.addView(fill, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(percent, 1)));
        View rest = new View(this);
        bar.addView(rest, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(100 - percent, 0)));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        barParams.topMargin = dp(10);
        root.addView(bar, barParams);
    }

    private void addStorageRow(LinearLayout root, String name,
                               String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView nameView = body(name);
        row.addView(nameView, new LinearLayout.LayoutParams(
                dp(110), ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView valueView = body(value);
        valueView.setTextColor(theme.onSurface);
        row.addView(valueView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = dp(4);
        root.addView(row, rowParams);
    }

    private String formatGib(long bytes) {
        return String.format(Locale.US, "%.2f GiB",
                bytes / 1073741824.0);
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
            gmsStatus.setText("Status: Belum terpasang.");
        } else {
            gmsStatus.setText("Status: Terpasang di ruang "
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

    /** Jalankan di latar belakang; activity yang sudah hancur
     *  tidak boleh crash karena executor sudah dimatikan. */
    private boolean submit(Runnable task) {
        if (isFinishing() || isDestroyed() || executor.isShutdown()) {
            return false;
        }
        try {
            executor.execute(task);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    private void refreshGmsStatus() {
        submit(() -> {
            List<Integer> relevant = new ArrayList<>();
            List<Integer> installed = new ArrayList<>();
            String error = null;
            try {
                for (int room : Rooms.existingRooms()) {
                    // Satu pindai per ruang untuk dua cek; dulu
                    // installedInRoom dipanggil dua kali per ruang.
                    java.util.List<android.content.pm.ApplicationInfo>
                            roomApps = Rooms.installedInRoom(room);
                    boolean hasClone = Rooms.hasUserClone(
                            roomApps, getPackageName());
                    boolean hasGms = Rooms.gmsInstalled(room, roomApps);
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

    /** Dialog gaya Material 3 bersama (lihat M3). */
    private void showMaterialDialog(String title, LinearLayout content,
                                    String positiveText,
                                    List<CheckBox> checks,
                                    Runnable onPositive) {
        M3.dialog(this, theme, title, content, positiveText, checks,
                onPositive);
    }

    private CheckBox roomCheckBox(int room, String note) {
        CheckBox check = new CheckBox(this);
        check.setText("Ruang " + room + note);
        check.setTextSize(15);
        check.setTextColor(theme.onSurface);
        // Ritme benar-benar lebih rapat dari 0.5.3: dulu baris
        // 48dp dengan jarak checkbox ke teks 12dp, dan itu sudah
        // sama sejak 0.5.2 sehingga tidak terasa berubah. Sekarang
        // pitch antar baris 40dp dan jarak checkbox ke teks 8dp,
        // jadi deretan pilihan terlihat jelas lebih sempit.
        // Baris tetap selebar popup dan setinggi 40dp, masih layak
        // disentuh dan dibaca pembaca layar sebagai satu pilihan.
        check.setPadding(0, 0, 0, 0);
        check.setCompoundDrawablePadding(dp(8));
        check.setMinHeight(dp(40));
        check.setMinimumHeight(dp(40));
        check.setGravity(Gravity.CENTER_VERTICAL);
        check.setButtonTintList(ColorStateList.valueOf(theme.primary));
        check.setTag(room);
        // Tanpa margin antar baris: jarak antar checkbox tepat
        // pitch 40dp, tidak lebih.
        check.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));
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
        if (!submit(() -> {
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
        })) {
            setGmsBusy(false, null, null);
        }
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
        if (!submit(() -> {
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
        })) {
            setGmsBusy(false, null, null);
        }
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
        M3.snackbar(this, theme, message, 24);
    }
}
