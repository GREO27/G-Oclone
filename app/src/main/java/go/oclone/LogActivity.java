package go.oclone;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.io.FileWriter;

/** Halaman tersembunyi: toggle pencatat error lokal. */
public class LogActivity extends Activity {
    private static final String DIR =
            "/storage/emulated/0/Android/data/go.oclone/files/blackbox/logs";
    private Theme theme;

    private void copyToDownload(File file) {
        try {
            File target = new File(
                    "/storage/emulated/0/Download", file.getName());
            java.io.InputStream in = new java.io.FileInputStream(file);
            java.io.OutputStream out =
                    new java.io.FileOutputStream(target);
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
            in.close();
            out.close();
            M3.snackbar(this, theme,
                    "Disalin ke Download/" + file.getName(), 24);
        } catch (Exception e) {
            M3.snackbar(this, theme,
                    "Gagal menyalin: " + e.getMessage(), 24);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        theme = Theme.current(this);
        theme.applyTo(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(32));
        root.setBackgroundColor(theme.background);

        LinearLayout appBar = new LinearLayout(this);
        appBar.setOrientation(LinearLayout.HORIZONTAL);
        appBar.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Devmode");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(theme.onSurface);
        title.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable titleBg = new GradientDrawable();
        titleBg.setColor(theme.surfaceContainer);
        titleBg.setCornerRadius(dp(24));
        title.setBackground(titleBg);
        title.setPadding(dp(20), 0, dp(20), 0);
        appBar.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
        android.view.View spacer = new android.view.View(this);
        appBar.addView(spacer, new LinearLayout.LayoutParams(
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

        TextView body = new TextView(this);
        android.text.SpannableString devText =
                new android.text.SpannableString(
                "Ehhhhh..............\n"
                + "ngapain lu kesini bang? Nyasar ato sengaja ngespam tombol pengaturan?\n"
                + "disini opsi buat pengembang cuman gwehj (GREO27) yang boleh kesini mending lu balik dah_-");
        devText.setSpan(new android.text.style.StyleSpan(
                android.graphics.Typeface.BOLD), 0, 20,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        devText.setSpan(new android.text.style.ForegroundColorSpan(
                theme.primary), 0, 20,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        body.setText(devText);
        body.setTextSize(14);
        body.setLineSpacing(0, 1.3f);
        body.setTextColor(theme.onSurfaceVariant);
        body.setPadding(0, dp(12), 0, dp(8));
        root.addView(body);

        File flag = new File(DIR, "error_log_enabled");
        Switch toggle = new Switch(this);
        toggle.setText("Pencatat error dan crash");
        toggle.setTextSize(16);
        toggle.setTextColor(theme.onSurface);
        toggle.setMinHeight(dp(48));
        toggle.setChecked(flag.exists());
        toggle.setOnCheckedChangeListener((view, checked) -> {
            try {
                if (checked) {
                    new File(DIR).mkdirs();
                    FileWriter writer = new FileWriter(flag);
                    writer.write("1");
                    writer.close();
                } else {
                    flag.delete();
                    File[] logs = new File(DIR).listFiles();
                    if (logs != null) {
                        for (File log : logs) {
                            String name = log.getName().toLowerCase();
                            if (name.endsWith(".log")
                                    || name.endsWith(".txt")) {
                                log.delete();
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        });
        root.addView(toggle);

        TextView pathTitle = new TextView(this);
        pathTitle.setText("File log");
        pathTitle.setTextSize(16);
        pathTitle.setTypeface(Typeface.DEFAULT_BOLD);
        pathTitle.setTextColor(theme.onSurface);
        pathTitle.setPadding(0, dp(12), 0, dp(8));
        root.addView(pathTitle);


        android.widget.ScrollView scroll =
                new android.widget.ScrollView(this);
        LinearLayout fileList = new LinearLayout(this);
        fileList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(fileList);
        GradientDrawable windowBg = new GradientDrawable();
        windowBg.setColor(theme.surfaceContainer);
        windowBg.setCornerRadius(dp(16));
        scroll.setBackground(windowBg);
        scroll.setPadding(dp(12), dp(8), dp(12), dp(8));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(280)));

        File[] files = new File(DIR).listFiles();
        if (files == null || files.length == 0) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada file log.");
            empty.setTextSize(14);
            empty.setTextColor(theme.onSurfaceVariant);
            empty.setPadding(0, dp(8), 0, dp(8));
            fileList.addView(empty);
        } else {
            java.util.Arrays.sort(files, (a, b) -> Long.compare(
                    b.lastModified(), a.lastModified()));
            for (File file : files) {
                if (!file.isFile()) continue;
                String lower = file.getName().toLowerCase();
                if (!lower.endsWith(".log")
                        && !lower.endsWith(".txt")) continue;
                TextView item = new TextView(this);
                item.setText(file.getName());
                item.setTextSize(14);
                item.setTextColor(theme.onSurface);
                item.setMinHeight(dp(48));
                item.setGravity(Gravity.CENTER_VERTICAL);
                item.setOnClickListener(v -> copyToDownload(file));
                fileList.addView(item);
            }
        }
        setContentView(root);
    }
}
