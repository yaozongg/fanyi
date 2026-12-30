package com.fanyi.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizerResult;
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 国内版识别：SenseVoice，随安装包自带，不联网。识别一遍就同时知道说的是哪种语言。只在主线程调用。
 * SenseVoice 不会印尼语：外语选印尼语时，听出不是中文就再用 Whisper 按印尼语识别一遍。
 */
final class Listener {
    interface Events {
        void partial(String text);
        void level(float rms);
        void result(String text, float confidence, int error);
    }
    interface Download { void on(boolean ok); }
    interface Detected { void on(String text, String lang); }

    /** 总是先录音再识别。 */
    static final boolean RECORDS = true;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService slow = Executors.newSingleThreadExecutor(); // 印尼语引擎加载要几秒，单独放，不耽误中文
    private final Context ctx;
    private OfflineRecognizer rec, indo; // 分别只在 io、slow 线程碰

    Listener(Context c) {
        ctx = c.getApplicationContext();
        io.execute(() -> {
            OfflineSenseVoiceModelConfig sense = new OfflineSenseVoiceModelConfig();
            sense.setModel("asr.onnx");
            sense.setLanguage("auto");
            sense.setUseInverseTextNormalization(true);
            OfflineModelConfig m = new OfflineModelConfig();
            m.setSenseVoice(sense);
            m.setTokens("asr-tokens.txt");
            rec = make(m);
        });
    }

    private OfflineRecognizer make(OfflineModelConfig m) {
        m.setNumThreads(Cpu.THREADS);
        FeatureConfig f = new FeatureConfig();
        f.setSampleRate(Mic.RATE);
        OfflineRecognizerConfig cfg = new OfflineRecognizerConfig();
        cfg.setFeatConfig(f);
        cfg.setModelConfig(m);
        return new OfflineRecognizer(ctx.getAssets(), cfg);
    }

    /** 只有用到印尼语才加载，占几百 MB 内存。 */
    private void loadIndonesian() {
        if (indo != null) return;
        OfflineWhisperModelConfig w = new OfflineWhisperModelConfig();
        w.setEncoder("w-encoder.onnx");
        w.setDecoder("w-decoder.onnx");
        w.setLanguage("id");
        w.setTask("transcribe");
        OfflineModelConfig m = new OfflineModelConfig();
        m.setWhisper(w);
        m.setTokens("w-tokens.txt");
        m.setModelType("whisper");
        indo = make(m);
    }

    /** 选定外语后提前准备。 */
    void prepare(String foreign) { if (foreign.equals("id")) slow.execute(this::loadIndonesian); }

    private static String[] hear(OfflineRecognizer r, float[] x) {
        OfflineStream s = r.createStream();
        s.acceptWaveform(x, Mic.RATE);
        r.decode(s);
        OfflineRecognizerResult o = r.getResult(s);
        s.release();
        String text = o.getText().trim();
        // 只剩标点说明没听到话
        return new String[]{text.replaceAll("[\\p{P}\\s]", "").isEmpty() ? "" : text, o.getLang().replaceAll("[<|>]", "")};
    }

    /** foreign 是选定的外语。结果里的 lang 是 zh、yue、en、ja、ko、id。 */
    void detect(byte[] pcm, String foreign, Detected d) {
        io.execute(() -> {
            ShortBuffer b = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            float[] x = new float[b.remaining()];
            for (int i = 0; i < x.length; i++) x[i] = b.get(i) / 32768f;
            String[] r = hear(rec, x);
            if (foreign.equals("id") && !r[0].isEmpty() && !r[1].equals("zh") && !r[1].equals("yue")) {
                slow.execute(() -> {
                    loadIndonesian();
                    String t = hear(indo, x)[0];
                    main.post(() -> d.on(t, "id"));
                });
                return;
            }
            String text = r[0], lang = r[1];
            main.post(() -> d.on(text, lang));
        });
    }

    boolean available() { return true; }
    boolean canReplay() { return true; }
    void start(String tag, byte[] pcm, boolean offline, Events e) { throw new UnsupportedOperationException(); }
    boolean download(String tag, boolean replay, Download d) { return false; }
    void finish() {}
    void cancel() {}
    void reset() {}
    void close() { io.execute(() -> { if (rec != null) rec.release(); rec = null; }); slow.execute(() -> { if (indo != null) indo.release(); indo = null; }); io.shutdown(); slow.shutdown(); }
}
