package go.oclone;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;

/**
 * Token warna Material 3 (baseline) terang/gelap.
 * Kontras terhitung (WCAG): teks utama terang 16.23:1, sekunder 8.88:1,
 * putih di primary 6.44:1, error 6.21:1; gelap: utama 14.35:1,
 * sekunder 10.91:1, onPrimary di primary 7.71:1, error 10.89:1.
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
    final int error;

    private Theme(boolean dark) {
        this.dark = dark;
        if (dark) {
            background = Color.parseColor("#141218");
            surfaceContainer = Color.parseColor("#211F26");
            onSurface = Color.parseColor("#E6E0E9");
            onSurfaceVariant = Color.parseColor("#CAC4D0");
            primary = Color.parseColor("#D0BCFF");
            onPrimary = Color.parseColor("#381E72");
            primaryContainer = Color.parseColor("#4F378B");
            onPrimaryContainer = Color.parseColor("#EADDFF");
            outline = Color.parseColor("#938F99");
            error = Color.parseColor("#F2B8B5");
        } else {
            background = Color.parseColor("#FEF7FF");
            surfaceContainer = Color.parseColor("#F3EDF7");
            onSurface = Color.parseColor("#1D1B20");
            onSurfaceVariant = Color.parseColor("#49454F");
            primary = Color.parseColor("#6750A4");
            onPrimary = Color.parseColor("#FFFFFF");
            primaryContainer = Color.parseColor("#EADDFF");
            onPrimaryContainer = Color.parseColor("#4F378B");
            outline = Color.parseColor("#79747E");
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
            int night = context.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK;
            dark = night == Configuration.UI_MODE_NIGHT_YES;
        }
        return new Theme(dark);
    }

    int dialogTheme() {
        return dark
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert;
    }
}
