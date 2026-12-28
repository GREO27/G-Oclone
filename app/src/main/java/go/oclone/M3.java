package go.oclone;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Dialog dan notifikasi singkat gaya Material 3, dipakai bersama
 * halaman utama dan Pengaturan agar gayanya konsisten: permukaan
 * membulat 28dp mengikuti tema, judul 24sp, isi 14sp, tombol aksi
 * teks di kanan bawah target 48dp, snackbar pill di bawah.
 * Warna dari token Theme yang kontrasnya lulus WCAG AA.
 */
final class M3 {

    private M3() {
    }

    private static int dp(Activity activity, int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value,
                activity.getResources().getDisplayMetrics());
    }

    static TextView body(Activity activity, Theme theme, String text) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextSize(14);
        view.setTextColor(theme.onSurfaceVariant);
        view.setLineSpacing(0, 1.35f);
        return view;
    }

    /**
     * Dialog Material 3. Bila checks tidak null, tombol positif
     * hanya aktif bila ada pilihan tercentang yang aktif.
     */
    static void dialog(Activity activity, Theme theme, String title,
                       View content, String positiveText,
                       List<android.widget.CheckBox> checks,
                       Runnable onPositive) {
        dialog(activity, theme, title, content, positiveText, checks,
                onPositive, null);
    }

    static void dialog(Activity activity, Theme theme, String title,
                       View content, String positiveText,
                       List<android.widget.CheckBox> checks,
                       Runnable onPositive, Runnable onCancel) {
        dialog(activity, theme, title, content, positiveText, checks,
                onPositive, onCancel, "Batal");
    }

    static void dialog(Activity activity, Theme theme, String title,
                       View content, String positiveText,
                       List<android.widget.CheckBox> checks,
                       Runnable onPositive, Runnable onCancel,
                       String cancelText) {
        // Dialog di activity yang sedang ditutup melempar
        // BadTokenException; lewati saja.
        if (activity.isFinishing() || activity.isDestroyed()) {
            if (onCancel != null) onCancel.run();
            return;
        }
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 24), dp(activity, 24),
                dp(activity, 24), dp(activity, 16));
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(theme.surfaceContainer);
        surface.setCornerRadius(dp(activity, 28));
        root.setBackground(surface);

        TextView titleView = new TextView(activity);
        titleView.setText(title);
        titleView.setTextSize(24);
        titleView.setTextColor(theme.onSurface);
        root.addView(titleView);

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(content);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollParams.topMargin = dp(activity, 16);
        root.addView(scroll, scrollParams);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsParams.topMargin = dp(activity, 16);
        root.addView(actions, actionsParams);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(root)
                .create();
        // Tombol kembali / ketuk di luar = batal: onCancel harus
        // tetap jalan (mis. dialog izin: clone tetap dibuka,
        // bukan menggantung dan menahan activity).
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        final boolean[] settled = {false};
        dialog.setOnCancelListener(d -> {
            if (settled[0]) return;
            settled[0] = true;
            if (onCancel != null) onCancel.run();
        });
        // Jalur cadangan: dialog tertutup dengan cara apa pun selain
        // tombol positif/batal (tombol kembali, ketuk luar) tetap
        // menjalankan onCancel. Untuk dialog izin artinya clone
        // tetap dibuka.
        dialog.setOnDismissListener(d -> {
            if (settled[0]) return;
            settled[0] = true;
            if (onCancel != null) onCancel.run();
        });

        Button cancel = actionButton(activity, theme, cancelText);
        cancel.setOnClickListener(v -> {
            if (settled[0]) return;
            settled[0] = true;
            dialog.dismiss();
            if (onCancel != null) onCancel.run();
        });
        actions.addView(cancel);
        Button positive = actionButton(activity, theme, positiveText);
        positive.setOnClickListener(v -> {
            if (settled[0]) return;
            settled[0] = true;
            dialog.dismiss();
            onPositive.run();
        });
        actions.addView(positive);

        if (checks != null) {
            Runnable update = () -> {
                boolean any = false;
                for (android.widget.CheckBox check : checks) {
                    if (check.isEnabled() && check.isChecked()) any = true;
                }
                positive.setEnabled(any);
            };
            for (android.widget.CheckBox check : checks) {
                check.setOnCheckedChangeListener(
                        (button, checked) -> update.run());
            }
            update.run();
        }

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(dp(activity, 420),
                    activity.getResources().getDisplayMetrics().widthPixels
                            - dp(activity, 48));
            dialog.getWindow().setLayout(width,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static Button actionButton(Activity activity, Theme theme,
                                       String text) {
        Button button = new Button(activity);
        button.setText(text);
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(theme.primary);
        button.setAllCaps(false);
        button.setMinHeight(dp(activity, 48));
        button.setMinimumHeight(dp(activity, 48));
        button.setPadding(dp(activity, 12), 0, dp(activity, 12), 0);
        button.setBackgroundColor(Color.TRANSPARENT);
        Theme.flat(button);
        return button;
    }


    /**
     * Dialog pilihan Material 3: tiap pilihan baris 56dp membulat,
     * ketuk langsung menjalankan aksinya. Pilihan berbahaya
     * (dangerIndex) berwarna error.
     */
    static void options(Activity activity, Theme theme, String title,
                        String[] labels, int dangerIndex,
                        java.util.function.IntConsumer onPick) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 24), dp(activity, 24),
                dp(activity, 24), dp(activity, 16));
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(theme.surfaceContainer);
        surface.setCornerRadius(dp(activity, 28));
        root.setBackground(surface);
        TextView titleView = new TextView(activity);
        titleView.setText(title);
        titleView.setTextSize(24);
        titleView.setTextColor(theme.onSurface);
        root.addView(titleView);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(root).create();
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView row = new TextView(activity);
            row.setText(labels[i]);
            row.setTextSize(16);
            row.setTextColor(i == dangerIndex ? theme.error : theme.onSurface);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(activity, 16), 0, dp(activity, 16), 0);
            row.setContentDescription(labels[i]);
            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setColor(theme.background);
            rowBg.setCornerRadius(dp(activity, 16));
            row.setBackground(rowBg);
            row.setOnClickListener(v -> {
                dialog.dismiss();
                onPick.accept(index);
            });
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 56));
            rowParams.topMargin = dp(activity, 12);
            root.addView(row, rowParams);
        }
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsParams.topMargin = dp(activity, 16);
        root.addView(actions, actionsParams);
        Button cancel = actionButton(activity, theme, "Batal");
        cancel.setOnClickListener(v -> dialog.dismiss());
        actions.addView(cancel);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(dp(activity, 420),
                    activity.getResources().getDisplayMetrics().widthPixels
                            - dp(activity, 48));
            dialog.getWindow().setLayout(width,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static TextView currentSnackbar;
    private static final Handler SNACKBAR_HANDLER =
            new Handler(Looper.getMainLooper());
    private static Runnable snackbarTimeout;

    /**
     * Notifikasi singkat gaya Android terbaru: pill membulat di
     * bawah layar, latar inverse mengikuti tema, hilang sendiri.
     * bottomMarginDp memberi ruang agar tidak menutupi tombol
     * utama di bawah layar secara permanen.
     */
    static void snackbar(Activity activity, Theme theme, String message,
                         int bottomMarginDp) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        View decor = activity.getWindow() != null
                ? activity.getWindow().getDecorView() : null;
        if (!(decor instanceof FrameLayout)) return;
        FrameLayout host = (FrameLayout) decor;
        if (snackbarTimeout != null) {
            SNACKBAR_HANDLER.removeCallbacks(snackbarTimeout);
            snackbarTimeout = null;
        }
        if (currentSnackbar != null && currentSnackbar.getParent() != null) {
            ((ViewGroup) currentSnackbar.getParent())
                    .removeView(currentSnackbar);
        }
        currentSnackbar = null;
        TextView pill = new TextView(activity);
        pill.setText(message);
        pill.setTextSize(14);
        pill.setTextColor(theme.background);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(activity, 20), dp(activity, 14),
                dp(activity, 20), dp(activity, 14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.onSurface);
        bg.setCornerRadius(dp(activity, 16));
        pill.setBackground(bg);
        pill.setElevation(dp(activity, 6));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        params.leftMargin = dp(activity, 20);
        params.rightMargin = dp(activity, 20);
        params.bottomMargin = dp(activity, bottomMarginDp);
        pill.setAlpha(0f);
        host.addView(pill, params);
        currentSnackbar = pill;
        pill.animate().alpha(1f).setDuration(180).start();
        snackbarTimeout = () -> {
            if (pill.getParent() == null) return;
            pill.animate().alpha(0f).setDuration(220)
                    .withEndAction(() -> {
                        if (pill.getParent() != null) {
                            ((ViewGroup) pill.getParent()).removeView(pill);
                        }
                        if (currentSnackbar == pill) currentSnackbar = null;
                    }).start();
        };
        SNACKBAR_HANDLER.postDelayed(snackbarTimeout, 3200);
    }
}
