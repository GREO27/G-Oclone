package go.oclone;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.core.GmsCore;
import top.niunaijun.blackbox.entity.pm.InstallResult;

/**
 * UI G'Oclone: daftar clone, tambah clone dari aplikasi terpasang,
 * buka clone (ketuk), hapus clone (tekan lama / tombol Hapus),
 * pengaturan lewat ikon titik tiga.
 * Aplikasi yang sama bisa di-clone lebih dari satu: clone berikutnya
 * masuk ruang berikutnya, nama tampilnya tetap nama asli dan ruangnya
 * dibedakan keterangan "Ruang N" di bawah nama.
 */
public class MainActivity extends Activity {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    /** Cache label+icon per package agar daftar tidak dimuat ulang tiap refresh. */
    // Diakses thread latar (refresh) dan thread utama (cachedIcon):
    // ConcurrentHashMap agar tidak rusak oleh akses bersamaan.
    private static final Map<String, CloneItem> ITEM_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final int REQUEST_PICK = 7;

    private Theme theme;
    private int appliedThemeMode = -1;
    private boolean appliedDark;
    private boolean resumedOnce;

    private TextView statusView;
    private ProgressBar progressView;
    /** Animasi loading besar di tengah area isi saat pertama masuk. */
    private LinearLayout centerLoading;
    /** True sampai daftar clone pertama selesai dimuat. */
    private boolean initialLoad = true;
    private ListView listView;
    private CloneAdapter adapter;
    private Button addButton;
    private Button filesButton;

