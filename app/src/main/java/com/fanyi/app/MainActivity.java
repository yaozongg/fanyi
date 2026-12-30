package com.fanyi.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** 打开即收音；再次打开（按键、快捷开关）或点圆钮停止。 */
@SuppressWarnings("deprecation")
public class MainActivity extends Activity implements Session.View {
    private static final int PICK_MODEL = 2;
    private Config cfg;
    private Session session;
    private TextView foreign, chinese, voice, partial, status;
    private final TextView[] dirs = new TextView[3];
    private LinearLayout log;
    private ScrollView scroll;
    private ImageButton mic;
    private WaveView wave;
    private String hint = "", problem = "";

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        cfg = new Config(this);
        build();
        session = new Session(this, cfg, this);
        configChanged();
        phase(Session.Phase.IDLE);
        if (saved == null && !test(getIntent())) { if (session.needsModel()) askModel(); else press(); }
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (!test(i)) press();
    }

    /** 只在调试版里：用文字或 PCM 文件代替麦克风，走完整流程。 */
    private boolean test(Intent i) {
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0) return false;
        String text = i.getStringExtra("text"), lang = i.getStringExtra("lang"), pcm = i.getStringExtra("pcm");
        if (text != null) session.heard(text, lang == null ? "" : lang);
        else if (pcm != null) {
            try { session.judge(Files.readAllBytes(new File(getExternalFilesDir(null), pcm).toPath())); }
            catch (IOException e) { message(e.toString()); }
        }
        if (i.hasExtra("wave")) { // 模拟说话的音量，检查图形
            for (int k = 0; k < 60; k++) {
                float v = 0.35f + 0.35f * (float) Math.sin(k * 0.9);
                wave.postDelayed(() -> level(v), k * 100);
            }
            return true;
        }
        return text != null || pcm != null;
    }

    private void press() {
        if (session.isOn()) { session.stop(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        else session.start();
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) session.start();
        else if (r.length > 0) message("需要麦克风权限才能收音，请在系统设置里允许");
    }

    @Override protected void onStart() { super.onStart(); session.shown(); }
    @Override protected void onStop() { super.onStop(); session.hidden(); }
    @Override protected void onDestroy() { session.close(); super.onDestroy(); }

    // ---- 界面 ----

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable shape(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(getColor(color));
        g.setCornerRadius(dp(radius));
        return g;
    }

    private TextView text(float sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(getColor(color));
        return t;
    }

    private TextView chip(LinearLayout row, Runnable tap) {
        TextView t = text(16, R.color.ink);
        t.setGravity(Gravity.CENTER);
        t.setBackground(shape(R.color.chip, 24));
        t.setOnClickListener(v -> tap.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(Config.SHOW_ID ? 68 : 56), 1);
        p.setMargins(dp(4), 0, dp(4), 0);
        row.addView(t, p);
        return t;
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(dp(16), in.getSystemWindowInsetTop() + dp(12), dp(16), in.getSystemWindowInsetBottom() + dp(20));
            return in;
        });
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | (night ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);

        LinearLayout top = new LinearLayout(this);
        foreign = chip(top, this::chooseForeign);
        if (BuildConfig.INDONESIAN) chinese = chip(top, this::chooseChinese);
        voice = chip(top, () -> { cfg.male = !cfg.male; changed(true); });
        chip(top, this::settings).setText(Bi.of("设置"));
        root.addView(top);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.BOTTOM);
        body.setPadding(dp(8), dp(16), dp(8), dp(16));
        log = new LinearLayout(this);
        log.setOrientation(LinearLayout.VERTICAL);
        body.addView(log);
        partial = text(20, R.color.dim);
        body.addView(partial);
        scroll.addView(body);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, 0, 1);
        sp.topMargin = dp(12);
        root.addView(scroll, sp);

        LinearLayout row = new LinearLayout(this);
        row.setBaselineAligned(false);
        for (int i = 0; i < 3; i++) {
            int d = i;
            dirs[i] = chip(row, () -> { cfg.direction = d; changed(false); });
        }
        root.addView(row);

        wave = new WaveView(this);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(dp(260), dp(56));
        wp.gravity = Gravity.CENTER_HORIZONTAL;
        wp.topMargin = dp(20);
        root.addView(wave, wp);

        mic = new ImageButton(this);
        mic.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mic.setPadding(dp(28), dp(28), dp(28), dp(28));
        mic.setOnClickListener(v -> press());
        LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(dp(96), dp(96));
        m.gravity = Gravity.CENTER_HORIZONTAL;
        m.topMargin = dp(16);
        root.addView(mic, m);
        status = text(15, R.color.dim);
        status.setGravity(Gravity.CENTER);
        status.setMinLines(Config.SHOW_ID ? 3 : 2);
        status.setPadding(0, dp(14), 0, 0);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);
        setContentView(root);
    }

    private void showStatus() { status.setText(Bi.of(problem.isEmpty() ? hint : problem, Bi.sub(problem.isEmpty() ? hint : problem), 0.85f)); }

    @Override public void phase(Session.Phase p) {
        boolean live = session != null && session.isOn();
        switch (p) {
            case LISTENING: hint = "正在听，再按一下停止"; break;
            case WORKING: hint = "正在翻译"; break;
            case SPEAKING: hint = live ? "正在朗读，读完继续听" : "正在朗读"; break;
            default: hint = "按一下开始说话";
        }
        wave.phase(p);
        if (p != Session.Phase.LISTENING) level(0);
        mic.setImageResource(live ? R.drawable.ic_stop : R.drawable.ic_mic);
        mic.setColorFilter(getColor(R.color.onAccent));
        mic.setBackground(shape(live ? R.color.live : R.color.accent, 48));
        mic.setContentDescription(live ? "停止收音" : "开始收音");
        if (live || BuildConfig.CHINA && session != null && session.needsModel()) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        showStatus();
    }

    @Override public void message(String t) { problem = t; showStatus(); }

    @Override public void level(float v) {
        wave.level(v);
        float s = 1f + 0.14f * v;
        mic.animate().scaleX(s).scaleY(s).setDuration(90);
    }

    @Override public void partial(String t) { partial.setText(t); toEnd(); }

    @Override public void pair(String original, String translated, boolean toChinese) {
        partial.setText("");
        TextView a = text(16, R.color.dim), b = text(28, R.color.ink);
        a.setText(original);
        a.setPadding(0, dp(20), 0, dp(4));
        b.setText(translated);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setContentDescription(translated + "，点一下重读");
        b.setOnClickListener(v -> session.replay(translated, toChinese));
        log.addView(a);
        log.addView(b);
        while (log.getChildCount() > 100) log.removeViewAt(0);
        toEnd();
    }

    private void toEnd() { scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN)); }

    @Override public void configChanged() {
        foreign.setText(Bi.of(cfg.foreignName()));
        if (chinese != null) chinese.setText(Bi.of(Config.CHINESE[cfg.chinese]));
        voice.setText(Bi.of(cfg.male ? "男声" : "女声"));
        String[] names = {"自动", cfg.foreignName() + "→中", "中→" + cfg.foreignName()};
        String en = Bi.en(cfg.foreignName()), id = Bi.id(cfg.foreignName());
        String[] english = {Bi.sub("自动"), Bi.join(en + "→Chinese", id + "→Tionghoa", "\n"), Bi.join("Chinese→" + en, "Tionghoa→" + id, "\n")};
        for (int i = 0; i < 3; i++) {
            boolean sel = cfg.direction == i;
            dirs[i].setText(Bi.of(names[i], english[i], 0.64f));
            dirs[i].setTextSize(names[i].length() > 5 ? 14 : 16);
            dirs[i].setSelected(sel);
            dirs[i].setTextColor(getColor(sel ? R.color.onAccent : R.color.ink));
            dirs[i].setBackground(shape(sel ? R.color.accent : R.color.chip, 24));
        }
    }

    private void changed(boolean preview) {
        cfg.save();
        configChanged();
        session.prepare();
        message("");
        if (session.isOn()) session.restart();
        else if (preview) session.replay(cfg.chinese == Config.BEIJING ? "您好，今儿认识您特高兴。" : "你好，很高兴认识你。", true);
    }

    private TextView title(String zh) {
        TextView t = text(20, R.color.ink);
        t.setText(Bi.of(zh));
        t.setPadding(dp(24), dp(20), dp(24), dp(8));
        return t;
    }

    /** 平时只列常用的两种（和正在用的），其余收在“更多语言”里。 */
    private void chooseForeign() {
        List<Integer> main = new ArrayList<>(), more = new ArrayList<>();
        for (int i = 0; i < Config.FOREIGN.length; i++) (Config.isMain(i) || i == cfg.foreign ? main : more).add(i);
        pickForeign("外语", main, more.isEmpty() ? null : more);
    }

    private void pickForeign(String title, List<Integer> list, List<Integer> more) {
        String[] n = new String[list.size() + (more == null ? 0 : 1)];
        for (int i = 0; i < list.size(); i++) n[i] = Config.FOREIGN[list.get(i)][0];
        if (more != null) n[list.size()] = "更多语言";
        new AlertDialog.Builder(this).setCustomTitle(title(title)).setSingleChoiceItems(Bi.all(n), list.indexOf(cfg.foreign), (d, i) -> {
            d.dismiss();
            if (i == list.size()) { pickForeign("更多语言", more, null); return; }
            cfg.foreign = list.get(i);
            changed(false);
        }).show();
    }

    private void chooseChinese() {
        new AlertDialog.Builder(this).setCustomTitle(title("中文")).setSingleChoiceItems(Bi.all(Config.CHINESE), cfg.chinese, (d, i) -> {
            cfg.chinese = i;
            d.dismiss();
            changed(true);
        }).show();
    }

    /** 国内版第一次使用：先说明要下载多大，同意了才下。 */
    private void askModel() {
        TextView t = text(15, R.color.ink);
        t.setText(Bi.of("第一次使用要下载翻译模型，约 1.3 GB，建议连 Wi-Fi。下载后不联网也能翻译。常用句现在就能用。已经有模型文件的，点“选择文件”导入。"));
        t.setPadding(dp(24), dp(8), dp(24), 0);
        new AlertDialog.Builder(this).setCustomTitle(title("下载翻译模型")).setView(t).setNegativeButton(Bi.of("以后再说"), null)
            .setNeutralButton(Bi.of("选择文件"), (d, w) -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try { startActivityForResult(i, PICK_MODEL); } catch (ActivityNotFoundException e) { message("手机没有文件选择器"); }
            })
            .setPositiveButton(Bi.of("开始下载"), (d, w) -> session.downloadModel()).show();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == PICK_MODEL && result == RESULT_OK && data != null && data.getData() != null) session.importModel(data.getData());
    }

    private void settings() {
        session.abort();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        TextView h = text(15, R.color.dim);
        h.setText(Bi.of("三星：系统“设置 → 高级功能 → 侧键”，双击选打开“翻译”。其他手机：设为默认数字助理，长按电源键启动。再按一次停止。"));
        box.addView(h);
        Button b = new Button(this);
        b.setText(Bi.of("设置按键启动"));
        b.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)); }
            catch (ActivityNotFoundException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        });
        box.addView(b);
        Button packs = new Button(this);
        packs.setText(Bi.of(BuildConfig.CHINA ? "下载翻译模型" : "下载离线语音包"));
        if (!BuildConfig.CHINA || session.needsModel()) box.addView(packs);
        Switch cloud = new Switch(this);
        cloud.setText(Bi.of("使用云端（微软 Azure）"));
        cloud.setTextSize(16);
        cloud.setMinHeight(dp(48));
        cloud.setChecked(cfg.cloud);
        box.addView(cloud);
        TextView n = text(13, R.color.dim);
        n.setText(Bi.of("开启后，录音和文字会发送到你的 Azure 账号处理，可能产生费用。"));
        box.addView(n);
        EditText key = field("Azure 密钥", cfg.key, true), region = field("区域，例如 eastasia", cfg.region, false);
        box.addView(key);
        box.addView(region);
        ScrollView s = new ScrollView(this);
        s.addView(box);
        AlertDialog[] dialog = {null};
        packs.setOnClickListener(v -> { dialog[0].dismiss(); if (BuildConfig.CHINA) askModel(); else session.downloadSpeech(); });
        dialog[0] = new AlertDialog.Builder(this).setCustomTitle(title("设置")).setView(s).setNegativeButton(Bi.of("取消"), null)
            .setPositiveButton(Bi.of("保存"), (d, w) -> {
                cfg.key = key.getText().toString().trim();
                cfg.region = region.getText().toString().trim().toLowerCase();
                boolean ok = cfg.key.matches("[A-Za-z0-9]+") && cfg.region.matches("[a-z0-9]+");
                cfg.cloud = cloud.isChecked() && ok;
                changed(false);
                if (cloud.isChecked() && !ok) message("密钥或区域没有填对，仍使用手机自带");
            }).show();
    }

    private EditText field(String label, String value, boolean secret) {
        EditText e = new EditText(this);
        e.setHint(label + " / " + Bi.join(Bi.en(label), Bi.id(label), " / "));
        e.setText(value);
        e.setSingleLine();
        e.setInputType(InputType.TYPE_CLASS_TEXT | (secret ? InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        return e;
    }
}
