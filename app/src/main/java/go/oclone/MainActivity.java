package go.oclone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.core.system.user.BUserInfo;
import top.niunaijun.blackbox.entity.pm.InstallResult;

/**
 * UI minimal v0.1: daftar clone, tambah clone dari aplikasi terpasang,
 * buka clone (ketuk), hapus clone (tekan lama).
 * Satu ruang virtual (user pertama, biasanya 0); satu clone per aplikasi.
 */
public class MainActivity extends Activity {

    private static final int COLOR_TEXT = Color.parseColor("#111827");
    private static final int COLOR_SECONDARY = Color.parseColor("#374151");
    private static final int COLOR_PRIMARY = Color.parseColor("#0B57D0");
    private static final int COLOR_DANGER = Color.parseColor("#B3261E");

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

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
        buildUi();
        try {
            BlackBoxCore.get().onAfterMainActivityOnCreate(this);
        } catch (Throwable ignored) {
        }
        try {
            BlackBoxCore.get().addServiceAvailableCallback(() -> main.post(this::refreshClones));
        } catch (Throwable e) {
            setLoading(false, "Mesin clone tidak siap: " + describe(e));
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
        updateFilesButton();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        root.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView title = new TextView(this);
        title.setText("G'Oclone");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(COLOR_TEXT);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Clone aplikasi di ruang terpisah. Ketuk untuk membuka, tekan lama untuk menghapus.");
        subtitle.setTextSize(14);
        subtitle.setTextColor(COLOR_SECONDARY);
        subtitle.setPadding(0, dp(4), 0, dp(12));
        root.addView(subtitle);

        filesButton = new Button(this);
        filesButton.setText("Izinkan akses file (dibutuhkan clone)");
        filesButton.setMinHeight(dp(48));
        filesButton.setOnClickListener(v -> {
            try {
                BlackBoxCore.get().requestAllFilesAccess(this);
            } catch (Throwable e) {
                toast("Tidak bisa membuka pengaturan akses file: " + describe(e));
            }
        });
        root.addView(filesButton);

        statusView = new TextView(this);
        statusView.setTextSize(14);
        statusView.setTextColor(COLOR_SECONDARY);
        statusView.setPadding(0, dp(8), 0, dp(8));
        root.addView(statusView);

        progressView = new ProgressBar(this);
        progressView.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        progressParams.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(progressView, progressParams);

        listView = new ListView(this);
        listView.setDividerHeight(dp(1));
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(listView, listParams);

        addButton = new Button(this);
        addButton.setText("Tambah clone");
        addButton.setTextColor(Color.WHITE);
        addButton.setBackgroundColor(COLOR_PRIMARY);
        addButton.setMinHeight(dp(48));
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
        filesButton.setVisibility(needed ? View.VISIBLE : View.GONE);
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
                        CharSequence label = info.loadLabel(pm);
                        result.add(new CloneItem(
                                label != null ? label.toString() : info.packageName,
                                info.packageName,
                                info.loadIcon(pm)));
                    }
                }
                Collections.sort(result, (a, b) -> a.label.compareToIgnoreCase(b.label));
                main.post(() -> {
                    clones.clear();
                    clones.addAll(result);
                    listView.setAdapter(new CloneAdapter(clones));
                    setLoading(false, clones.isEmpty()
                            ? "Belum ada clone. Ketuk Tambah clone untuk mulai."
                            : clones.size() + " clone di ruang ini.");
                });
            } catch (Throwable e) {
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
                PackageManager pm = getPackageManager();
                List<ApplicationInfo> all = pm.getInstalledApplications(0);
                List<CloneItem> candidates = new ArrayList<>();
                for (ApplicationInfo info : all) {
                    if (info.packageName.equals(getPackageName())) continue;
                    if (pm.getLaunchIntentForPackage(info.packageName) == null) continue;
                    CharSequence label = info.loadLabel(pm);
                    candidates.add(new CloneItem(
                            label != null ? label.toString() : info.packageName,
                            info.packageName,
                            info.loadIcon(pm)));
                }
                Collections.sort(candidates, (a, b) -> a.label.compareToIgnoreCase(b.label));
                main.post(() -> {
                    setLoading(false, clones.isEmpty()
                            ? "Belum ada clone. Ketuk Tambah clone untuk mulai."
                            : clones.size() + " clone di ruang ini.");
                    String[] labels = new String[candidates.size()];
                    for (int i = 0; i < candidates.size(); i++) {
                        CloneItem item = candidates.get(i);
                        labels[i] = isCloned(item.packageName)
                                ? item.label + " (sudah ada clone)"
                                : item.label;
                    }
                    new AlertDialog.Builder(this)
                            .setTitle("Pilih aplikasi untuk di-clone")
                            .setItems(labels, (dialog, which) -> {
                                CloneItem item = candidates.get(which);
                                if (isCloned(item.packageName)) {
                                    toast(item.label + " sudah ada clone-nya di ruang ini.");
                                } else {
                                    installClone(item);
                                }
                            })
                            .setNegativeButton("Batal", null)
                            .show();
                });
            } catch (Throwable e) {
                main.post(() -> setLoading(false,
                        "Gagal memuat aplikasi: " + describe(e)));
            }
        });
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
    }

    private void launchClone(CloneItem item) {
        setLoading(true, "Membuka clone " + item.label + "…");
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
            main.post(() -> setLoading(false, launched
                    ? "Clone " + item.label + " dibuka."
                    : "Clone " + item.label + " gagal dibuka"
                            + (launchError != null ? ": " + launchError : ".")));
        });
    }

    private void confirmDelete(CloneItem item) {
        new AlertDialog.Builder(this)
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
                main.post(() -> {
                    toast("Clone " + item.label + " dihapus.");
                    refreshClones();
                });
            } catch (Throwable e) {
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
        CloneAdapter(List<CloneItem> items) {
            super(MainActivity.this, 0, items);
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            CloneItem item = getItem(position);
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(64));
            row.setPadding(dp(8), dp(8), dp(8), dp(8));

            ImageView icon = new ImageView(MainActivity.this);
            icon.setImageDrawable(item.icon);
            icon.setContentDescription(item.label);
            row.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));

            LinearLayout texts = new LinearLayout(MainActivity.this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(12), 0, 0, 0);

            TextView label = new TextView(MainActivity.this);
            label.setText(item.label);
            label.setTextSize(16);
            label.setTextColor(COLOR_TEXT);
            texts.addView(label);

            TextView pkg = new TextView(MainActivity.this);
            pkg.setText(item.packageName);
            pkg.setTextSize(12);
            pkg.setTextColor(COLOR_SECONDARY);
            texts.addView(pkg);

            row.addView(texts, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView delete = new TextView(MainActivity.this);
            delete.setText("Hapus");
            delete.setTextSize(14);
            delete.setTextColor(COLOR_DANGER);
            delete.setGravity(Gravity.CENTER);
            delete.setMinWidth(dp(48));
            delete.setMinHeight(dp(48));
            delete.setContentDescription("Hapus clone " + item.label);
            delete.setOnClickListener(v -> confirmDelete(item));
            row.addView(delete);

            row.setOnClickListener(v -> launchClone(item));
            row.setOnLongClickListener(v -> {
                confirmDelete(item);
                return true;
            });
            return row;
        }
    }
}
