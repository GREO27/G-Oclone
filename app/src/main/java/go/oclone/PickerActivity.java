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
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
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

/**
 * Halaman penuh pemilih aplikasi untuk di-clone: pencarian + daftar
 * ber-icon, mengikuti tema terpilih. Hasil pilihan dikembalikan ke
 * MainActivity lewat setResult.
 */
public class PickerActivity extends Activity {

    static final String EXTRA_CLONED = "cloned_packages";
    static final String EXTRA_PACKAGE = "picked_package";
    static final String EXTRA_LABEL = "picked_label";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    /** Cache kandidat 5 menit agar halaman cepat dibuka lagi. */
    private static List<Item> candidatesCache;
    private static long candidatesCacheTime;
    private static final Map<String, Item> ITEM_CACHE = new HashMap<>();

    /** Buang cache daftar aplikasi agar pemuatan berikutnya segar. */
    static synchronized void invalidateCandidates() {
        candidatesCache = null;
        candidatesCacheTime = 0;
        ITEM_CACHE.clear();
    }

    private Theme theme;
    private TextView statusView;
    private ProgressBar loadingView;
    private boolean loading;
    private Button retryButton;
    private ListView listView;
    private final List<Item> shown = new ArrayList<>();
    /** Jumlah clone yang sudah ada per package (boleh lebih dari satu). */
    private final Map<String, Integer> cloned = new HashMap<>();
    private ItemAdapter adapter;
    private List<Item> candidates = new ArrayList<>();
    /** Kata pencarian terakhir; dipakai lagi sesudah daftar termuat
     *  agar ketikan saat memuat tidak terbuang. */
    private String currentQuery = "";

    private static class Item {
        final String label;
        final String packageName;
        final Drawable icon;
        /** Icon dirender 48dp sekali di thread latar: scroll tidak
         *  menggambar drawable ukuran penuh berulang kali. */
        final Bitmap iconBitmap;
        /** Bentuk ternormalisasi untuk pencarian, dihitung sekali
         *  saat item dibuat, bukan tiap ketikan untuk semua item. */
        final String normalizedLabel;
        final String normalizedPackage;

        Item(String label, String packageName, Drawable icon,
             Bitmap iconBitmap) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
            this.iconBitmap = iconBitmap;
            this.normalizedLabel = normalize(label);
            this.normalizedPackage = normalize(packageName);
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
        String[] clonedExtra = getIntent().getStringArrayExtra(EXTRA_CLONED);
        if (clonedExtra != null) {
            for (String pkg : clonedExtra) {
                Integer count = cloned.get(pkg);
                cloned.put(pkg, count == null ? 1 : count + 1);
            }
        }
        buildUi();
        try {
            BlackBoxCore.get().onAfterMainActivityOnCreate(this);
        } catch (Throwable ignored) {
        }
        loadCandidates();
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

