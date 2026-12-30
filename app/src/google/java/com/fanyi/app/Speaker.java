package com.fanyi.app;

import android.content.Context;
import android.media.MediaPlayer;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;

/** 朗读：手机自带语音，或播放云端返回的 mp3。回调都在主线程。 */
final class Speaker {
    interface Done { void on(String problem); }

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final TextToSpeech tts;
    private int state; // 0 初始化中, 1 可用, -1 不可用
    private int seq;
    private Runnable waiting;
    private Runnable local;   // 联网人声没成功时，改用离线人声再读
    private boolean started;
    private long localUntil;  // 网慢过一次，之后两分钟直接用离线人声
    private Done done;
    private MediaPlayer player;

    Speaker(Context c) {
        ctx = c.getApplicationContext();
        tts = new TextToSpeech(ctx, s -> main.post(() -> {
            state = s == TextToSpeech.SUCCESS ? 1 : -1;
            Runnable w = waiting;
            waiting = null;
            if (w != null) w.run();
        }), "com.google.android.tts");
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { main.post(() -> { if (id.equals(String.valueOf(seq))) { started = true; if (BuildConfig.DEBUG) android.util.Log.i("fanyi", "VOICE start"); } }); }
            @Override public void onDone(String id) { end(id, null); }
            @Override public void onError(String id) { end(id, "朗读失败，请检查手机的文字转语音设置"); }
        });
    }

    private void end(String id, String problem) {
        main.post(() -> {
            if (!id.equals(String.valueOf(seq))) return;
            if (problem != null && local != null) fallBack(); else finish(problem);
        });
    }

    private void fallBack() {
        localUntil = SystemClock.elapsedRealtime() + 120_000;
        Runnable r = local;
        local = null;
        seq++;
        tts.stop();
        r.run();
    }

    private boolean online() {
        if (SystemClock.elapsedRealtime() < localUntil) return false;
        ConnectivityManager m = ctx.getSystemService(ConnectivityManager.class);
        NetworkCapabilities c = m.getNetworkCapabilities(m.getActiveNetwork());
        return c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private void finish(String problem) {
        Done d = done;
        done = null;
        if (d != null) d.on(problem);
    }

    /** 国内版提前加载自带人声，见 cn 目录。 */
    void prepare(Locale foreign) {}

    void speak(String text, Locale locale, boolean male, Done d) {
        stop();
        done = d;
        if (state == 0) waiting = () -> speakNow(text, locale, male, online());
        else speakNow(text, locale, male, online());
    }

    private void speakNow(String text, Locale locale, boolean male, boolean online) {
        if (state != 1) { finish("手机没有可用的文字转语音引擎"); return; }
        if (tts.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE) {
            finish("手机缺少这种语言的语音包，可在系统“文字转语音”里下载");
            return;
        }
        float pitch = 1f;
        Voice v = Voices.pick(tts, locale, male, online);
        local = null;
        if (v != null || locale.getLanguage().equals("zh")) { // 没挑过声音的外语用系统默认
            if (BuildConfig.DEBUG) android.util.Log.i("fanyi", "VOICE " + (v == null ? "none" : v.getName()));
            if (v != null) tts.setVoice(v);
            else if (male) pitch = 0.72f; // 找不到男声时降低音调代替
        }
        tts.setPitch(pitch);
        String key = String.valueOf(++seq);
        if (v != null && v.isNetworkConnectionRequired()) {
            started = false;
            local = () -> speakNow(text, locale, male, false);
            main.postDelayed(() -> { if (key.equals(String.valueOf(seq)) && !started && local != null) fallBack(); }, 2000); // 网慢就不等了
        }
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, new Bundle(), key) != TextToSpeech.SUCCESS) finish("朗读失败");
    }

    void play(byte[] mp3, Done d) {
        stop();
        done = d;
        File f = new File(ctx.getCacheDir(), "speech.mp3");
        try {
            try (FileOutputStream o = new FileOutputStream(f)) { o.write(mp3); }
            MediaPlayer p = player = new MediaPlayer();
            p.setDataSource(f.getPath());
            p.setOnCompletionListener(x -> { if (player == p) finish(null); });
            p.setOnErrorListener((x, a, b) -> { if (player == p) finish("播放失败"); return true; });
            p.prepare();
            p.start();
        } catch (Exception e) { finish("播放失败"); }
    }

    /** 停止朗读，不触发回调。 */
    void stop() {
        seq++;
        done = null;
        waiting = local = null;
        if (state == 1) tts.stop();
        if (player != null) { player.release(); player = null; }
    }

    void close() { stop(); tts.shutdown(); }
}
