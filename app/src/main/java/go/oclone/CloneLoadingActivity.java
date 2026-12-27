package go.oclone;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import top.niunaijun.blackbox.BlackBoxCore;

/**
 * Layar loading penuh saat masuk clone, sesuai maksud Greo: icon
 * aplikasi clone besar di tengah, nama aplikasi di bawahnya, latar
 * polos mengikuti tema. Bukan popup/dialog.
 *
 * Launch clone dikerjakan di latar belakang dengan percobaan ulang
 * terbatas. Berhasil: layar ini selesai dan clone tampil. Gagal:
 * pesan kesalahan ditampilkan di layar ini dengan tombol Kembali,
 * tercatat di log, tidak mental diam-diam.
 */
public class CloneLoadingActivity extends Activity {

    static final String EXTRA_PACKAGE = "package";
    static final String EXTRA_LABEL = "label";
    static final String EXTRA_USER_ID = "user_id";

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicBoolean launching = new AtomicBoolean(false);

    private Theme theme;
    private TextView statusView;
    private Button backButton;

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        theme = Theme.current(this);
        theme.applyTo(this);

        String packageName = getIntent().getStringExtra(EXTRA_PACKAGE);
        String label = getIntent().getStringExtra(EXTRA_LABEL);
        int userId = getIntent().getIntExtra(EXTRA_USER_ID, 0);
        if (label == null || label.isEmpty()) label = packageName;

        buildUi(label);
        if (packageName == null || packageName.isEmpty()) {
            showError("Paket clone tidak diketahui.");
            return;
        }
        loadIcon(packageName, label);
        launch(packageName, label, userId);
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private void buildUi(String label) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(theme.background);
        root.setPadding(dp(32), dp(32), dp(32), dp(32));

        ImageView icon = new ImageView(this);
        icon.setId(android.R.id.icon);
        icon.setContentDescription(label);
        // Placeholder icon aplikasi sendiri sampai icon clone termuat.
        try {
            icon.setImageDrawable(getPackageManager()
                    .getApplicationIcon(getPackageName()));
        } catch (Throwable ignored) {
        }
        root.addView(icon, new LinearLayout.LayoutParams(dp(96), dp(96)));

        TextView name = new TextView(this);
        name.setText(label);
        name.setTextSize(20);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(theme.onSurface);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(20), 0, 0);
        root.addView(name, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        statusView = new TextView(this);
        statusView.setTextSize(14);
        statusView.setTextColor(theme.onSurfaceVariant);
        statusView.setGravity(Gravity.CENTER);
        statusView.setLineSpacing(0, 1.3f);
        statusView.setPadding(0, dp(12), 0, 0);
        root.addView(statusView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        backButton = new Button(this);
        backButton.setText("Kembali");
        backButton.setTextSize(16);
        backButton.setAllCaps(false);
        backButton.setTextColor(theme.onPrimary);
        backButton.setMinHeight(dp(56));
        backButton.setGravity(Gravity.CENTER);
        backButton.setIncludeFontPadding(true);
        backButton.setPadding(dp(16), dp(16), dp(16), dp(16));
        Theme.flat(backButton);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.primary);
        bg.setCornerRadius(dp(28));
        backButton.setBackground(bg);
        backButton.setVisibility(View.GONE);
        backButton.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        backParams.topMargin = dp(24);
        root.addView(backButton, backParams);

        setContentView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** Icon clone dimuat di latar belakang agar layar tampil cepat. */
    private void loadIcon(String packageName, String label) {
        executor.execute(() -> {
            Drawable icon = null;
            try {
                icon = getPackageManager().getApplicationIcon(packageName);
            } catch (Throwable ignored) {
            }
            if (icon == null) return;
            final Drawable loaded = icon;
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                ImageView view = findViewById(android.R.id.icon);
                if (view != null) view.setImageDrawable(loaded);
            });
        });
    }

    private void launch(String packageName, String label, int userId) {
        if (!launching.compareAndSet(false, true)) return;
        LogStore.log(this, "Clone dibuka: " + packageName);
        executor.execute(() -> {
            boolean ok = false;
            String error = null;
            // launchApk mengembalikan false bila launch intent tidak
            // ditemukan, dan service engine bisa belum siap sesudah
            // proses host baru hidup. Coba ulang terbatas di latar
            // belakang, catat tiap percobaan.
            for (int attempt = 1; attempt <= 3 && !ok; attempt++) {
                try {
                    BlackBoxCore core = BlackBoxCore.get();
                    if (!core.isServicesAvailable()) {
                        core.areServicesAvailable();
                        core.waitForServicesAvailable(2000);
                    }
                    ok = core.launchApk(packageName, userId);
                    error = ok ? null
                            : "launch intent tidak ditemukan atau service belum siap";
                } catch (Throwable e) {
                    ok = false;
                    error = describe(e);
                }
                LogStore.log(this, "Percobaan buka clone " + packageName
                        + " ke-" + attempt + ": " + (ok ? "berhasil" : "gagal"
                        + (error != null ? " (" + error + ")" : "")));
                if (!ok && attempt < 3) {
                    try {
                        Thread.sleep(700);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
            final boolean launched = ok;
            final String launchError = error;
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (launched) {
                    // Clone tampil di depan; layar loading selesai.
                    finish();
                } else {
                    LogStore.log(this, "Clone gagal dibuka " + packageName
                            + (launchError != null ? ": " + launchError : ""));
                    showError("Clone " + label + " gagal dibuka"
                            + (launchError != null ? ": " + launchError : ".")
                            + " Coba ketuk lagi dari daftar clone.");
                }
            });
        });
    }

    private void showError(String message) {
        if (statusView != null) statusView.setText(message);
        if (backButton != null) backButton.setVisibility(View.VISIBLE);
    }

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
}
