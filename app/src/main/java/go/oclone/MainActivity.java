package go.oclone;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.core.system.user.BUserInfo;
import top.niunaijun.blackbox.entity.pm.InstallResult;

/**
 * UI G'Oclone: daftar clone, tambah clone dari aplikasi terpasang,
 * buka clone (ketuk), hapus clone (tekan lama / tombol Hapus),
 * pengaturan lewat ikon titik tiga.
 * Satu ruang virtual (user pertama, biasanya 0); satu clone per aplikasi.
 */
public class MainActivity extends Activity {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    /** Cache label+icon per package agar daftar tidak dimuat ulang tiap refresh. */
    private static final Map<String, CloneItem> ITEM_CACHE = new HashMap<>();
    private static List<CloneItem> candidatesCache;
    private static long candidatesCacheTime;

    private Theme theme;
    private int appliedThemeMode = -1;
    private boolean appliedDark;

    private TextView statusView;
    private ProgressBar progressView;
    private ListView listView;
    private Button addButton;
    private Button filesButton;

    private int userId = 0;
    private final List<CloneItem> clones = new ArrayList<>();

    private static class CloneItem {
        final String label;
        final String packageName;
        final Drawable icon;

        CloneItem(String label, String packageName, Drawable icon) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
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
        LogStore.log(this, "G'Oclone dibuka");
        try {
            BlackBoxCore.get().onAfterMainActivityOnCreate(this);
        } catch (Throwable ignored) {
        }
        try {
            BlackBoxCore.get().addServiceAvailableCallback(() -> main.post(this::refreshClones));
        } catch (Throwable e) {
            setLoading(false, "Mesin clone tidak siap: " + describe(e));
            LogStore.log(this, "Mesin clone tidak siap: " + describe(e));
        }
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
            recreate();
            return;
        }
        updateFilesButton();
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
        root.setPadding(dp(20), dp(16), dp(20), dp(20));

