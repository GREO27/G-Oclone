package go.oclone;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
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
import android.widget.TextView;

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
    /** Ruang berisi clone pengguna / layanan Google Play, urut menaik. */
    private List<Integer> relevantRooms = new ArrayList<>(Collections.singletonList(1));
    /** Ruang yang sudah terpasang layanan Google Play, urut menaik. */
    private List<Integer> gmsRooms = new ArrayList<>();
    private boolean gmsBusy;
    private TextView microgStatus;
    private Button microgButton;
    private ProgressBar microgProgress;
    /** Ruang yang sudah terpasang MicroG, urut menaik. */
    private List<Integer> microgRooms = new ArrayList<>();
    private boolean microgBusy;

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
        gmsStatus.setPadding(0, dp(8), 0, 0);
        addToRoot(root, gmsStatus);
        TextView gmsHint = body("Tekan lama tombol untuk mencopot "
                + "layanan (aplikasi clone tetap aman).");
        gmsHint.setPadding(0, dp(4), 0, 0);
        addToRoot(root, gmsHint);

        // --- MicroG ---
        addToRoot(root, sectionTitle("MicroG"));
        addToRoot(root, body("Pengganti ringan Layanan Google Play, "
                + "terbundel di aplikasi ini. Login akun Google dan "
                + "notifikasi perlu diuji di aplikasi clone. Play "
                + "Store-nya berupa FakeStore, tidak bisa mengunduh "
                + "aplikasi. Satu ruang hanya bisa berisi Layanan "
                + "Google Play asli atau MicroG, tidak keduanya."));

        LinearLayout microgRow = new LinearLayout(this);
        microgRow.setOrientation(LinearLayout.HORIZONTAL);
        microgRow.setGravity(Gravity.CENTER_VERTICAL);
        microgButton = gmsButton();
        microgButton.setText("Pasang MicroG");
        microgButton.setEnabled(false);
        microgButton.setOnClickListener(v -> {
            if (!microgBusy) onInstallMicrogClicked();
        });
        microgButton.setOnLongClickListener(v -> {
            if (microgBusy) return false;
            onUninstallMicrogLongPressed();
            return true;
        });
        microgRow.addView(microgButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
        microgProgress = Theme.loadingIndicator(this, theme.primary);
        microgProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams microgProgressParams =
                new LinearLayout.LayoutParams(dp(32), dp(32));
        microgProgressParams.leftMargin = dp(12);
        microgRow.addView(microgProgress, microgProgressParams);
        LinearLayout.LayoutParams microgRowParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        microgRowParams.topMargin = dp(12);
        root.addView(microgRow, microgRowParams);

        microgStatus = body("Status: memeriksa…");
        microgStatus.setPadding(0, dp(8), 0, 0);
        addToRoot(root, microgStatus);
        TextView microgHint = body("Tekan lama tombol untuk mencopot "
                + "MicroG (aplikasi clone tetap aman).");
        microgHint.setPadding(0, dp(4), 0, 0);
        addToRoot(root, microgHint);

        // --- Tentang ---
        addToRoot(root, sectionTitle("Tentang"));
        TextView about = body("G'Oclone \u2022 Versi " + appVersion() + "\n\n"
                + "Pengembang: GREO27\n"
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

    /** Ruang relevan yang belum terpasang layanan Google Play. */
    private List<Integer> roomsWithoutGms() {
        List<Integer> rooms = new ArrayList<>();
        for (int room : relevantRooms) {
            if (!gmsRooms.contains(room)
                    && !microgRooms.contains(room)) rooms.add(room);
        }
        return rooms;
    }

    /** Ruang relevan yang bisa dipasang MicroG (tanpa layanan asli). */
    private List<Integer> roomsWithoutMicrog() {
        List<Integer> rooms = new ArrayList<>();
        for (int room : relevantRooms) {
            if (!microgRooms.contains(room)
                    && !gmsRooms.contains(room)) rooms.add(room);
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

    private void refreshGmsStatus() {
        executor.execute(() -> {
            List<Integer> relevant = new ArrayList<>();
            List<Integer> installed = new ArrayList<>();
            List<Integer> microg = new ArrayList<>();
            String error = null;
            try {
                for (int room : Rooms.existingRooms()) {
                    boolean hasClone = Rooms.hasUserClone(room, getPackageName());
                    boolean hasMicrog = MicroG.installedInRoom(this, room);
                    boolean hasGms = Rooms.gmsInstalled(room) && !hasMicrog;
                    if (hasClone || hasGms || hasMicrog) relevant.add(room);
                    if (hasGms) installed.add(room);
                    if (hasMicrog) microg.add(room);
                }
                if (relevant.isEmpty()) relevant.add(1);
            } catch (Throwable e) {
                error = e.getClass().getSimpleName()
                        + (e.getMessage() != null ? ": " + e.getMessage() : "");
            }
            final String failure = error;
            main.post(() -> {
                if (isFinishing() || isDestroyed() || gmsBusy
                        || microgBusy) return;
                if (failure != null) {
                    gmsStatus.setText("Status tidak bisa dicek: " + failure);
                    gmsButton.setEnabled(true);
                    microgStatus.setText("Status tidak bisa dicek: " + failure);
                    microgButton.setEnabled(true);
                    return;
                }
                relevantRooms = relevant;
                gmsRooms = installed;
                microgRooms = microg;
                applyGmsState();
                applyMicrogState();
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
            boolean microg = microgRooms.contains(room);
            CheckBox check = roomCheckBox(room,
                    installed ? " (sudah terpasang)"
                            : microg ? " (ada MicroG, copot dulu)" : "");
            check.setChecked(installed);
            check.setEnabled(!installed && !microg);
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


    // --- MicroG ---

    private void applyMicrogState() {
        if (microgRooms.isEmpty()) {
            microgStatus.setText("Status: Belum terpasang.");
        } else {
            microgStatus.setText("Status: Terpasang di ruang "
                    + Rooms.formatRooms(microgRooms) + ".");
        }
        microgButton.setEnabled(!microgBusy);
        if (roomsWithoutMicrog().isEmpty()
                && !microgRooms.isEmpty()) {
            microgButton.setText("Sudah terpasang");
        } else if (microgRooms.isEmpty()) {
            microgButton.setText("Pasang MicroG");
        } else {
            microgButton.setText("Pasang ke ruang lain");
        }
    }

    private void onInstallMicrogClicked() {
        List<Integer> targets = roomsWithoutMicrog();
        if (targets.isEmpty()) {
            if (!gmsRooms.isEmpty()) {
                toast("Ruang yang ada berisi Layanan Google Play asli. "
                        + "Copot dulu layanan itu dari ruangnya, baru "
                        + "MicroG bisa dipasang.");
            } else {
                toast("MicroG sudah terpasang di semua ruang. "
                        + "Tekan lama untuk mencopot.");
            }
            return;
        }
        if (relevantRooms.size() <= 1) {
            installMicrogRooms(targets);
        } else {
            showInstallMicrogPopup();
        }
    }

    private void onUninstallMicrogLongPressed() {
        if (microgRooms.isEmpty()) {
            toast("MicroG belum terpasang di ruang mana pun.");
            return;
        }
        if (microgRooms.size() == 1) {
            confirmUninstallMicrog(microgRooms);
        } else {
            showUninstallMicrogPopup();
        }
    }

    private void showInstallMicrogPopup() {
        LinearLayout box = popupBox();
        box.addView(body("Pilih ruang yang akan dipasang MicroG. "
                + "Setiap ruang berdiri sendiri, jadi MicroG dipasang "
                + "per ruang.\n\n"
                + "Ruang setiap clone tertera pada keterangan di bawah "
                + "nama aplikasinya di halaman utama, misalnya "
                + "\"Ruang 1\" atau \"Ruang 2\".\n\n"
                + "MicroG jauh lebih ringan daripada Layanan Google "
                + "Play asli. Login akun Google dan notifikasi perlu "
                + "diuji, dan FakeStore tidak bisa mengunduh aplikasi."));
        List<CheckBox> checks = new ArrayList<>();
        for (int room : relevantRooms) {
            boolean installed = microgRooms.contains(room);
            boolean realGms = gmsRooms.contains(room);
            CheckBox check = roomCheckBox(room,
                    installed ? " (sudah terpasang)"
                            : realGms ? " (ada layanan asli, copot dulu)"
                            : "");
            check.setChecked(installed);
            check.setEnabled(!installed && !realGms);
            checks.add(check);
            box.addView(check);
        }
        showMaterialDialog("Pasang MicroG di ruang mana?", box, "Pasang",
                checks, () -> {
                    List<Integer> selected = selectedRooms(checks);
                    if (!selected.isEmpty()) installMicrogRooms(selected);
                });
    }

    private void showUninstallMicrogPopup() {
        LinearLayout box = popupBox();
        box.addView(body("Pilih ruang yang MicroG-nya akan dicopot.\n\n"
                + "Clone pengguna dan datanya tidak ikut terhapus. "
                + "Aplikasi clone yang memerlukannya dapat menampilkan "
                + "peringatan lagi."));
        List<CheckBox> checks = new ArrayList<>();
        for (int room : microgRooms) {
            CheckBox check = roomCheckBox(room, "");
            checks.add(check);
            box.addView(check);
        }
        showMaterialDialog("Copot MicroG dari ruang mana?", box, "Copot",
                checks, () -> {
                    List<Integer> selected = selectedRooms(checks);
                    if (!selected.isEmpty()) uninstallMicrogRooms(selected);
                });
    }

    private void setMicrogBusy(boolean busy, String buttonText,
                               String status) {
        microgBusy = busy;
        microgButton.setEnabled(!busy);
        if (buttonText != null) microgButton.setText(buttonText);
        microgProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (status != null) microgStatus.setText(status);
    }

    private void installMicrogRooms(List<Integer> rooms) {
        setMicrogBusy(true, "Memasang…", "Memasang MicroG ke ruang "
                + Rooms.formatRooms(rooms) + "…");
        executor.execute(() -> {
            List<Integer> done = new ArrayList<>();
            List<String> failures = new ArrayList<>();
            for (int room : rooms) {
                main.post(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        microgStatus.setText(
                                "Memasang MicroG ke ruang " + room + "…");
                    }
                });
                try {
                    Rooms.ensureRoom(room);
                    String error = MicroG.install(this, room);
                    if (error == null) {
                        done.add(room);
                    } else {
                        failures.add("ruang " + room + ": " + error);
                    }
                } catch (Throwable e) {
                    failures.add("ruang " + room + ": "
                            + e.getClass().getSimpleName()
                            + (e.getMessage() != null
                                    ? ": " + e.getMessage() : ""));
                }
            }
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                setMicrogBusy(false, null, null);
                if (!done.isEmpty()) {
                    toast("MicroG terpasang di ruang "
                            + Rooms.formatRooms(done)
                            + ". Buka ulang aplikasi clone yang "
                            + "memerlukannya.");
                }
                if (!failures.isEmpty()) {
                    toast("Gagal memasang MicroG di " + failures);
                }
                refreshGmsStatus();
            });
        });
    }

    private void confirmUninstallMicrog(List<Integer> rooms) {
        LinearLayout box = popupBox();
        box.addView(body("MicroG akan dicopot dari ruang "
                + Rooms.formatRooms(rooms) + ". Clone pengguna dan "
                + "datanya tidak ikut terhapus. Aplikasi clone yang "
                + "memerlukannya dapat menampilkan peringatan lagi."));
        showMaterialDialog("Copot MicroG?", box, "Copot",
                null, () -> uninstallMicrogRooms(rooms));
    }

    private void uninstallMicrogRooms(List<Integer> rooms) {
        setMicrogBusy(true, "Mencopot…", "Mencopot MicroG dari ruang "
                + Rooms.formatRooms(rooms) + "…");
        executor.execute(() -> {
            List<Integer> done = new ArrayList<>();
            List<String> failures = new ArrayList<>();
            for (int room : rooms) {
                main.post(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        microgStatus.setText(
                                "Mencopot MicroG dari ruang " + room + "…");
                    }
                });
                try {
                    MicroG.uninstall(room);
                    if (MicroG.installedInRoom(this, room)) {
                        failures.add("ruang " + room + " belum tuntas");
                    } else {
                        done.add(room);
                    }
                } catch (Throwable e) {
                    failures.add("ruang " + room + ": "
                            + e.getClass().getSimpleName()
                            + (e.getMessage() != null
                                    ? ": " + e.getMessage() : ""));
                }
            }
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                setMicrogBusy(false, null, null);
                if (!done.isEmpty()) {
                    toast("MicroG dicopot dari ruang "
                            + Rooms.formatRooms(done) + ".");
                }
                if (!failures.isEmpty()) {
                    toast("Pencopotan MicroG belum tuntas: " + failures);
                }
                refreshGmsStatus();
            });
        });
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