    private final List<CloneItem> clones = new ArrayList<>();
    /** Cegah ketukan ganda mengantre launch kedua di executor. */
    private final java.util.concurrent.atomic.AtomicBoolean launching =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    private static class CloneItem {
        /** Nama dasar aplikasi, tanpa angka ruang. */
        final String baseLabel;
        /** Nama asli aplikasi bila label adalah nama custom. */
        String baseLabelOverride;
        /** Nama tampil: nama asli aplikasi, tanpa angka ruang. */
        final String label;
        /** Icon sudah dirender 48dp sekali, agar scroll tidak menggambar
         *  icon ukuran penuh berulang kali. */
        Bitmap iconBitmap;
        final String packageName;
        final Drawable icon;
        /** Ruang clone tempat item ini berada (1, 2, 3, ...). */
        final int room;
        /** Paket layanan Google dari installGms: kelompok bawah. */
        final boolean googleService;
        /** Baris judul kelompok + garis pemisah. */
        final boolean header;

        CloneItem(String label, String packageName, Drawable icon) {
            this(label, packageName, icon, 1, false, false);
        }

        CloneItem(String baseLabel, String packageName, Drawable icon,
                  int room, boolean googleService, boolean header) {
            this.baseLabel = baseLabel;
            this.label = baseLabel;
            this.packageName = packageName;
            this.icon = icon;
            this.room = room;
            this.googleService = googleService;
            this.header = header;
        }

        String originalLabel() {
            return baseLabelOverride != null ? baseLabelOverride : baseLabel;
        }
    }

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
        appliedThemeMode = Theme.mode(this);
        appliedDark = theme.dark;
        try {
            buildUi();
        } catch (Throwable e) {
            // UI gagal dibangun tidak boleh membuat aplikasi stuck di
            // splash: tampilkan pesan errornya apa adanya.
            TextView error = new TextView(this);
            error.setText("G'Oclone gagal menampilkan layar utama: "
                    + describe(e));
            error.setTextSize(16);
            error.setTextColor(theme.onSurface);
            error.setBackgroundColor(theme.background);
            error.setPadding(dp(20), dp(20), dp(20), dp(20));
            setContentView(error);
            return;
        }
        // Halaman awal tampil dulu dengan animasi loading-nya.
        // Pekerjaan engine dan pemuatan daftar clone baru dimulai
        // sesudah frame pertama halaman ini digambar, agar startup
        // tidak tertahan di splash menunggu daftar selesai dimuat.
        getWindow().getDecorView().post(() -> main.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            try {
                BlackBoxCore.get().onAfterMainActivityOnCreate(this);
            } catch (Throwable ignored) {
            }
            try {
                BlackBoxCore.get().addServiceAvailableCallback(
                        () -> main.post(this::refreshClones));
            } catch (Throwable e) {
                setLoading(false, "Mesin clone tidak siap: " + describe(e));
            }
        }));
        // Izin kontekstual: di awal hanya notifikasi, sekali saja.
        main.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) {
                Permissions.maybeRequestImportant(this, theme);
                Permissions.maybeRequestNotification(this, theme);
            }
        }, 600);
        // Jaga-jaga bila callback tidak pernah terpanggil.
        main.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed() && addButton != null && !addButton.isEnabled()) {
                refreshClones();
            }
        }, 8000);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Tema bisa berubah dari Pengaturan; terapkan tanpa restart manual.
        Theme now = Theme.current(this);
        if (Theme.mode(this) != appliedThemeMode || now.dark != appliedDark) {
            // Mulai ulang layar agar tema baru diterapkan penuh,
            // termasuk bar atas dan status bar.
            Intent restart = new Intent(this, MainActivity.class);
            restart.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(restart);
            finish();
            return;
        }
        updateFilesButton();
        // Kembali dari Pengaturan (mis. sesudah pasang/hapus layanan
        // Google Play): daftar clone dan kelompok layanan Google
        // langsung diperbarui tanpa keluar aplikasi.
        if (resumedOnce) {
            refreshClones();
        }
        resumedOnce = true;
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private GradientDrawable roundedBg(int color, int radiusDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radiusDp));
        return bg;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.background);
        root.setGravity(Gravity.TOP);
        root.setPadding(dp(20), dp(16), dp(20), dp(20));

        // Top app bar: judul + titik tiga (Pengaturan).
        LinearLayout appBar = new LinearLayout(this);
        appBar.setOrientation(LinearLayout.HORIZONTAL);
        appBar.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("G'Oclone");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(theme.onSurface);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setBackground(roundedBg(theme.surfaceContainer, 24));
        title.setPadding(dp(20), 0, dp(20), 0);
        appBar.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
        View spacer = new View(this);
        appBar.addView(spacer, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageButton overflow = new ImageButton(this);
        overflow.setImageResource(R.drawable.ic_more_vert);
        overflow.setColorFilter(theme.onSurface);
        overflow.setBackground(roundedBg(theme.surfaceContainer, 24));
        overflow.setContentDescription("Pengaturan");
        overflow.setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        appBar.addView(overflow, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(appBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        TextView subtitle = new TextView(this);
        subtitle.setText("Clone aplikasi di ruang terpisah. Ketuk untuk membuka, tekan lama untuk edit nama atau menghapus.");
        subtitle.setTextSize(14);
        subtitle.setTextColor(theme.onSurfaceVariant);
        subtitle.setLineSpacing(0, 1.3f);
        subtitle.setPadding(0, dp(12), 0, 0);
        root.addView(subtitle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        filesButton = new Button(this);
        filesButton.setText("Izinkan akses file (dibutuhkan clone)");
        filesButton.setTextSize(14);
        filesButton.setAllCaps(false);
        filesButton.setTextColor(theme.onPrimaryContainer);
        filesButton.setBackground(roundedBg(theme.primaryContainer, 24));
        filesButton.setMinHeight(dp(64));
        filesButton.setGravity(Gravity.CENTER);
        filesButton.setIncludeFontPadding(true);
        filesButton.setPadding(dp(16), dp(16), dp(16), dp(16));
        Theme.flat(filesButton);
        filesButton.setOnClickListener(v -> {
            try {
                BlackBoxCore.get().requestAllFilesAccess(this);
            } catch (Throwable e) {
                toast("Tidak bisa membuka pengaturan akses file: " + describe(e));
            }
        });
        root.addView(filesButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPadding(0, dp(8), 0, dp(12));

        // Animasi loading kecil sejajar baris teks status memuat,
        // di tengah atas halaman.
        progressView = new ProgressBar(this);
        progressView.setIndeterminate(true);
        progressView.setIndeterminateTintList(
                android.content.res.ColorStateList.valueOf(theme.primary));
        progressView.setContentDescription("Memuat daftar clone");
        progressView.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams =
                new LinearLayout.LayoutParams(dp(24), dp(24));
        progressParams.rightMargin = dp(8);
        statusRow.addView(progressView, progressParams);

        statusView = new TextView(this);
        statusView.setTextSize(14);
        statusView.setTextColor(theme.onSurfaceVariant);
        statusView.setPadding(0, 0, 0, 0);
        statusRow.addView(statusView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(statusRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        listView = new ListView(this);
        // Latar daftar opak + cacheColorHint transparan: tanpa ini
        // ListView menggambar bayangan teks baris lama saat scroll
        // (blinker), apalagi dengan scrolling cache mati seperti
        // di 0.5.2. Divider opak sewarna latar agar celah antar
        // kartu tidak memperlihatkan sisa gambar baris sebelumnya.
        listView.setBackgroundColor(theme.background);
        listView.setCacheColorHint(android.graphics.Color.TRANSPARENT);
        listView.setDivider(new android.graphics.drawable.ColorDrawable(
                theme.background));
        listView.setDividerHeight(dp(8));
        listView.setScrollingCacheEnabled(true);
        listView.setAnimationCacheEnabled(false);
        listView.setItemsCanFocus(false);
        listView.setDescendantFocusability(
                ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        listView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        adapter = new CloneAdapter(clones, true);
        listView.setAdapter(adapter);
        // Area isi: daftar card + animasi loading di tengahnya.
        // Saat pertama masuk card disembunyikan dan animasi tampil
        // di tengah area isi sampai semua aset termuat; tombol
        // judul, titik tiga, dan Tambah clone tetap tampil.
        FrameLayout content = new FrameLayout(this);
        content.addView(listView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        centerLoading = new LinearLayout(this);
        centerLoading.setOrientation(LinearLayout.VERTICAL);
        centerLoading.setGravity(Gravity.CENTER);
        ProgressBar centerProgress = new ProgressBar(this);
        centerProgress.setIndeterminate(true);
        centerProgress.setIndeterminateTintList(
                android.content.res.ColorStateList.valueOf(theme.primary));
        centerProgress.setContentDescription("Memuat daftar clone");
        centerLoading.addView(centerProgress,
                new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView centerText = new TextView(this);
        centerText.setText("Memuat daftar clone…");
        centerText.setTextSize(14);
        centerText.setTextColor(theme.onSurfaceVariant);
        centerText.setGravity(Gravity.CENTER);
        centerText.setPadding(0, dp(16), 0, 0);
        centerLoading.addView(centerText);
        content.addView(centerLoading, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        addButton = new Button(this);
        addButton.setText("Tambah clone");
        addButton.setTextSize(16);
        addButton.setAllCaps(false);
        addButton.setTextColor(theme.onPrimary);
        addButton.setBackground(roundedBg(theme.primary, 28));
        addButton.setMinHeight(dp(64));
        addButton.setGravity(Gravity.CENTER);
        addButton.setIncludeFontPadding(true);
        addButton.setPadding(dp(16), dp(16), dp(16), dp(16));
        Theme.flat(addButton);
        addButton.setOnClickListener(v -> openPicker());
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addParams.topMargin = dp(12);
        root.addView(addButton, addParams);

        setContentView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        setLoading(true, "Memuat daftar clone…");
    }

    /** Jeda minimum antar refresh tarik-ke-bawah. */
    private static final long PULL_REFRESH_COOLDOWN_MS = 800;
    private long lastPullRefreshAt;
    private float pullStartY = -1f;
    private boolean pullTriggered;
    private boolean pullOverThreshold;
    private boolean pullPending;
    private int pullGesture;

    /**
     * Tarik ke bawah di seluruh halaman awal untuk memuat ulang
     * daftar clone. Sentuhan diamati di dispatchTouchEvent, bukan
     * OnTouchListener ListView: kartu clone punya listener klik,
     * tekan lama, dan tombol Hapus, jadi sentuhan yang mulai di
     * kartu habis dikonsumsi kartu dan tidak pernah sampai ke
     * listener ListView (kartu layanan Google tidak bisa diklik,
     * makanya dulu refresh hanya jalan dari area itu). Mengamati
     * tanpa mengambil alih sentuhan membuat ketuk, tekan lama,
     * hapus, dan gulir daftar tetap normal. Begitu tarikan
     * melewati ambang, daftar langsung dimuat saat itu juga tanpa
     * menunggu jari dilepas; satu tarikan satu refresh, refresh
     * berikutnya jeda 800 ms. Hanya dari posisi teratas daftar,
     * jadi gulir daftar panjang tidak ikut memicu refresh.
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        handlePullTouch(event);
        return super.dispatchTouchEvent(event);
    }

    private void handlePullTouch(MotionEvent event) {
        if (listView == null) return;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pullGesture++;
                pullStartY = listAtTop() ? event.getRawY() : -1f;
                pullTriggered = false;
                pullOverThreshold = false;
                break;
            case MotionEvent.ACTION_MOVE:
                pullOverThreshold = pullStartY >= 0 && listAtTop()
                        && event.getRawY() - pullStartY > dp(72);
                if (!pullTriggered && pullOverThreshold) {
                    long now = android.os.SystemClock.uptimeMillis();
                    long wait = PULL_REFRESH_COOLDOWN_MS
                            - (now - lastPullRefreshAt);
                    if (wait <= 0) {
                        pullTriggered = true;
                        lastPullRefreshAt = now;
                        refreshClones(true);
                    } else if (!pullPending) {
                        pullPending = true;
                        final int gen = pullGesture;
                        main.postDelayed(() -> {
                            pullPending = false;
                            if (gen == pullGesture && !pullTriggered
                                    && pullOverThreshold
                                    && pullStartY >= 0) {
                                pullTriggered = true;
                                lastPullRefreshAt =
                                        android.os.SystemClock
                                                .uptimeMillis();
                                refreshClones(true);
                            }
                        }, wait);
                    }
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_OUTSIDE:
                pullStartY = -1f;
                pullTriggered = false;
                pullOverThreshold = false;
                break;
            default:
                break;
        }
    }

    private boolean listAtTop() {
        if (listView.getFirstVisiblePosition() != 0) return false;
        View first = listView.getChildAt(0);
        return first == null || first.getTop() >= listView.getPaddingTop();
    }

    private void updateFilesButton() {
        boolean needed = false;
        try {
            needed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    && !BlackBoxCore.get().hasAllFilesAccess();
        } catch (Throwable ignored) {
        }
        if (filesButton != null) {
            filesButton.setVisibility(needed ? View.VISIBLE : View.GONE);
        }
    }

    private void setLoading(boolean loading, String message) {
        // buildUi bisa gagal dan layar error tampil: view daftar
        // tidak ada, setLoading tidak boleh ikut crash.
        if (progressView == null || addButton == null
                || statusView == null) return;
        progressView.setVisibility(loading ? View.VISIBLE : View.GONE);
        addButton.setEnabled(!loading);
        if (centerLoading != null && listView != null) {
            boolean showCenter = loading && initialLoad;
            centerLoading.setVisibility(showCenter ? View.VISIBLE : View.GONE);
            listView.setVisibility(showCenter ? View.INVISIBLE : View.VISIBLE);
            if (!loading) initialLoad = false;
        }
        if (message != null) {
            statusView.setText(message);
        }
    }

    /** Icon dari cache daftar, untuk layar loading clone tanpa muat ulang. */
    static Drawable cachedIcon(String packageName) {
        CloneItem item = ITEM_CACHE.get(packageName);
        return item != null ? item.icon : null;
    }

    /** Nama custom clone per ruang, tersimpan lokal. Dibaca sekali
     *  per refresh sebagai satu map, bukan getSharedPreferences
     *  berulang untuk tiap clone. */
    private Map<String, ?> customNames() {
        return getSharedPreferences("clone_names", MODE_PRIVATE).getAll();
    }

    private void saveCustomName(CloneItem item, String name) {
        android.content.SharedPreferences.Editor editor =
                getSharedPreferences("clone_names", MODE_PRIVATE).edit();
        if (name == null || name.trim().isEmpty()
                || name.trim().equals(item.baseLabel)) {
            editor.remove(item.room + "|" + item.packageName);
        } else {
            editor.putString(item.room + "|" + item.packageName,
                    name.trim());
        }
        editor.apply();
        lastListSignature = "";
        refreshClones();
    }

    private CloneItem itemFor(PackageManager pm, ApplicationInfo info,
                              int room, boolean googleService,
                              Map<String, ?> customNames) {
        CloneItem cached = ITEM_CACHE.get(info.packageName);
        String baseLabel;
        Drawable icon;
        if (cached != null) {
            baseLabel = cached.baseLabel;
            icon = cached.icon;
        } else {
            CharSequence label = info.loadLabel(pm);
            baseLabel = label != null ? label.toString() : info.packageName;
            icon = info.loadIcon(pm);
            ITEM_CACHE.put(info.packageName, new CloneItem(
                    baseLabel, info.packageName, icon, 1, googleService, false));
        }
        Object customValue = googleService ? null
                : customNames.get(room + "|" + info.packageName);
        String custom = customValue instanceof String
                ? (String) customValue : null;
        CloneItem item = new CloneItem(
                custom != null ? custom : baseLabel,
                info.packageName, icon, room, googleService, false);
        // baseLabel tetap nama asli untuk edit nama dan urutan.
        item.baseLabelOverride = baseLabel;
        item.iconBitmap = cached != null && cached.iconBitmap != null
                ? cached.iconBitmap : renderIcon(icon);
        CloneItem cacheEntry = ITEM_CACHE.get(info.packageName);
        if (cacheEntry != null && cacheEntry.iconBitmap == null) {
            cacheEntry.iconBitmap = item.iconBitmap;
        }
        return item;
    }

    /** Render icon sekali ke bitmap 48dp untuk daftar. */
    private Bitmap renderIcon(Drawable icon) {
        if (icon == null) return null;
        try {
            int size = dp(48);
            Bitmap bitmap = Bitmap.createBitmap(
                    size, size, Bitmap.Config.ARGB_8888);
            Drawable copy = icon.getConstantState() != null
                    ? icon.getConstantState().newDrawable() : icon;
            copy.setBounds(0, 0, size, size);
            copy.draw(new Canvas(bitmap));
            return bitmap;
        } catch (Throwable e) {
            return null;
        }
    }

    private boolean refreshing;
    /** Refresh yang diminta saat refresh lain berjalan: dijalankan
     *  sesudahnya, bukan dibuang (daftar bisa basi sesudah
     *  install/hapus clone atau kembali dari Pengaturan). */
    private boolean refreshPending;
    private boolean refreshPendingPull;
    private String lastListSignature = "";

    private void refreshClones() {
        refreshClones(false);
    }

    private void refreshClones(boolean pullRefresh) {
        if (isFinishing() || isDestroyed() || executor.isShutdown()) return;
        // Gabungkan refresh yang tumpang tindih (callback service,
        // onResume, tarik-ke-bawah): notifyDataSetChanged berulang
        // di tengah scroll membuat daftar berkedip.
        if (refreshing) {
            refreshPending = true;
            refreshPendingPull = refreshPendingPull || pullRefresh;
            return;
        }
        refreshing = true;
        final long refreshStartedAt = android.os.SystemClock.uptimeMillis();
        if (pullRefresh) {
            // Sekalian muat ulang daftar aplikasi pemilih: cache
            // kandidat dibuang, halaman pemilih berikutnya membaca
            // aplikasi terpasang dari awal.
            PickerActivity.invalidateCandidates();
            // Animasi refresh sekitar 500 ms: daftar memudar dan
            // naik halus sekali jalan, tanpa gambar ulang baris.
            listView.animate().cancel();
            listView.setAlpha(0.35f);
            listView.setTranslationY(dp(8));
            listView.animate().alpha(1f).translationY(0f)
                    .setDuration(500).start();
        }
        setLoading(true, "Memuat daftar clone…");
        try {
            executor.execute(() -> {
                try {
                    // Semua ruang dipindai: clone aplikasi yang sama di
                    // ruang berbeda tampil sebagai kartu sendiri dengan
                    // nama asli yang sama, dibedakan keterangan ruang.
                    List<CloneItem> userClones = new ArrayList<>();
                    List<CloneItem> googleClones = new ArrayList<>();
                    PackageManager pm = getPackageManager();
                    Map<String, ?> customNames = customNames();
                    for (int room : Rooms.existingRooms()) {
                        for (ApplicationInfo info : Rooms.installedInRoom(room)) {
                            if (info.packageName.equals(getPackageName())) continue;
                            boolean google =
                                    GmsCore.isGoogleAppOrService(info.packageName);
                            (google ? googleClones : userClones)
                                    .add(itemFor(pm, info, room, google, customNames));
                        }
                    }
                    Collections.sort(userClones, (a, b) -> {
                        int byLabel = a.originalLabel().compareToIgnoreCase(b.originalLabel());
                        return byLabel != 0 ? byLabel
                                : Integer.compare(a.room, b.room);
                    });
                    // Layanan Google hanya visualisasi satu set: paket
                    // yang sama di ruang lain tidak diduplikat di daftar.
                    java.util.TreeSet<Integer> gmsRooms =
                            new java.util.TreeSet<>();
                    for (CloneItem item : googleClones) {
                        gmsRooms.add(item.room);
                    }
                    Map<String, CloneItem> googleUnique = new HashMap<>();
                    for (CloneItem item : googleClones) {
                        if (!googleUnique.containsKey(item.packageName)) {
                            googleUnique.put(item.packageName, item);
                        }
                    }
                    googleClones = new ArrayList<>(googleUnique.values());
                    Collections.sort(googleClones, (a, b) ->
                            a.baseLabel.compareToIgnoreCase(b.baseLabel));
                    // Clone pengguna di atas; paket layanan Google tetap
                    // tampil di kelompok bawah, dipisah garis tipis.
                    List<CloneItem> result = new ArrayList<>(userClones);
                    if (!googleClones.isEmpty()) {
                        // Judul kelompok menyebut ruang yang benar-benar
                        // terpasang, urut menaik: [ 1, 2, 3 ].
                        StringBuilder header =
                                new StringBuilder("Layanan Google Play [ ");
                        boolean firstRoom = true;
                        for (int room : gmsRooms) {
                            if (!firstRoom) header.append(", ");
                            header.append(room);
                            firstRoom = false;
                        }
                        header.append(" ]");
                        result.add(new CloneItem(header.toString(),
                                "", null, 1, true, true));
                        result.addAll(googleClones);
                    }
                    final int userCount = userClones.size();
                    StringBuilder sig = new StringBuilder();
                    for (CloneItem item : result) {
                        sig.append(item.packageName).append('|')
                                .append(item.room).append('|')
                                .append(item.label).append(';');
                    }
                    final String signature = sig.toString();
                    Runnable finish = () -> {
                        refreshing = false;
                        boolean again = refreshPending;
                        boolean againPull = refreshPendingPull;
                        refreshPending = false;
                        refreshPendingPull = false;
                        if (isFinishing() || isDestroyed()) return;
                        // Isi sama: jangan gambar ulang daftar, itu
                        // yang membuat teks berbayang saat digeser.
                        if (!signature.equals(lastListSignature)) {
                            lastListSignature = signature;
                            clones.clear();
                            clones.addAll(result);
                            adapter.notifyDataSetChanged();
                        }
                        setLoading(false, userCount == 0
                                ? "Belum ada clone. Ketuk Tambah clone untuk mulai."
                                : userCount + " clone.");
                        if (again) refreshClones(againPull);
                    };
                    long elapsed = android.os.SystemClock.uptimeMillis()
                            - refreshStartedAt;
                    if (pullRefresh && elapsed < 500) {
                        main.postDelayed(finish, 500 - elapsed);
                    } else {
                        main.post(finish);
                    }
                } catch (Throwable e) {
                    main.post(() -> {
                        refreshing = false;
                        boolean again = refreshPending;
                        refreshPending = false;
                        refreshPendingPull = false;
                        setLoading(false,
                                "Gagal memuat daftar clone: " + describe(e));
                        if (again) refreshClones();
                    });
                }
            });
        } catch (Throwable e) {
            refreshing = false;
            setLoading(false, "Gagal memuat daftar clone: " + describe(e));
        }
    }

    /** Buka halaman penuh pemilih aplikasi. */
    private void openPicker() {
        List<String> userPackages = new ArrayList<>();
        for (CloneItem item : clones) {
            if (!item.googleService && !item.header) {
                userPackages.add(item.packageName);
            }
        }
        String[] clonedPackages =
                userPackages.toArray(new String[0]);
        Intent intent = new Intent(this, PickerActivity.class);
        intent.putExtra(PickerActivity.EXTRA_CLONED, clonedPackages);
        startActivityForResult(intent, REQUEST_PICK);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_PICK || resultCode != RESULT_OK || data == null) {
            return;
        }
        String packageName = data.getStringExtra(PickerActivity.EXTRA_PACKAGE);
        String label = data.getStringExtra(PickerActivity.EXTRA_LABEL);
        if (packageName == null) return;
        // Aplikasi yang sama boleh di-clone lagi: clone berikutnya
        // masuk ruang terkecil yang belum berisi aplikasi itu.
        int room = nextRoomFor(packageName);
        installClone(new CloneItem(
                label != null ? label : packageName, packageName, null,
                room, false, false));
    }

    private boolean isCloned(String packageName) {
        for (CloneItem item : clones) {
            if (!item.googleService && !item.header
                    && item.packageName.equals(packageName)) return true;
        }
        return false;
    }

    /** Ruang terkecil yang belum berisi clone aplikasi ini. */
    private int nextRoomFor(String packageName) {
        java.util.Set<Integer> occupied = new java.util.HashSet<>();
        for (CloneItem item : clones) {
            if (!item.header && item.packageName.equals(packageName)) {
                occupied.add(item.room);
            }
        }
        int room = 1;
        while (occupied.contains(room)) room++;
        return room;
    }

    private void installClone(CloneItem item) {
        if (isFinishing() || isDestroyed() || executor.isShutdown()) return;
        setLoading(true, "Meng-clone " + item.label + "…");
        try {
        executor.execute(() -> {
            try {
                Rooms.ensureRoom(item.room);
                InstallResult result = BlackBoxCore.get().installPackageAsUser(
                        item.packageName, Rooms.engineUserId(item.room));
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (result != null && result.success) {
                        toast("Clone " + item.label + " siap.");
                        refreshClones();
                    } else {
                        String msg = result != null && result.msg != null
                                ? result.msg : "alasan tidak diketahui";
                        setLoading(false, "Gagal meng-clone " + item.label + ": " + msg);
                    }
                });
            } catch (Throwable e) {
                main.post(() -> setLoading(false,
                        "Gagal meng-clone " + item.label + ": " + describe(e)));
            }
        });
        } catch (Throwable e) {
            setLoading(false, "Gagal meng-clone " + item.label
                    + ": " + describe(e));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions,
                grantResults);
        // Ditolak pun clone tetap dibuka.
        Permissions.handleResult(requestCode);
    }

    private void launchClone(CloneItem item) {
        // Izin lain diminta kontekstual sebelum clone dibuka,
        // hanya yang dideklarasikan aplikasi clone itu.
        Permissions.beforeLaunch(this, theme, item.label,
                item.packageName, () -> doLaunchClone(item));
    }

    private void doLaunchClone(CloneItem item) {
        if (!launching.compareAndSet(false, true)) {
            return;
        }
        // Layar loading penuh (icon clone besar + nama), bukan popup.
        // Launch dan percobaan ulangnya dikerjakan CloneLoadingActivity
        // di latar belakang; kegagalan ditampilkan di layar itu.
        setLoading(false, "Membuka clone " + item.label + "…");
        Intent intent = new Intent(this, CloneLoadingActivity.class);
        intent.putExtra(CloneLoadingActivity.EXTRA_PACKAGE, item.packageName);
        intent.putExtra(CloneLoadingActivity.EXTRA_LABEL, item.label);
        intent.putExtra(CloneLoadingActivity.EXTRA_USER_ID,
                Rooms.engineUserId(item.room));
        try {
            startActivity(intent);
        } catch (Throwable e) {
            setLoading(false, "Clone " + item.label + " gagal dibuka: "
                    + describe(e) + " Coba ketuk lagi.");
            toast("Clone " + item.label + " gagal dibuka. Coba ketuk lagi.");
        } finally {
            launching.set(false);
        }
    }

    /** Tekan lama kartu: pilihan Edit nama / Hapus, Material 3. */
    private void showCloneOptions(CloneItem item) {
        M3.options(this, theme, item.label,
                new String[]{"Edit nama", "Hapus"}, 1, index -> {
                    if (index == 0) {
                        editCloneName(item);
                    } else {
                        confirmDelete(item);
                    }
                });
    }

    /** Edit nama custom clone; kosong kembali ke nama asli. */
    private void editCloneName(CloneItem item) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(M3.body(this, theme,
                "Nama tampil clone ini di ruang " + item.room
                        + ". Kosongkan untuk kembali ke nama asli ("
                        + item.originalLabel() + ")."));
        EditText input = new EditText(this);
        input.setText(item.label);
        input.setSelection(input.getText().length());
        input.setSingleLine(true);
        input.setTextSize(16);
        input.setTextColor(theme.onSurface);
        input.setHint(item.originalLabel());
        input.setHintTextColor(theme.onSurfaceVariant);
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(theme.background);
        inputBg.setCornerRadius(dp(16));
        inputBg.setStroke(Math.max(1, dp(1)), theme.outline);
        input.setBackground(inputBg);
        input.setPadding(dp(16), dp(14), dp(16), dp(14));
        input.setContentDescription("Nama clone");
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        inputParams.topMargin = dp(16);
        box.addView(input, inputParams);
        M3.dialog(this, theme, "Edit nama", box, "Simpan", null,
                () -> saveCustomName(item, input.getText().toString()));
    }

    private void confirmDelete(CloneItem item) {
        // Dialog Material 3 yang sama dengan popup ruang di
        // Pengaturan, bukan dialog gaya lama.
        M3.dialog(this, theme, "Hapus clone " + item.label + "?",
                M3.body(this, theme, "Data clone ini di ruang " + item.room
                        + " akan hilang. Clone lain dan aplikasi aslinya "
                        + "tidak tersentuh."),
                "Hapus", null, () -> deleteClone(item));
    }

    private void deleteClone(CloneItem item) {
        if (isFinishing() || isDestroyed() || executor.isShutdown()) return;
        setLoading(true, "Menghapus clone " + item.label + "…");
        try {
        executor.execute(() -> {
            try {
                BlackBoxCore.get().uninstallPackageAsUser(
                        item.packageName, Rooms.engineUserId(item.room));
                getSharedPreferences("clone_names", MODE_PRIVATE).edit()
                        .remove(item.room + "|" + item.packageName)
                        .apply();
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    toast("Clone " + item.label + " dihapus.");
                    refreshClones();
                });
            } catch (Throwable e) {
                main.post(() -> setLoading(false,
                        "Gagal menghapus clone: " + describe(e)));
            }
        });
        } catch (Throwable e) {
            setLoading(false, "Gagal menghapus clone: " + describe(e));
        }
    }

    /** Nama kelas exception + rantai cause, agar error di layar memberi bukti. */
    private static String describe(Throwable e) {
        StringBuilder sb = new StringBuilder();
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (sb.length() > 0) sb.append(" <- ");
            sb.append(t.getClass().getSimpleName());
            if (t.getMessage() != null) sb.append(": ").append(t.getMessage());
            if (t.getCause() == t) break;
        }
        return sb.toString();
    }

    private void toast(String message) {
        // Snackbar pill gaya Android terbaru, di atas tombol
        // Tambah clone agar tidak menutupinya.
        M3.snackbar(this, theme, message, 112);
    }

    private class CloneAdapter extends ArrayAdapter<CloneItem> {
        private final boolean cloneList;

        CloneAdapter(List<CloneItem> items, boolean cloneList) {
            super(MainActivity.this, 0, items);
            this.cloneList = cloneList;
        }

        @Override
        public int getViewTypeCount() {
            return 3;
        }

        @Override
        public int getItemViewType(int position) {
            CloneItem item = getItem(position);
            if (item == null) return 0;
            if (item.header) return 1;
            return item.googleService ? 2 : 0;
        }

        @Override
        public boolean isEnabled(int position) {
            CloneItem item = getItem(position);
            // Judul kelompok dan kartu layanan Google hanya visualisasi.
            return item == null || (!item.header && !item.googleService);
        }

        private class Holder {
            CloneItem item;
            ImageView icon;
            TextView label;
            TextView pkg;
            TextView delete;
            LinearLayout row;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            CloneItem item = getItem(position);
            if (item != null && item.header) {
                return headerView(item, convertView);
            }
            Holder holder;
            if (convertView == null) {
                holder = new Holder();
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setLayoutParams(new ListView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(72)));
                row.setPadding(dp(12), dp(8), dp(12), dp(8));
                row.setBackground(roundedBg(theme.surfaceContainer, 16));
                holder.row = row;

                holder.icon = new ImageView(MainActivity.this);
                holder.icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                row.addView(holder.icon, new LinearLayout.LayoutParams(dp(48), dp(48)));

                LinearLayout texts = new LinearLayout(MainActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(dp(12), 0, 0, 0);
                holder.label = new TextView(MainActivity.this);
                holder.label.setTextSize(16);
                holder.label.setTextColor(theme.onSurface);
                holder.label.setSingleLine(true);
                holder.label.setEllipsize(
                        android.text.TextUtils.TruncateAt.END);
                texts.addView(holder.label);
                holder.pkg = new TextView(MainActivity.this);
                holder.pkg.setTextSize(12);
                holder.pkg.setTextColor(theme.onSurfaceVariant);
                holder.pkg.setSingleLine(true);
                holder.pkg.setEllipsize(
                        android.text.TextUtils.TruncateAt.END);
                texts.addView(holder.pkg);
                row.addView(texts, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                holder.delete = new TextView(MainActivity.this);
                holder.delete.setText("Hapus");
                holder.delete.setTextSize(14);
                holder.delete.setTextColor(theme.error);
                holder.delete.setGravity(Gravity.CENTER);
                holder.delete.setMinWidth(dp(48));
                holder.delete.setMinHeight(dp(48));
                row.addView(holder.delete);

                // Listener dipasang sekali saat view dibuat, bukan tiap
                // bind saat scroll.
                if (cloneList) {
                    row.setOnClickListener(v -> {
                        if (holder.item != null
                                && !holder.item.googleService) {
                            launchClone(holder.item);
                        }
                    });
                    row.setOnLongClickListener(v -> {
                        if (holder.item != null
                                && !holder.item.googleService) {
                            showCloneOptions(holder.item);
                            return true;
                        }
                        return false;
                    });
                    holder.delete.setOnClickListener(v -> {
                        if (holder.item != null) confirmDelete(holder.item);
                    });
                }
                row.setTag(holder);
                convertView = row;
            } else {
                holder = (Holder) convertView.getTag();
            }

            holder.item = item;
            if (item == null) return convertView;
            if (item.iconBitmap != null) {
                holder.icon.setImageBitmap(item.iconBitmap);
            } else {
                holder.icon.setImageDrawable(item.icon);
            }
            holder.icon.setContentDescription(item.label);
            boolean already = !cloneList && isCloned(item.packageName);
            holder.label.setText(already ? item.label + " (sudah ada clone)" : item.label);
            if (item.googleService) {
                // Hanya icon dan nama: visualisasi, tidak bisa dibuka
                // atau dihapus dari halaman utama.
                holder.pkg.setVisibility(View.GONE);
                holder.delete.setVisibility(View.GONE);
                holder.row.setClickable(false);
                holder.row.setLongClickable(false);
            } else {
                holder.pkg.setVisibility(View.VISIBLE);
                holder.pkg.setText(item.packageName + " · Ruang " + item.room);
                holder.delete.setVisibility(
                        cloneList ? View.VISIBLE : View.GONE);
                holder.delete.setContentDescription("Hapus clone " + item.label);
                holder.row.setClickable(cloneList);
                holder.row.setLongClickable(cloneList);
            }
            return convertView;
        }

        /** Garis tipis + label kelompok layanan Google. */
        private View headerView(CloneItem item, View convertView) {
            LinearLayout box;
            TextView label;
            if (convertView == null) {
                box = new LinearLayout(MainActivity.this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setBackgroundColor(theme.background);
                box.setPadding(dp(4), dp(16), dp(4), dp(4));
                View line = new View(MainActivity.this);
                line.setBackgroundColor(theme.outline);
                box.addView(line, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
                label = new TextView(MainActivity.this);
                label.setTextSize(14);
                label.setTypeface(Typeface.DEFAULT_BOLD);
                label.setTextColor(theme.primary);
                label.setPadding(0, dp(12), 0, 0);
                box.addView(label);
                box.setTag(label);
            } else {
                box = (LinearLayout) convertView;
                label = (TextView) box.getTag();
            }
            label.setText(item.label);
            return box;
        }
    }
}
