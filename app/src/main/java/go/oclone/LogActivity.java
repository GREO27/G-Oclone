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
        title.setText("Log error");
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
        body.setText("Mencatat error provider, pemilih berkas, dan "
                + "berbagi file ke folder log yang sama dengan log "
                + "crash bawaan. Tanpa isi file dan tanpa upload.");
        body.setTextSize(14);
        body.setTextColor(theme.onSurfaceVariant);
        body.setPadding(0, dp(16), 0, dp(12));
        root.addView(body);

        File flag = new File(DIR, "error_log_enabled");
        Switch toggle = new Switch(this);
        toggle.setText("Pencatat error");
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
                    new File(DIR, "error.log").delete();
                }
            } catch (Exception ignored) {
            }
        });
        root.addView(toggle);
        setContentView(root);
    }
}