        // Bar atas: judul pill di kiri, tombol kembali di kanan
        // (seperti posisi opsi pengaturan di layar utama).
        LinearLayout appBar = new LinearLayout(this);
        appBar.setOrientation(LinearLayout.HORIZONTAL);
        appBar.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("Pilih aplikasi");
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

        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_arrow_back);
        back.setColorFilter(theme.onSurface);
        back.setBackground(roundedBg(theme.surfaceContainer, 24));
        back.setContentDescription("Kembali");
        back.setOnClickListener(v -> finish());
        appBar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(appBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        TextView subtitle = new TextView(this);
        subtitle.setText("Ketuk aplikasi untuk membuat clone-nya. Aplikasi yang sama dapat di-clone lagi ke ruang berikutnya.");
        subtitle.setTextSize(14);
        subtitle.setTextColor(theme.onSurfaceVariant);
        subtitle.setPadding(0, dp(12), 0, dp(12));
        subtitle.setLineSpacing(0, 1.3f);
        root.addView(subtitle);

        EditText search = new EditText(this);
        search.setHint("Cari aplikasi");
        search.setTextSize(16);
        search.setTextColor(theme.onSurface);
        search.setHintTextColor(theme.onSurfaceVariant);
        search.setSingleLine(true);
        search.setMinHeight(dp(56));
        search.setPadding(dp(20), 0, dp(20), 0);
        search.setBackground(roundedBg(theme.surfaceContainer, 28));
        root.addView(search, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        // Baris status dengan animasi loading saat daftar dimuat.
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPadding(0, dp(12), 0, dp(4));
        loadingView = new ProgressBar(this);
        loadingView.setIndeterminate(true);
        loadingView.setIndeterminateTintList(
                android.content.res.ColorStateList.valueOf(theme.primary));
        loadingView.setContentDescription("Memuat aplikasi");
        loadingView.setVisibility(View.GONE);
        LinearLayout.LayoutParams loadingParams =
                new LinearLayout.LayoutParams(dp(24), dp(24));
        loadingParams.rightMargin = dp(10);
        statusRow.addView(loadingView, loadingParams);
        statusView = new TextView(this);
        statusView.setTextSize(14);
        statusView.setTextColor(theme.onSurfaceVariant);
        statusRow.addView(statusView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(statusRow);

        retryButton = new Button(this);
        retryButton.setText("Coba lagi");
        retryButton.setTextSize(14);
        retryButton.setAllCaps(false);
        retryButton.setTextColor(theme.onPrimaryContainer);
        retryButton.setBackground(roundedBg(theme.primaryContainer, 24));
        retryButton.setMinHeight(dp(64));
        retryButton.setGravity(Gravity.CENTER);
        retryButton.setIncludeFontPadding(true);
        retryButton.setPadding(dp(16), dp(16), dp(16), dp(16));
        Theme.flat(retryButton);
        retryButton.setVisibility(View.GONE);
        retryButton.setOnClickListener(v -> loadCandidates());
        root.addView(retryButton);

        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(dp(8));
        listView.setPadding(0, dp(8), 0, 0);
        listView.setClipToPadding(false);
        adapter = new ItemAdapter();
        listView.setAdapter(adapter);
        root.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= shown.size()) return;
            Item item = shown.get(position);
            // Aplikasi yang sudah ada clone-nya tetap boleh dipilih:
            // clone berikutnya dibuat di ruang berikutnya.
            Intent result = new Intent();
            result.putExtra(EXTRA_PACKAGE, item.packageName);
            result.putExtra(EXTRA_LABEL, item.label);
            setResult(RESULT_OK, result);
            finish();
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filter(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        setContentView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /**
     * Pencarian mencocokkan nama aplikasi dan package, tidak peka
     * huruf besar/kecil dan tanda diakritik. Tiap kata pencarian
     * harus cocok di nama atau package.
     */
    private void filter(String queryText) {
        currentQuery = queryText;
        String query = normalize(queryText.trim());
        String[] words = query.isEmpty() ? new String[0] : query.split("\\s+");
        shown.clear();
        for (Item item : candidates) {
            boolean match = true;
            for (String word : words) {
                if (!item.normalizedLabel.contains(word)
                        && !item.normalizedPackage.contains(word)) {
                    match = false;
                    break;
                }
            }
            if (match) shown.add(item);
        }
        adapter.notifyDataSetChanged();
        if (candidates.isEmpty()) {
            if (loadingView != null) loadingView.setVisibility(View.VISIBLE);
            statusView.setText("Memuat aplikasi terpasang…");
        } else if (shown.isEmpty()) {
            statusView.setText("Tidak ada aplikasi yang cocok dengan pencarian.");
        } else {
            statusView.setText(shown.size() + " aplikasi dapat di-clone.");
        }
    }

    private static String normalize(String text) {
        if (text == null) return "";
        String decomposed = java.text.Normalizer.normalize(
                text, java.text.Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "")
                .toLowerCase(java.util.Locale.ROOT);
    }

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

    private Item itemFor(PackageManager pm, ApplicationInfo info) {
        Item cached;
        synchronized (PickerActivity.class) {
            cached = ITEM_CACHE.get(info.packageName);
        }
        if (cached != null) return cached;
        CharSequence label = pm.getApplicationLabel(info);
        if (label == null || label.toString().equals(info.packageName)) {
            label = info.loadLabel(pm);
        }
        Drawable icon = info.loadIcon(pm);
        Item item = new Item(
                label != null ? label.toString() : info.packageName,
                info.packageName, icon, renderIcon(icon));
        synchronized (PickerActivity.class) {
            ITEM_CACHE.put(info.packageName, item);
        }
        return item;
    }

    private void setLoading(boolean value) {
        loading = value;
        if (loadingView != null) {
            loadingView.setVisibility(value ? View.VISIBLE : View.GONE);
        }
    }

    private void loadCandidates() {
        if (loading || isFinishing() || isDestroyed()
                || executor.isShutdown()) return;
        retryButton.setVisibility(View.GONE);
        setLoading(true);
        statusView.setText("Memuat aplikasi terpasang…");
        try {
        executor.execute(() -> {
            try {
                List<Item> result;
                long now = System.currentTimeMillis();
                synchronized (PickerActivity.class) {
                    result = candidatesCache != null
                            && now - candidatesCacheTime < 5 * 60 * 1000
                            ? candidatesCache : null;
                }
                if (result == null) {
                    PackageManager pm = getPackageManager();
                    List<ApplicationInfo> all = pm.getInstalledApplications(0);
                    result = new ArrayList<>();
                    for (ApplicationInfo info : all) {
                        if (info.packageName.equals(getPackageName())) continue;
                        if (pm.getLaunchIntentForPackage(info.packageName) == null) continue;
                        result.add(itemFor(pm, info));
                    }
                    Collections.sort(result,
                            (a, b) -> a.label.compareToIgnoreCase(b.label));
                    synchronized (PickerActivity.class) {
                        candidatesCache = result;
                        candidatesCacheTime = now;
                    }
                }
                final List<Item> loaded = result;
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    candidates = loaded;
                    setLoading(false);
                    // Terapkan kata pencarian yang mungkin sudah
                    // diketik saat daftar masih dimuat, bukan
                    // mengosongkannya.
                    filter(currentQuery);
                });
            } catch (Throwable e) {
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setLoading(false);
                    statusView.setText("Gagal memuat aplikasi: "
                            + e.getClass().getSimpleName()
                            + (e.getMessage() != null ? ": " + e.getMessage() : ""));
                    retryButton.setVisibility(View.VISIBLE);
                });
            }
        });
        } catch (Throwable e) {
            setLoading(false);
            statusView.setText("Gagal memuat aplikasi: "
                    + e.getClass().getSimpleName());
            retryButton.setVisibility(View.VISIBLE);
        }
    }

    private class ItemAdapter extends ArrayAdapter<Item> {

        ItemAdapter() {
            super(PickerActivity.this, 0, shown);
        }

        private class Holder {
            ImageView icon;
            TextView label;
            TextView pkg;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Item item = getItem(position);
            Holder holder;
            if (convertView == null) {
                holder = new Holder();
                LinearLayout row = new LinearLayout(PickerActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(dp(72));
                row.setPadding(dp(12), dp(8), dp(12), dp(8));
                row.setBackground(roundedBg(theme.surfaceContainer, 16));

                holder.icon = new ImageView(PickerActivity.this);
                row.addView(holder.icon, new LinearLayout.LayoutParams(dp(48), dp(48)));

                LinearLayout texts = new LinearLayout(PickerActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(dp(12), 0, 0, 0);
                holder.label = new TextView(PickerActivity.this);
                holder.label.setTextSize(16);
                holder.label.setTextColor(theme.onSurface);
                texts.addView(holder.label);
                holder.pkg = new TextView(PickerActivity.this);
                holder.pkg.setTextSize(12);
                holder.pkg.setTextColor(theme.onSurfaceVariant);
                texts.addView(holder.pkg);
                row.addView(texts, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                row.setTag(holder);
                convertView = row;
            } else {
                holder = (Holder) convertView.getTag();
            }

            if (item == null) return convertView;
            Integer count = cloned.get(item.packageName);
            if (item.iconBitmap != null) {
                holder.icon.setImageBitmap(item.iconBitmap);
            } else {
                holder.icon.setImageDrawable(item.icon);
            }
            holder.icon.setContentDescription(item.label);
            holder.label.setText(count == null ? item.label
                    : item.label + " (sudah ada " + count + " clone)");
            holder.pkg.setText(item.packageName);
            return convertView;
        }
    }
}
