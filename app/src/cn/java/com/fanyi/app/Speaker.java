package com.fanyi.app;

import android.content.Context;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;

/** 国内版朗读：手机自带的语音引擎会说就用它，不会就用随安装包自带的人声。都不联网。回调都在主线程。 */
final class Speaker {
    interface Done { void on(String problem); }

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final TextToSpeech tts;
    private final BuiltIn builtIn;
    private int state; // 0 初始化中, 1 可用, -1 没有
    private int seq;
    private Runnable waiting;
    private Locale foreign;
    private Done done;
    private MediaPlayer player;

    Speaker(Context c) {
        ctx = c.getApplicationContext();
        builtIn = new BuiltIn(ctx);
        tts = new TextToSpeech(ctx, s -> main.post(() -> ready(s == TextToSpeech.SUCCESS ? 1 : -1)));
        main.postDelayed(() -> { if (state == 0) ready(-1); }, 3000); // 有的手机没有引擎也不回调
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) {}
            @Override public void onDone(String id) { end(id, null); }
            @Override public void onError(String id) { end(id, "朗读失败，请检查手机的文字转语音设置"); }
        });
    }

    private void ready(int s) {
        if (state != 0) return;
        state = s;
        warm();
        Runnable w = waiting;
        waiting = null;
        if (w != null) w.run();
    }

    private void end(String id, String problem) { main.post(() -> { if (id.equals(String.valueOf(seq))) finish(problem); }); }

    private void finish(String problem) {
        Done d = done;
        done = null;
        if (d != null) d.on(problem);
    }

    /** 选定外语后，把会用到的自带人声先加载好，第一句就不用等。 */
    void prepare(Locale l) { foreign = l; if (state != 0) warm(); }

    private void warm() {
        for (Locale l : new Locale[]{foreign, Locale.CHINA})
            if (l != null && BuiltIn.speaks(l) && !system(l)) builtIn.warm(l);
    }

    /** 手机自带的引擎会说，而且不比自带人声差。 */
    private boolean system(Locale l) { return !BuiltIn.better(l) && state == 1 && tts.isLanguageAvailable(l) >= TextToSpeech.LANG_AVAILABLE; }

    void speak(String text, Locale locale, boolean male, Done d) {
        stop();
        done = d;
        Runnable r = () -> speakNow(text, locale, male);
        if (state == 0) waiting = r; else r.run();
    }

    private void speakNow(String text, Locale locale, boolean male) {
        String key = String.valueOf(++seq);
        if (!system(locale) || tts.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE) {
            if (BuiltIn.speaks(locale)) {
                if (BuildConfig.DEBUG) Log.i("fanyi", "VOICE built-in " + locale);
                builtIn.speak(text, locale, male, ok -> end(key, ok ? null : "朗读失败"));
            } else finish("手机缺少这种语言的语音包，可在系统“文字转语音”里下载");
            return;
        }
        Voice v = Voices.pick(tts, locale, male, false);
        if (v != null) tts.setVoice(v);
        if (BuildConfig.DEBUG) Log.i("fanyi", "VOICE system " + tts.getDefaultEngine() + " " + (v == null ? "" : v.getName()));
        tts.setPitch(v == null && male ? 0.72f : 1f); // 分不出男声时降低音调代替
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
        waiting = null;
        if (state == 1) tts.stop();
        builtIn.stop();
        if (player != null) { player.release(); player = null; }
    }

    void close() { stop(); main.removeCallbacksAndMessages(null); tts.shutdown(); builtIn.close(); }
}