        // Top app bar: judul + titik tiga (Pengaturan).
        LinearLayout appBar = new LinearLayout(this);
        appBar.setOrientation(LinearLayout.HORIZONTAL);
        appBar.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("G'Oclone");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(theme.onSurface);
        appBar.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageButton overflow = new ImageButton(this);
        overflow.setImageResource(R.drawable.ic_more_vert);
        overflow.setColorFilter(theme.onSurface);
        overflow.setBackground(roundedBg(theme.surfaceContainer, 24));
        overflow.setContentDescription("Pengaturan");
        overflow.setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        appBar.addView(overflow, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(appBar);

        TextView subtitle = new TextView(this);
        subtitle.setText("Clone aplikasi di ruang terpisah. Ketuk untuk membuka, tekan lama untuk menghapus.");
        subtitle.setTextSize(14);
        subtitle.setTextColor(theme.onSurfaceVariant);
        subtitle.setLineSpacing(0, 1.3f);
        subtitle.setPadding(0, dp(4), 0, dp(12));
        root.addView(subtitle);

        filesButton = new Button(this);
        filesButton.setText("Izinkan akses file (dibutuhkan clone)");
        filesButton.setTextSize(14);
        filesButton.setAllCaps(false);
        filesButton.setTextColor(theme.onPrimaryContainer);
        filesButton.setBackground(roundedBg(theme.primaryContainer, 24));
        filesButton.setMinHeight(dp(48));
        filesButton.setOnClickListener(v -> {
            try {
                BlackBoxCore.get().requestAllFilesAccess(this);
            } catch (Throwable e) {
                toast("Tidak bisa membuka pengaturan akses file: " + describe(e));
            }
        });
        root.addView(filesButton);

        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPadding(0, dp(8), 0, dp(8));

        progressView = Theme.loadingIndicator(this, theme.primary);
        progressView.setVisibility(View.GONE);
        statusRow.addView(progressView, new LinearLayout.LayoutParams(dp(24), dp(24)));

        statusView = new TextView(this);
        statusView.setTextSize(14);
        statusView.setTextColor(theme.onSurfaceVariant);
        statusView.setPadding(dp(8), 0, 0, 0);
        statusRow.addView(statusView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(statusRow);

        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(dp(8));
        root.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        addButton = new Button(this);
        addButton.setText("Tambah clone");
        addButton.setTextSize(16);
        addButton.setAllCaps(false);
        addButton.setTextColor(theme.onPrimary);
        addButton.setBackground(roundedBg(theme.primary, 28));
        addButton.setMinHeight(dp(56));
        addButton.setOnClickListener(v -> showInstalledApps());
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addParams.topMargin = dp(12);
        root.addView(addButton, addParams);

        setContentView(root);
        setLoading(true, "Menyiapkan ruang clone…");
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
        progressView.setVisibility(loading ? View.VISIBLE : View.GONE);
        addButton.setEnabled(!loading);
        if (message != null) {
            statusView.setText(message);
        }
    }

    private int ensureUser() {
        List<BUserInfo> users = BlackBoxCore.get().getUsers();
        if (users == null || users.isEmpty()) {
            BlackBoxCore.get().createUser(0);
            return 0;
        }
        return users.get(0).id;
    }

    private CloneItem itemFor(PackageManager pm, ApplicationInfo info) {
        CloneItem cached = ITEM_CACHE.get(info.packageName);
        if (cached != null) return cached;
        CharSequence label = info.loadLabel(pm);
        CloneItem item = new CloneItem(
                label != null ? label.toString() : info.packageName,
                info.packageName,
                info.loadIcon(pm));
        ITEM_CACHE.put(info.packageName, item);
        return item;
    }

    private void refreshClones() {
        if (isFinishing() || isDestroyed() || executor.isShutdown()) return;
        setLoading(true, "Memuat daftar clone…");
        try {
            executor.execute(() -> {
                try {
                    userId = ensureUser();
                    List<ApplicationInfo> installed =
                            BlackBoxCore.get().getInstalledApplications(0, userId);
                    List<CloneItem> result = new ArrayList<>();
                    PackageManager pm = getPackageManager();
                    if (installed != null) {
                        for (ApplicationInfo info : installed) {
                            if (info.packageName.equals(getPackageName())) continue;
                            // Layanan Google di ruang clone bukan clone pengguna.
                            if (info.packageName.startsWith("com.google.android.gms")
                                    || info.packageName.equals("com.google.android.gsf")
                                    || info.packageName.equals("com.android.vending")) {
                                continue;
                            }
                            result.add(itemFor(pm, info));
                        }
                    }
                    Collections.sort(result, (a, b) -> a.label.compareToIgnoreCase(b.label));
                    main.post(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        clones.clear();
                        clones.addAll(result);
                        listView.setAdapter(new CloneAdapter(clones, true));
                        setLoading(false, clones.isEmpty()
                                ? "Belum ada clone. Ketuk Tambah clone untuk mulai."
                                : clones.size() + " clone di ruang ini.");
                    });
                } catch (Throwable e) {
                    LogStore.log(this, "Gagal memuat daftar clone: " + describe(e));
                    main.post(() -> setLoading(false,
                            "Gagal memuat daftar clone: " + describe(e)));
                }
            });
        } catch (Throwable e) {
            setLoading(false, "Gagal memuat daftar clone: " + describe(e));
        }
    }

