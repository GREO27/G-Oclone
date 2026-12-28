package go.oclone;

import android.app.Activity;
import android.app.UiModeManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.provider.Settings;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.ProgressBar;

import com.google.android.material.progressindicator.CircularProgressIndicator;

/**
 * Token warna biru G'Oclone (seperti versi awal), terang/gelap.
 * Kontras terhitung dengan script design-system (WCAG):
 * terang: teks utama 17.74:1, sekunder 10.31:1, putih di primary
 * 6.39:1, onPrimaryContainer 12.57:1, error di kartu 5.83:1;
 * gelap: utama 15.27:1, sekunder 11.68:1, onPrimary di primary
 * 7.50:1, onPrimaryContainer 7.04:1, error di kartu 9.17:1.
 * Semua pasangan teks lulus AA (>= 4.5:1).
 */
final class Theme {

    static final String PREFS = "goclone_prefs";
    static final String KEY_MODE = "theme_mode";
    static final int MODE_SYSTEM = 0;
    static final int MODE_LIGHT = 1;
    static final int MODE_DARK = 2;

    final boolean dark;
    final int background;
    final int surfaceContainer;
    final int onSurface;
    final int onSurfaceVariant;
    final int primary;
    final int onPrimary;
    final int primaryContainer;
    final int onPrimaryContainer;
    final int outline;
    final int outlineVariant;
    final int error;

    private Theme(boolean dark) {
        this.dark = dark;
        if (dark) {
            background = Color.parseColor("#0F141B");
            surfaceContainer = Color.parseColor("#1B2430");
            onSurface = Color.parseColor("#E3EAF5");
            onSurfaceVariant = Color.parseColor("#C2CFDE");
            primary = Color.parseColor("#A8C7FA");
            onPrimary = Color.parseColor("#062E6F");
            primaryContainer = Color.parseColor("#0842A0");
            onPrimaryContainer = Color.parseColor("#D3E3FD");
            outline = Color.parseColor("#8E9AAF");
            outlineVariant = Color.parseColor("#44474E");
            error = Color.parseColor("#F2B8B5");
        } else {
            background = Color.parseColor("#FFFFFF");
            surfaceContainer = Color.parseColor("#EEF2FA");
            onSurface = Color.parseColor("#111827");
            onSurfaceVariant = Color.parseColor("#374151");
            primary = Color.parseColor("#0B57D0");
            onPrimary = Color.parseColor("#FFFFFF");
            primaryContainer = Color.parseColor("#D3E3FD");
            onPrimaryContainer = Color.parseColor("#041E49");
            outline = Color.parseColor("#5F6368");
            outlineVariant = Color.parseColor("#C4C7C5");
            error = Color.parseColor("#B3261E");
        }
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static int mode(Context context) {
        return prefs(context).getInt(KEY_MODE, MODE_SYSTEM);
    }

    static void setMode(Context context, int mode) {
        prefs(context).edit().putInt(KEY_MODE, mode).apply();
    }

    static Theme current(Context context) {
        int mode = mode(context);
        boolean dark;
        if (mode == MODE_DARK) {
            dark = true;
        } else if (mode == MODE_LIGHT) {
            dark = false;
        } else {
            dark = systemDark(context);
        }
        return new Theme(dark);
    }


    /**
     * Tema gelap sistem HP, dibaca berurutan dari sumber yang
     * tidak terpengaruh aplikasi clone seproses:
     * 1. UiModeManager.getNightMode() (MODE_NIGHT_YES/NO).
     * 2. Settings.Secure "ui_night_mode" (2=gelap, 1=terang).
     * 3. Konfigurasi Resources sistem.
     * 0.5.13 hanya memakai jalur 3 dan terbukti salah baca di
     * perangkat Greo (HP gelap terbaca terang), jadi jalur 1-2
     * yang membaca setelan sistem langsung didahulukan.
     */
    private static boolean systemDark(Context context) {
        try {
            UiModeManager ui = (UiModeManager) context
                    .getSystemService(Context.UI_MODE_SERVICE);
            if (ui != null) {
                int night = ui.getNightMode();
                if (night == UiModeManager.MODE_NIGHT_YES) return true;
                if (night == UiModeManager.MODE_NIGHT_NO) return false;
            }
        } catch (Exception ignored) {
        }
        try {
            int night = Settings.Secure.getInt(
                    context.getContentResolver(), "ui_night_mode", -1);
            if (night == UiModeManager.MODE_NIGHT_YES) return true;
            if (night == UiModeManager.MODE_NIGHT_NO) return false;
        } catch (Exception ignored) {
        }
        int night = Resources.getSystem().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES;
    }

    /**
     * Terapkan tema terpilih ke jendela: latar, status bar, dan
     * navigation bar mengikuti terang/gelap yang dipilih pengguna,
     * bukan tema sistem. Dipanggil semua layar sebelum UI dibangun.
     */
    void applyTo(Activity activity) {
        Window window = activity.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(background));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            window.setStatusBarColor(background);
            window.setNavigationBarColor(background);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            int flags = window.getDecorView().getSystemUiVisibility();
            if (dark) {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            } else {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (dark) {
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                } else {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
            }
            window.getDecorView().setSystemUiVisibility(flags);
        }
    }

    /** Tombol flat: tanpa shadow/elevation dan tanpa animasi angkat. */
    static void flat(Button button) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            button.setElevation(0f);
            button.setStateListAnimator(null);
        }
    }

    /**
     * Indikator loading Material. Tema aplikasi bukan tema Material
     * Components, dan konstruktor CircularProgressIndicator melempar
     * IllegalArgumentException bila tema konteksnya bukan tema material
     * (penyebab stuck di splash pada v0.2). Jadi indikator dibuat dengan
     * konteks bertema Material Components, dan bila itu pun gagal,
     * jatuh ke ProgressBar bawaan agar UI tidak pernah ikut mati.
     */
    static ProgressBar loadingIndicator(Context context, int color) {
        try {
            Context themed = new ContextThemeWrapper(context,
                    com.google.android.material.R.style
                            .Theme_MaterialComponents_DayNight_NoActionBar);
            CircularProgressIndicator indicator =
                    new CircularProgressIndicator(themed);
            indicator.setIndeterminate(true);
            indicator.setIndicatorColor(color);
            return indicator;
        } catch (Throwable e) {
            ProgressBar fallback = new ProgressBar(context);
            fallback.setIndeterminate(true);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                fallback.setIndeterminateTintList(
                        ColorStateList.valueOf(color));
            }
            return fallback;
        }
    }

    int dialogTheme() {
        return dark
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert;
    }
}
