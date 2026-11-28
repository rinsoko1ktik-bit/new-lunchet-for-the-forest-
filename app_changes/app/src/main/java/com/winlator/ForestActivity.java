package com.winlator;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.winlator.container.Container;
import com.winlator.container.ContainerManager;
import com.winlator.container.GraphicsDrivers;
import com.winlator.core.AppUtils;
import com.winlator.core.GeneralComponents;
import com.winlator.core.PreloaderDialog;
import com.winlator.xenvironment.RootFS;
import com.winlator.xenvironment.RootFSInstaller;

import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.Random;

/** Single-screen launcher for The Forest: folder, settings, play. */
public class ForestActivity extends AppCompatActivity {
    private static final int REQ_PERMISSIONS = 1;
    private static final int REQ_FOLDER = 21;
    private static final int REQ_DRIVER = 22;
    private static final String CONTAINER_NAME = "TheForest";

    private static final String[] QUALITY_LABELS = {"1080 — الجودة الكاملة", "720 — متوسطة", "580 — منخفضة"};
    private static final String[] QUALITY_UNITY = {"Fantastic", "Good", "Fastest"};
    private static final String[] FPS_LABELS = {"Unlimited", "120", "90", "60", "30"};
    private static final String[] FPS_VALUES = {"0", "120", "90", "60", "30"};
    private static final String[] DRIVER_LABELS = {"Vulkan (افتراضي)", "Turnip", "Vortek"};

    private SharedPreferences prefs;
    private MediaPlayer music;
    private TextView folderStatus;
    private PreloaderDialog preloader;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppUtils.setActivityTheme(this);
        super.onCreate(savedInstanceState);
        AppUtils.hideSystemUI(this);
        prefs = getSharedPreferences("forest", MODE_PRIVATE);
        preloader = new PreloaderDialog(this);

        FrameLayout root = new FrameLayout(this);
        root.addView(new ForestView(this), new FrameLayout.LayoutParams(-1, -1));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setPadding(dp(28), dp(24), dp(28), dp(24));

        TextView title = new TextView(this);
        title.setText("THE FOREST");
        title.setTextSize(38);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        title.setTextColor(Color.parseColor("#E8F1DC"));
        title.setLetterSpacing(0.18f);
        title.setShadowLayer(18, 0, 4, Color.BLACK);
        title.setGravity(Gravity.CENTER);
        panel.addView(title, new LinearLayout.LayoutParams(-2, -2));