    private void showInstalledApps() {
        setLoading(true, "Memuat aplikasi terpasang…");
        executor.execute(() -> {
            try {
                List<CloneItem> candidates;
                long now = System.currentTimeMillis();
                if (candidatesCache != null && now - candidatesCacheTime < 5 * 60 * 1000) {
                    candidates = candidatesCache;
                } else {
                    PackageManager pm = getPackageManager();
                    List<ApplicationInfo> all = pm.getInstalledApplications(0);
                    candidates = new ArrayList<>();
                    for (ApplicationInfo info : all) {
                        if (info.packageName.equals(getPackageName())) continue;
                        if (pm.getLaunchIntentForPackage(info.packageName) == null) continue;
                        candidates.add(itemFor(pm, info));
                    }
                    Collections.sort(candidates,
                            (a, b) -> a.label.compareToIgnoreCase(b.label));
                    candidatesCache = candidates;
                    candidatesCacheTime = now;
                }
                final List<CloneItem> pickerItems = candidates;
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setLoading(false, clones.isEmpty()
                            ? "Belum ada clone. Ketuk Tambah clone untuk mulai."
                            : clones.size() + " clone di ruang ini.");
                    showPicker(pickerItems);
                });
            } catch (Throwable e) {
                LogStore.log(this, "Gagal memuat aplikasi: " + describe(e));
                main.post(() -> setLoading(false,
                        "Gagal memuat aplikasi: " + describe(e)));
            }
        });
    }

    /** Pemilih aplikasi dengan icon + pencarian. */
    private void showPicker(List<CloneItem> candidates) {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(8), dp(16), 0);

        EditText search = new EditText(this);
        search.setHint("Cari aplikasi");
        search.setTextSize(16);
        search.setTextColor(theme.onSurface);
        search.setHintTextColor(theme.onSurfaceVariant);
        search.setMinHeight(dp(48));
        search.setSingleLine(true);
        content.addView(search);

        ListView pickerList = new ListView(this);
        pickerList.setDivider(null);
        pickerList.setDividerHeight(dp(4));
        content.addView(pickerList, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(420)));

        List<CloneItem> shown = new ArrayList<>(candidates);
        CloneAdapter adapter = new CloneAdapter(shown, false);
        pickerList.setAdapter(adapter);

        AlertDialog dialog = new AlertDialog.Builder(this, theme.dialogTheme())
                .setTitle("Pilih aplikasi untuk di-clone")
                .setView(content)
                .setNegativeButton("Batal", null)
                .create();

        pickerList.setOnItemClickListener((parent, view, position, id) -> {
            CloneItem item = shown.get(position);
            dialog.dismiss();
            if (isCloned(item.packageName)) {
                toast(item.label + " sudah ada clone-nya di ruang ini.");
            } else {
                installClone(item);
            }
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s.toString().trim().toLowerCase();
                shown.clear();
                for (CloneItem item : candidates) {
                    if (query.isEmpty()
                            || item.label.toLowerCase().contains(query)
                            || item.packageName.toLowerCase().contains(query)) {
                        shown.add(item);
                    }
                }
                adapter.notifyDataSetChanged();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        dialog.show();
    }

    private boolean isCloned(String packageName) {
        for (CloneItem item : clones) {
            if (item.packageName.equals(packageName)) return true;
        }
        return false;
    }

    private void installClone(CloneItem item) {
        setLoading(true, "Meng-clone " + item.label + "…");
        executor.execute(() -> {
            try {
                InstallResult result =
                        BlackBoxCore.get().installPackageAsUser(item.packageName, userId);
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (result != null && result.success) {
                        toast("Clone " + item.label + " siap.");
                        LogStore.log(this, "Clone dibuat: " + item.packageName);
                        refreshClones();
                    } else {
                        String msg = result != null && result.msg != null
                                ? result.msg : "alasan tidak diketahui";
                        setLoading(false, "Gagal meng-clone " + item.label + ": " + msg);
                        LogStore.log(this, "Gagal meng-clone " + item.packageName + ": " + msg);
                    }
                });
            } catch (Throwable e) {
                LogStore.log(this, "Gagal meng-clone " + item.packageName + ": " + describe(e));
                main.post(() -> setLoading(false,
                        "Gagal meng-clone " + item.label + ": " + describe(e)));
            }
        });
    }

    /** Layar loading Material 3 saat clone dibuka: icon aplikasi + indikator. */
    private Dialog showLaunchLoading(CloneItem item) {
        Dialog dialog = new Dialog(this, theme.dialogTheme());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setBackground(roundedBg(theme.surfaceContainer, 28));
        content.setPadding(dp(32), dp(32), dp(32), dp(32));

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(item.icon);
        icon.setContentDescription(item.label);
        content.addView(icon, new LinearLayout.LayoutParams(dp(64), dp(64)));

        ProgressBar indicator = Theme.loadingIndicator(this, theme.primary);
        LinearLayout.LayoutParams indicatorParams =
                new LinearLayout.LayoutParams(dp(40), dp(40));
        indicatorParams.topMargin = dp(20);
        content.addView(indicator, indicatorParams);

        TextView text = new TextView(this);
        text.setText("Membuka " + item.label + "…");
        text.setTextSize(16);
        text.setTextColor(theme.onSurface);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, dp(16), 0, 0);
        content.addView(text);

        dialog.setContentView(content);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
        }
        dialog.show();
        return dialog;
    }

    private void launchClone(CloneItem item) {
        Dialog loading = showLaunchLoading(item);
        LogStore.log(this, "Clone dibuka: " + item.packageName);
        executor.execute(() -> {
            boolean ok;
            String error = null;
            try {
                ok = BlackBoxCore.get().launchApk(item.packageName, userId);
            } catch (Throwable e) {
                ok = false;
                error = describe(e);
            }
            final boolean launched = ok;
            final String launchError = error;
            main.postDelayed(() -> {
                if (loading.isShowing()) loading.dismiss();
                if (isFinishing() || isDestroyed()) return;
                setLoading(false, launched
                        ? "Clone " + item.label + " dibuka."
                        : "Clone " + item.label + " gagal dibuka"
                                + (launchError != null ? ": " + launchError : "."));
                if (!launched) {
                    LogStore.log(this, "Clone gagal dibuka " + item.packageName
                            + (launchError != null ? ": " + launchError : ""));
                }
            }, launched ? 600 : 0);
        });
    }

    private void confirmDelete(CloneItem item) {
        new AlertDialog.Builder(this, theme.dialogTheme())
                .setTitle("Hapus clone " + item.label + "?")
                .setMessage("Data clone ini akan hilang. Aplikasi aslinya tidak tersentuh.")
                .setPositiveButton("Hapus", (dialog, which) -> deleteClone(item))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void deleteClone(CloneItem item) {
        setLoading(true, "Menghapus clone " + item.label + "…");
        executor.execute(() -> {
            try {
                BlackBoxCore.get().uninstallPackageAsUser(item.packageName, userId);
                LogStore.log(this, "Clone dihapus: " + item.packageName);
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    toast("Clone " + item.label + " dihapus.");
                    refreshClones();
                });
            } catch (Throwable e) {
                LogStore.log(this, "Gagal menghapus clone " + item.packageName + ": " + describe(e));
                main.post(() -> setLoading(false,
                        "Gagal menghapus clone: " + describe(e)));
            }
        });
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
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private class CloneAdapter extends ArrayAdapter<CloneItem> {
        private final boolean cloneList;

        CloneAdapter(List<CloneItem> items, boolean cloneList) {
            super(MainActivity.this, 0, items);
            this.cloneList = cloneList;
        }

        private class Holder {
            ImageView icon;
            TextView label;
            TextView pkg;
            TextView delete;
            LinearLayout row;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            CloneItem item = getItem(position);
            Holder holder;
            if (convertView == null) {
                holder = new Holder();
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(dp(72));
                row.setPadding(dp(12), dp(8), dp(12), dp(8));
                row.setBackground(roundedBg(theme.surfaceContainer, 16));
                holder.row = row;

                holder.icon = new ImageView(MainActivity.this);
                row.addView(holder.icon, new LinearLayout.LayoutParams(dp(48), dp(48)));

                LinearLayout texts = new LinearLayout(MainActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(dp(12), 0, 0, 0);
                holder.label = new TextView(MainActivity.this);
                holder.label.setTextSize(16);
                holder.label.setTextColor(theme.onSurface);
                texts.addView(holder.label);
                holder.pkg = new TextView(MainActivity.this);
                holder.pkg.setTextSize(12);
                holder.pkg.setTextColor(theme.onSurfaceVariant);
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

                row.setTag(holder);
                convertView = row;
            } else {
                holder = (Holder) convertView.getTag();
            }

            holder.icon.setImageDrawable(item.icon);
            holder.icon.setContentDescription(item.label);
            boolean already = !cloneList && isCloned(item.packageName);
            holder.label.setText(already ? item.label + " (sudah ada clone)" : item.label);
            holder.pkg.setText(item.packageName);
            holder.delete.setVisibility(cloneList ? View.VISIBLE : View.GONE);
            holder.delete.setContentDescription("Hapus clone " + item.label);
            holder.delete.setOnClickListener(v -> confirmDelete(item));
            if (cloneList) {
                holder.row.setOnClickListener(v -> launchClone(item));
                holder.row.setOnLongClickListener(v -> {
                    confirmDelete(item);
                    return true;
                });
            } else {
                holder.row.setOnClickListener(null);
                holder.row.setOnLongClickListener(null);
            }
            return convertView;
        }
    }
}
