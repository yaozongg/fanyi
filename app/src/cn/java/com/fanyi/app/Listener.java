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

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 国内版识别：SenseVoice，随安装包自带，不联网。识别一遍就同时知道说的是哪种语言。只在主线程调用。 */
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
    private OfflineRecognizer rec; // 只在 io 线程碰

    Listener(Context c) {
        io.execute(() -> {
            OfflineSenseVoiceModelConfig sense = new OfflineSenseVoiceModelConfig();
            sense.setModel("asr.onnx");
            sense.setLanguage("auto");
            sense.setUseInverseTextNormalization(true);
            OfflineModelConfig m = new OfflineModelConfig();
            m.setSenseVoice(sense);
            m.setTokens("asr-tokens.txt");
            m.setNumThreads(Cpu.THREADS);
            OfflineRecognizerConfig cfg = new OfflineRecognizerConfig();
            FeatureConfig f = new FeatureConfig();
            f.setSampleRate(Mic.RATE);
            cfg.setFeatConfig(f);
            cfg.setModelConfig(m);
            rec = new OfflineRecognizer(c.getAssets(), cfg);
        });
    }

    /** lang 是 zh、yue、en、ja、ko。 */
    void detect(byte[] pcm, Detected d) {
        io.execute(() -> {
            ShortBuffer b = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            float[] x = new float[b.remaining()];
            for (int i = 0; i < x.length; i++) x[i] = b.get(i) / 32768f;
            OfflineStream s = rec.createStream();
            s.acceptWaveform(x, Mic.RATE);
            rec.decode(s);
            OfflineRecognizerResult r = rec.getResult(s);
            s.release();
            String text = r.getText().trim(), lang = r.getLang().replaceAll("[<|>]", "");
            // 只剩标点说明没听到话
            main.post(() -> d.on(text.replaceAll("[\\p{P}\\s]", "").isEmpty() ? "" : text, lang));
        });
    }

    boolean available() { return true; }
    boolean canReplay() { return true; }
    void start(String tag, byte[] pcm, boolean offline, Events e) { throw new UnsupportedOperationException(); }
    boolean download(String tag, boolean replay, Download d) { return false; }
    void finish() {}
    void cancel() {}
    void reset() {}
    void close() { io.execute(() -> { if (rec != null) rec.release(); rec = null; }); io.shutdown(); }
}