        TextView sub = new TextView(this);
        sub.setText("الغابة بانتظارك");
        sub.setTextSize(14);
        sub.setTextColor(Color.parseColor("#A9C49A"));
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(4), 0, dp(26));
        panel.addView(sub);

        panel.addView(button("📁  مجلد اللعبة", false, v -> pickFolder()));

        folderStatus = new TextView(this);
        folderStatus.setTextSize(12);
        folderStatus.setTextColor(Color.parseColor("#B7CFA9"));
        folderStatus.setGravity(Gravity.CENTER);
        folderStatus.setPadding(dp(8), dp(6), dp(8), dp(8));
        panel.addView(folderStatus);
        updateFolderStatus();

        panel.addView(button("⚙️  الإعدادات", false, v -> showSettings()));
        panel.addView(button("▶  تشغيل", true, v -> play()));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(340), -2, Gravity.CENTER);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(panel);
        root.addView(scroll, lp);
        setContentView(root);

        if (!requestAppPermissions()) RootFSInstaller.installIfNeeded(this);
    }

    private int dp(int v) {
        return (int)(v * getResources().getDisplayMetrics().density);
    }

    private Button button(String text, boolean primary, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setTextColor(Color.WHITE);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        if (primary) bg.setColor(Color.parseColor("#3E8E41"));
        else {
            bg.setColor(Color.parseColor("#AA14281A"));
            bg.setStroke(dp(1), Color.parseColor("#5C8F55"));
        }
        b.setBackground(bg);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(54));
        p.topMargin = dp(10);
        b.setLayoutParams(p);
        b.setOnClickListener(l);
        return b;
    }

    // ---------------------------------------------------------------- music
    @Override
    protected void onResume() {
        super.onResume();
        AppUtils.hideSystemUI(this);
        if (prefs.getBoolean("music_on", true)) startMusic();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (music != null && music.isPlaying()) music.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (music != null) {
            music.release();
            music = null;
        }
    }

    private void startMusic() {
        try {
            if (music == null) {
                music = MediaPlayer.create(this, R.raw.forest_theme);
                if (music == null) return;
                music.setLooping(true);
                music.setVolume(0.6f, 0.6f);
            }
            if (!music.isPlaying()) music.start();
        }
        catch (Exception e) {}
    }

    private void stopMusic() {
        if (music != null && music.isPlaying()) music.pause();
    }

    // ---------------------------------------------------------------- permissions
    private boolean requestAppPermissions() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) return false;
        ActivityCompat.requestPermissions(this, new String[]{
            Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_PERMISSIONS);
        return true;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMISSIONS) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) RootFSInstaller.installIfNeeded(this);
            else {
                Toast.makeText(this, "لازم تسمح بالوصول للملفات", Toast.LENGTH_LONG).show();
                finish();
            }
        }
    }

    // ---------------------------------------------------------------- game folder
    private void pickFolder() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_FOLDER);
    }

    private void updateFolderStatus() {
        String exe = prefs.getString("game_exe", null);
        if (exe != null && new File(exe).isFile()) folderStatus.setText("✔ " + new File(exe).getName() + "\n" + new File(exe).getParent());
        else folderStatus.setText("لم يتم اختيار اللعبة بعد");
    }

    private static String treeUriToPath(Uri uri) {
        String docId = DocumentsContract.getTreeDocumentId(uri);
        int i = docId.indexOf(':');
        String volume = i >= 0 ? docId.substring(0, i) : docId;
        String rel = i >= 0 ? docId.substring(i + 1) : "";
        String base = volume.equals("primary") ? "/storage/emulated/0" : "/storage/" + volume;
        return rel.isEmpty() ? base : base + "/" + rel;
    }

    /** Breadth-first search for the game executable. */
    private static File findGameExe(File dir) {
        ArrayDeque<File> queue = new ArrayDeque<>();
        ArrayDeque<Integer> depths = new ArrayDeque<>();
        queue.add(dir);
        depths.add(0);
        File fallback = null;
        int visited = 0;
        while (!queue.isEmpty() && visited < 20000) {
            File d = queue.poll();
            int depth = depths.poll();
            File[] files = d.listFiles();
            if (files == null) continue;
            for (File f : files) {
                visited++;
                String n = f.getName().toLowerCase();
                if (f.isFile()) {
                    if (n.equals("theforest.exe") || n.equals("the forest.exe")) return f;
                    if (fallback == null && n.endsWith(".exe") && n.contains("forest") && !n.contains("crash")) fallback = f;
                }
                else if (f.isDirectory() && depth < 4) {
                    queue.add(f);
                    depths.add(depth + 1);
                }
            }
        }
        return fallback;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;

        if (requestCode == REQ_FOLDER) {
            final File dir = new File(treeUriToPath(data.getData()));
            preloader.show(R.string.loading);
            new Thread(() -> {
                final File exe = findGameExe(dir);
                runOnUiThread(() -> {
                    preloader.close();
                    if (exe == null) {
                        Toast.makeText(this, "ما لقيت ملف اللعبة (TheForest.exe) في هذا المجلد", Toast.LENGTH_LONG).show();
                    }
                    else {
                        prefs.edit().putString("game_exe", exe.getPath()).apply();
                        updateFolderStatus();
                    }
                });
            }).start();
        }
        else if (requestCode == REQ_DRIVER) {
            final Uri uri = data.getData();
            preloader.show(R.string.loading);
            new Thread(() -> {
                boolean ok = false;
                File dst = new File(GeneralComponents.getComponentDir(GeneralComponents.Type.TURNIP, this), "turnip-custom.tzst");
                try (InputStream in = getContentResolver().openInputStream(uri); OutputStream out = new java.io.FileOutputStream(dst)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    ok = true;
                }
                catch (Exception e) {}
                final boolean success = ok;
                runOnUiThread(() -> {
                    preloader.close();
                    if (success) prefs.edit().putString("driver", "custom").apply();
                    Toast.makeText(this, success ? "تم استيراد ملف الدرايفر" : "فشل استيراد الملف", Toast.LENGTH_LONG).show();
                });
            }).start();
        }
    }

    // ---------------------------------------------------------------- settings
    private void showSettings() {
        final Context ctx = this;
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(18), dp(22), dp(6));

        final Switch swMusic = new Switch(ctx);
        swMusic.setText("الموسيقى");
        swMusic.setTextColor(Color.WHITE);
        swMusic.setChecked(prefs.getBoolean("music_on", true));
        box.addView(swMusic);

        box.addView(label("الدرايفر"));
        final String[] driverItems = prefs.getString("driver", "vulkan").equals("custom")
            ? new String[]{"Vulkan (افتراضي)", "Turnip", "Vortek", "ملف مستورد"} : DRIVER_LABELS;
        final Spinner spDriver = spinner(driverItems);
        String d = prefs.getString("driver", "vulkan");
        spDriver.setSelection(d.equals("turnip") ? 1 : d.equals("vortek") ? 2 : d.equals("custom") ? 3 : 0);
        box.addView(spDriver);
        Button imp = new Button(ctx);
        imp.setText("اختيار ملف درايفر (.tzst)");
        imp.setAllCaps(false);
        imp.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_DRIVER);
        });
        box.addView(imp);

        box.addView(label("الجودة"));
        final Spinner spQuality = spinner(QUALITY_LABELS);
        spQuality.setSelection(prefs.getInt("quality", 1));
        box.addView(spQuality);

        box.addView(label("الفريمات FPS"));
        final Spinner spFps = spinner(FPS_LABELS);
        spFps.setSelection(prefs.getInt("fps", 3));
        box.addView(spFps);

        Button potato = new Button(ctx);
        potato.setText("🥔 Potato  (جودة 580 + 30 فريم)");
        potato.setAllCaps(false);
        potato.setOnClickListener(v -> {
            spQuality.setSelection(2);
            spFps.setSelection(4);
        });
        box.addView(potato);

        ScrollView sv = new ScrollView(ctx);
        sv.addView(box);

        AlertDialog dialog = new AlertDialog.Builder(ctx)
            .setTitle("الإعدادات")
            .setView(sv)
            .setPositiveButton("حفظ", (dlg, which) -> {
                int sel = spDriver.getSelectedItemPosition();
                String driver = sel == 1 ? "turnip" : sel == 2 ? "vortek" : sel == 3 ? "custom" : "vulkan";
                prefs.edit()
                    .putBoolean("music_on", swMusic.isChecked())
                    .putString("driver", driver)
                    .putInt("quality", spQuality.getSelectedItemPosition())
                    .putInt("fps", spFps.getSelectedItemPosition())
                    .apply();
                if (swMusic.isChecked()) startMusic(); else stopMusic();
            })
            .setNegativeButton("إلغاء", null)
            .create();
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#14281A"));
        bg.setCornerRadius(dp(16));
        dialog.getWindow().setBackgroundDrawable(bg);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#7FD07F"));
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#A9C49A"));
        AppUtils.hideSystemUI(this);
    }

    private TextView label(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(Color.parseColor("#A9C49A"));
        tv.setTextSize(13);
        tv.setPadding(0, dp(14), 0, dp(2));
        return tv;
    }

    private Spinner spinner(String[] items) {
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> a = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, items) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                TextView tv = (TextView)super.getView(position, convertView, parent);
                tv.setTextColor(Color.WHITE);
                return tv;
            }
        };
        sp.setAdapter(a);
        return sp;
    }

    // ---------------------------------------------------------------- play
    private void play() {
        RootFS rootFS = RootFS.find(this);
        if (!rootFS.isValid() || rootFS.getVersion() < RootFSInstaller.LATEST_VERSION) {
            Toast.makeText(this, "جاري تجهيز ملفات النظام، انتظر ثم اضغط تشغيل", Toast.LENGTH_LONG).show();
            if (!requestAppPermissions()) RootFSInstaller.installIfNeeded(this);
            return;
        }
        String exe = prefs.getString("game_exe", null);
        if (exe == null || !new File(exe).isFile()) {
            Toast.makeText(this, "اختر مجلد اللعبة أولاً", Toast.LENGTH_LONG).show();
            return;
        }

        final ContainerManager manager = new ContainerManager(this);
        Container found = null;
        for (Container c : manager.getContainers()) if (CONTAINER_NAME.equals(c.getName())) found = c;

        if (found != null) launch(manager, found, exe);
        else {
            preloader.show(R.string.loading);
            try {
                JSONObject data = new JSONObject();
                data.put("name", CONTAINER_NAME);
                manager.createContainerAsync(data, container -> {
                    preloader.close();
                    if (container == null) Toast.makeText(this, "فشل إنشاء البيئة", Toast.LENGTH_LONG).show();
                    else launch(manager, container, exe);
                });
            }
            catch (Exception e) {
                preloader.close();
            }
        }
    }

    private String nativeScreenSize() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        int w = Math.max(m.widthPixels, m.heightPixels);
        int h = Math.min(m.widthPixels, m.heightPixels);
        if (w > 1920) {
            h = h * 1920 / w;
            w = 1920;
        }
        return (w & ~1) + "x" + (h & ~1);
    }

    private void launch(ContainerManager manager, Container container, String exePath) {
        int quality = Math.max(0, Math.min(prefs.getInt("quality", 1), 2));
        int fps = Math.max(0, Math.min(prefs.getInt("fps", 3), FPS_VALUES.length - 1));
        String driver = prefs.getString("driver", "vulkan");

        String gpuDriver;
        String gpuConfig = "";
        switch (driver) {
            case "turnip": gpuDriver = GraphicsDrivers.TURNIP + "," + GraphicsDrivers.DEFAULT_OPENGL_DRIVER; break;
            case "vortek": gpuDriver = GraphicsDrivers.VORTEK + "," + GraphicsDrivers.DEFAULT_OPENGL_DRIVER; break;
            case "custom":
                gpuDriver = GraphicsDrivers.TURNIP + "," + GraphicsDrivers.DEFAULT_OPENGL_DRIVER;
                gpuConfig = "version=custom|";
                break;
            default: gpuDriver = GraphicsDrivers.getDefaultDriver(this);
        }

        String gameDir = new File(exePath).getParent();
        container.setScreenSize(nativeScreenSize());
        container.setGraphicsDriver(gpuDriver);
        container.setGraphicsDriverConfig(gpuConfig);
        container.setDXWrapperConfig(FPS_VALUES[fps].equals("0") ? "" : "framerate=" + FPS_VALUES[fps]);
        container.setDrives("D:" + gameDir + "E:" + AppUtils.INTERNAL_STORAGE);
        container.saveData();

        stopMusic();
        Intent intent = new Intent(this, XServerDisplayActivity.class);
        intent.putExtra("container_id", container.id);
        intent.putExtra("exec_path", exePath + " -screen-quality " + QUALITY_UNITY[quality]);
        startActivity(intent);
    }

    // ---------------------------------------------------------------- background art
    private static class ForestView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        ForestView(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            p.setShader(new LinearGradient(0, 0, 0, h, new int[]{Color.parseColor("#0B1A2B"), Color.parseColor("#123524"), Color.parseColor("#06110A")}, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, p);
            // moon glow
            p.setShader(new RadialGradient(w * 0.78f, h * 0.2f, h * 0.35f, Color.parseColor("#55DDEEDD"), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawCircle(w * 0.78f, h * 0.2f, h * 0.35f, p);
            p.setShader(null);
            p.setColor(Color.parseColor("#EEF5E6"));
            canvas.drawCircle(w * 0.78f, h * 0.2f, h * 0.045f, p);

            int[] colors = {Color.parseColor("#0F2A1B"), Color.parseColor("#0A1F14"), Color.parseColor("#06140D"), Color.parseColor("#030B07")};
            Random r = new Random(42);
            for (int layer = 0; layer < colors.length; layer++) {
                p.setColor(colors[layer]);
                float base = h * (0.62f + layer * 0.13f);
                float size = h * (0.16f + layer * 0.07f);
                for (float x = -size; x < w + size; x += size * (0.55f - layer * 0.04f)) {
                    float tx = x + r.nextFloat() * size * 0.3f;
                    float th = size * (1.2f + r.nextFloat() * 0.8f);
                    drawPine(canvas, tx, base, size * 0.5f, th);
                }
                canvas.drawRect(0, base, w, h, p);
                // fog band
                p.setShader(new LinearGradient(0, base - size * 0.6f, 0, base + size * 0.2f, Color.TRANSPARENT, Color.parseColor("#2A9FB89A"), Shader.TileMode.CLAMP));
                canvas.drawRect(0, base - size * 0.6f, w, base + size * 0.2f, p);
                p.setShader(null);
            }
        }

        private void drawPine(Canvas c, float x, float baseY, float halfW, float height) {
            for (int i = 0; i < 4; i++) {
                float top = baseY - height + i * height * 0.2f;
                float bottom = baseY - height * 0.1f - (3 - i) * height * 0.14f + height * 0.2f;
                float hw = halfW * (0.45f + i * 0.2f);
                path.reset();
                path.moveTo(x, top);
                path.lineTo(x - hw, bottom);
                path.lineTo(x + hw, bottom);
                path.close();
                c.drawPath(path, p);
            }
        }
    }
}
