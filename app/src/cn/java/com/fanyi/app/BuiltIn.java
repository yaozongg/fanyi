package com.fanyi.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.util.Log;

import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.GenerationConfig;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsMatchaModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** 自带人声：中文 Matcha（女声，男声用降调代替），英文 Piper（男女各一）。国内印尼版的英文和印尼文改用 Supertonic。 */
final class BuiltIn {
    private static final float LOW = 0.8f; // 中文男声：放慢采样率降调，同时加快语速抵消

    private final Context ctx;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Map<String, OfflineTts> voices = new HashMap<>(); // 只在 io 线程碰
    private volatile int turn;

    BuiltIn(Context c) { ctx = c; }

    static boolean speaks(Locale l) { return l.getLanguage().equals("zh") || l.getLanguage().equals("en") || better(l); }

    /** 自带的比手机的好：Supertonic 自然，而且男声女声都是真人声。 */
    static boolean better(Locale l) { return BuildConfig.CHINA_ID && !l.getLanguage().equals("zh"); }

    private static String name(boolean zh, boolean male) { return zh ? "zh" : BuildConfig.CHINA_ID ? "st" : male ? "en-male" : "en-female"; }

    private OfflineTts get(String name) throws IOException {
        OfflineTts v = voices.get(name);
        if (v == null) voices.put(name, v = load(name));
        return v;
    }

    private GeneratedAudio make(String text, Locale locale, boolean male) throws IOException {
        boolean zh = locale.getLanguage().equals("zh");
        String name = name(zh, male);
        OfflineTts v = get(name);
        if (!name.equals("st")) return v.generate(text, 0, zh && male ? 1 / LOW : 1f);
        GenerationConfig g = new GenerationConfig();
        g.setSid(male ? 5 : 0);
        g.setNumSteps(5);
        g.setExtra(Map.of("lang", locale.toLanguageTag().substring(0, 2)));
        return v.generateWithConfig(text, g);
    }

    /** 加载并空跑一次，不出声。 */
    void warm(Locale l) {
        io.execute(() -> {
            boolean zh = l.getLanguage().equals("zh");
            if (voices.containsKey(name(zh, false))) return;
            try { make(zh ? "你好" : "Halo", l, false); } catch (Exception | UnsatisfiedLinkError e) { Log.w("fanyi", "warm", e); }
        });
    }

    void speak(String text, Locale locale, boolean male, Consumer<Boolean> done) {
        int t = ++turn;
        io.execute(() -> {
            boolean ok = false;
            long t0 = System.currentTimeMillis();
            try {
                boolean low = locale.getLanguage().equals("zh") && male;
                GeneratedAudio a = make(text, locale, male);
                if (BuildConfig.DEBUG) Log.i("fanyi", "SYNTH " + (System.currentTimeMillis() - t0) + "ms 时长 " + a.getSamples().length * 1000L / a.getSampleRate() + "ms");
                ok = t != turn || play(a.getSamples(), Math.round(a.getSampleRate() * (low ? LOW : 1f)), t);
            } catch (Exception | UnsatisfiedLinkError e) { Log.w("fanyi", "voice", e); }
            if (t == turn) done.accept(ok);
        });
    }

    private OfflineTts loadSupertonic() {
        OfflineTtsSupertonicModelConfig s = new OfflineTtsSupertonicModelConfig();
        s.setDurationPredictor("st-duration_predictor.onnx");
        s.setTextEncoder("st-text_encoder.onnx");
        s.setVectorEstimator("st-vector_estimator.onnx");
        s.setVocoder("st-vocoder.onnx");
        s.setTtsJson("st-tts.json");
        s.setUnicodeIndexer("st-indexer.bin");
        s.setVoiceStyle("st-voice.bin");
        OfflineTtsModelConfig m = new OfflineTtsModelConfig();
        m.setSupertonic(s);
        m.setNumThreads(Cpu.THREADS);
        OfflineTtsConfig c = new OfflineTtsConfig();
        c.setModel(m);
        return new OfflineTts(ctx.getAssets(), c);
    }

    private OfflineTts load(String name) throws IOException {
        if (name.equals("st")) return loadSupertonic();
        String espeak = espeak();
        OfflineTtsModelConfig m = new OfflineTtsModelConfig();
        m.setNumThreads(Cpu.THREADS);
        OfflineTtsConfig c = new OfflineTtsConfig();
        if (name.equals("zh")) {
            OfflineTtsMatchaModelConfig z = new OfflineTtsMatchaModelConfig();
            z.setAcousticModel("zh.onnx");
            z.setVocoder("vocos.onnx");
            z.setLexicon("zh-lexicon.txt");
            z.setTokens("zh-tokens.txt");
            z.setDataDir(espeak);
            m.setMatcha(z);
            c.setRuleFsts("phone-zh.fst,date-zh.fst,number-zh.fst");
        } else {
            OfflineTtsVitsModelConfig e = new OfflineTtsVitsModelConfig();
            e.setModel(name + ".onnx");
            e.setTokens(name + "-tokens.txt");
            e.setDataDir(espeak);
            m.setVits(e);
        }
        c.setModel(m);
        return new OfflineTts(ctx.getAssets(), c);
    }

    /** 发音数据必须是真实文件，第一次用时解压。 */
    private String espeak() throws IOException {
        File dir = new File(ctx.getFilesDir(), "espeak-ng-data"), ok = new File(dir, ".ok");
        if (ok.exists()) return dir.getPath();
        String root = ctx.getFilesDir().getCanonicalPath() + File.separator;
        try (ZipInputStream z = new ZipInputStream(ctx.getAssets().open("espeak.zip"))) {
            byte[] b = new byte[1 << 16];
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                File f = new File(ctx.getFilesDir(), e.getName());
                if (!f.getCanonicalPath().startsWith(root)) throw new IOException(e.getName());
                if (e.isDirectory()) { f.mkdirs(); continue; }
                f.getParentFile().mkdirs();
                try (FileOutputStream o = new FileOutputStream(f)) { for (int n; (n = z.read(b)) > 0; ) o.write(b, 0, n); }
            }
        }
        ok.createNewFile();
        return dir.getPath();
    }

    /** 播放完才返回；中途被停止也算正常。 */
    private boolean play(float[] x, int rate, int t) throws InterruptedException {
        AudioTrack a = new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(Math.max(rate / 4 * 4, AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT))).build();
        try {
            a.play();
            for (int i = 0; i < x.length && t == turn; ) {
                int n = a.write(x, i, Math.min(rate / 10, x.length - i), AudioTrack.WRITE_BLOCKING);
                if (n <= 0) return false;
                i += n;
            }
            if (t == turn) a.stop(); // 把缓冲里剩下的播完
            for (int i = 0; i < 40 && t == turn && a.getPlaybackHeadPosition() < x.length; i++) Thread.sleep(25);
            return true;
        } finally { a.release(); }
    }

    void stop() { turn++; }
    void close() { stop(); io.execute(() -> { for (OfflineTts v : voices.values()) v.release(); voices.clear(); }); io.shutdown(); }
}
