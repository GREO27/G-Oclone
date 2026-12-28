package go.oclone;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Halaman izin aplikasi. Ketuk izin untuk mengizinkan; ketuk lagi
 *  izin yang sudah diizinkan untuk menonaktifkannya. */
public class PermissionsActivity extends Activity {

    private Theme theme;
    private LinearLayout list;
    private final List<Group> groups = new ArrayList<>();

    private static class Group {
        final String name;
        final String[] permissions;
        Group(String name, String... permissions) {
            this.name = name;
            this.permissions = permissions;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        theme = Theme.current(this);
        theme.applyTo(this);
        buildGroups();
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (list != null) refresh();
    }

    private void buildGroups() {
        // Yang biasa diminta di atas, yang jarang di bawah.
        if (Build.VERSION.SDK_INT >= 33) {
            groups.add(new Group("Media",
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO,
                    Manifest.permission.READ_MEDIA_AUDIO,
                    Manifest.permission.READ_EXTERNAL_STORAGE));
        } else {
            groups.add(new Group("Media",
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE));
        }
        groups.add(new Group("Izinkan mengelola seluruh file",
                "android.permission.MANAGE_EXTERNAL_STORAGE"));
        groups.add(new Group("Kamera", Manifest.permission.CAMERA));
        groups.add(new Group("Mikrofon", Manifest.permission.RECORD_AUDIO));
        groups.add(new Group("Lokasi",
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION));
        if (Build.VERSION.SDK_INT >= 33) {
            groups.add(new Group("Notifikasi",
                    Manifest.permission.POST_NOTIFICATIONS));
        }
        groups.add(new Group("Kontak",
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.WRITE_CONTACTS));
        groups.add(new Group("Ponsel",
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.CALL_PHONE));
        groups.add(new Group("SMS",
                Manifest.permission.READ_SMS,
                Manifest.permission.SEND_SMS,
                Manifest.permission.RECEIVE_SMS));
        groups.add(new Group("Kalender",
                Manifest.permission.READ_CALENDAR,
                Manifest.permission.WRITE_CALENDAR));
        if (Build.VERSION.SDK_INT >= 31) {
            groups.add(new Group("Perangkat di sekitar",
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN));
        }
        groups.add(new Group("Daftar panggilan",
                Manifest.permission.READ_CALL_LOG));
        if (Build.VERSION.SDK_INT >= 29) {
            groups.add(new Group("Aktivitas fisik",
                    Manifest.permission.ACTIVITY_RECOGNITION));
        }
        groups.add(new Group("Sensor tubuh",
                Manifest.permission.BODY_SENSORS));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.background);
        root.setPadding(dp(16), dp(16), dp(16), dp(16));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Izin aplikasi");
        title.setTextSize(20);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextColor(theme.onSurface);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(20), 0, dp(20), 0);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(theme.surfaceContainer);
        pill.setCornerRadius(dp(24));
        title.setBackground(pill);
        bar.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
        android.view.View spacer = new android.view.View(this);
        bar.addView(spacer, new LinearLayout.LayoutParams(0, dp(48), 1f));
        android.widget.ImageButton back =
                new android.widget.ImageButton(this);
        back.setImageResource(R.drawable.ic_arrow_back);
        back.setColorFilter(theme.onSurface);
        back.setContentDescription("Kembali");
        GradientDrawable backBg = new GradientDrawable();
        backBg.setColor(theme.surfaceContainer);
        backBg.setCornerRadius(dp(24));
        back.setBackground(backBg);
        back.setOnClickListener(v -> finish());
        bar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        TextView hint = M3.body(this, theme,
                "Ketuk izin untuk mengizinkan. Ketuk lagi izin yang "
                        + "sudah diizinkan untuk menonaktifkannya. "
                        + "Izin berlaku untuk semua aplikasi clone.");
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hintParams.topMargin = dp(16);
        root.addView(hint, hintParams);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollParams.topMargin = dp(12);
        root.addView(scroll, scrollParams);
        setContentView(root);
        refresh();
    }

    private boolean granted(Group group) {
        if ("Izinkan mengelola seluruh file".equals(group.name)) {
            // Izin ini bukan izin runtime biasa: statusnya
            // dibaca dari pengelola penyimpanan sistem.
            return Environment.isExternalStorageManager();
        }
        for (String permission : group.permissions) {
            if (checkSelfPermission(permission)
                    == PackageManager.PERMISSION_GRANTED) return true;
        }
        return false;
    }

    private void refresh() {
        list.removeAllViews();
        for (Group group : groups) {
            boolean on = granted(group);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(12), dp(16), dp(12));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(theme.surfaceContainer);
            bg.setCornerRadius(dp(16));
            row.setBackground(bg);
            row.setContentDescription(group.name + (on
                    ? ", diizinkan" : ", tidak diizinkan"));
            TextView name = new TextView(this);
            name.setText(group.name);
            name.setTextSize(16);
            name.setTextColor(theme.onSurface);
            row.addView(name, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView state = new TextView(this);
            state.setText(on ? "Diizinkan" : "Tidak diizinkan");
            state.setTextSize(14);
            state.setTextColor(on ? theme.primary : theme.onSurfaceVariant);
            row.addView(state);
            row.setOnClickListener(v -> toggle(group, on));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = dp(8);
            list.addView(row, params);
        }
    }

    private void toggle(Group group, boolean on) {
        if ("Izinkan mengelola seluruh file".equals(group.name)) {
            // Akses semua berkas diatur di halaman sistem.
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
            return;
        }
        if (!on) {
            // Langsung popup sistem, tanpa popup aplikasi.
            requestPermissions(group.permissions, 51);
            return;
        }
        M3.dialog(this, theme, group.name,
                M3.body(this, theme,
                        "Nonaktifkan izin " + group.name.toLowerCase()
                                + "? Aplikasi clone tidak bisa lagi "
                                + "memakainya."),
                "Nonaktifkan", null,
                () -> disable(group),
                () -> { }, "Batal");
    }

    private void disable(Group group) {
        if (Build.VERSION.SDK_INT >= 31) {
            List<String> granted = new ArrayList<>();
            for (String permission : group.permissions) {
                if (checkSelfPermission(permission)
                        == PackageManager.PERMISSION_GRANTED) {
                    granted.add(permission);
                }
            }
            if (!granted.isEmpty()) {
                revokeSelfPermissionsOnKill(granted);
                M3.snackbar(this, theme,
                        "Izin " + group.name + " dinonaktifkan. "
                                + "Berlaku setelah aplikasi ditutup.", 24);
                return;
            }
        }
        Intent intent = new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions,
                grantResults);
        refresh();
        // Izin yang ditolak permanen tidak memunculkan popup sistem
        // lagi. Buka halaman izin sistem agar tetap bisa diaktifkan.
        boolean denied = grantResults.length == 0;
        for (int result : grantResults) {
            if (result != PackageManager.PERMISSION_GRANTED) denied = true;
        }
        if (denied) {
            // Popup diblokir sistem: kirim ke app detail.
            M3.snackbar(this, theme,
                    "Popup izin diblokir sistem. "
                            + "Aktifkan di halaman ini.", 24);
            Intent intent = new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        }
    }
}
