package com.fanyi.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ResolveInfo;
import android.media.AudioFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.provider.Settings;
import android.speech.ModelDownloadListener;
import android.speech.RecognitionListener;
import android.speech.RecognitionService;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Objects;

/** 手机自带语音识别，一次听一句。只在主线程使用。 */
final class Listener implements RecognitionListener {
    interface Events {
        void partial(String text);
        void level(float rms);
        /** error 为 0 表示正常；text 为空表示没听到话。 */
        void result(String text, float confidence, int error);
    }
    interface Download { void on(boolean ok); }
    interface Detected { void on(String text, String lang); }

    /** 国内版总是先录音再识别，见 cn 目录。 */
    static final boolean RECORDS = false;
    void prepare(String foreign) {}
    void detect(byte[] pcm, String foreign, Detected d) { throw new UnsupportedOperationException(); }

    static final String SPEECH = "com.google.android.tts", GOOGLE = "com.google.android.googlequicksearchbox";

    private final Context ctx;
    private Events out;
    private SpeechRecognizer rec;
    private ComponentName using;
    private ServiceConnection grant;
    private String last = "";
    private float confidence;

    Listener(Context c) { ctx = c; }

    boolean available() { return SpeechRecognizer.isRecognitionAvailable(ctx); }

    /** 能否把录好的声音交给识别服务，自动判断语言要用。 */
    boolean canReplay() { return Build.VERSION.SDK_INT >= 33 && find(SPEECH) != null; }

    private ComponentName find(String pkg) {
        for (ResolveInfo r : ctx.getPackageManager().queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE).setPackage(pkg), 0))
            return new ComponentName(r.serviceInfo.packageName, r.serviceInfo.name);
        return null;
    }

    /** 自动模式用 Google 语音服务；粤语、日语它不支持，优先用 Google 应用；其余用系统默认。 */
    private ComponentName service(String tag, boolean replay) {
        if (replay) return find(SPEECH);
        if (tag.startsWith("yue") || tag.startsWith("ja")) {
            ComponentName g = find(GOOGLE);
            if (g != null) return g;
        }
        String s = Settings.Secure.getString(ctx.getContentResolver(), "voice_recognition_service");
        return s == null ? null : ComponentName.unflattenFromString(s);
    }

    private SpeechRecognizer create(ComponentName c) {
        return c == null ? SpeechRecognizer.createSpeechRecognizer(ctx) : SpeechRecognizer.createSpeechRecognizer(ctx, c);
    }

    private static Intent intent(String tag) {
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
    }

    /** pcm 为空时听麦克风，否则识别这段录音。offline 表示优先用离线语音包。 */
    void start(String tag, byte[] pcm, boolean offline, Events e) {
        cancel();
        last = "";
        confidence = 0;
        Intent i = intent(tag).putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offline);
        if (pcm != null && Build.VERSION.SDK_INT >= 33) {
            try {
                i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe(pcm))
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, Mic.RATE);
            } catch (IOException x) { e.result("", 0, SpeechRecognizer.ERROR_AUDIO); return; }
        }
        out = e;
        ComponentName c = service(tag, pcm != null);
        // 同一个服务重复使用同一个识别器：销毁后立刻新建会互相打断（错误 11）
        if (rec == null || !Objects.equals(c, using)) {
            drop();
            using = c;
            rec = create(c);
            rec.setRecognitionListener(this);
        }
        rec.startListening(i);
    }

    private static ParcelFileDescriptor pipe(byte[] pcm) throws IOException {
        ParcelFileDescriptor[] p = ParcelFileDescriptor.createPipe();
        new Thread(() -> {
            try (OutputStream o = new ParcelFileDescriptor.AutoCloseOutputStream(p[1])) {
                o.write(pcm);
                o.write(new byte[Mic.RATE * 2]); // 结尾补一秒静音，便于断句
            } catch (IOException ignored) { }    // 识别服务提前结束读取
        }).start();
        return p[0];
    }

    /** 让识别服务下载缺少的语音包。返回 false 表示这台手机不支持由 app 触发。 */
    boolean download(String tag, boolean replay, Download d) {
        if (Build.VERSION.SDK_INT < 34) return false;
        ComponentName c = service(tag, replay);
        release();
        if (c != null) {
            // 识别服务要弹出下载确认窗口，绑定时授予它从后台弹窗的权限
            ServiceConnection s = new ServiceConnection() {
                @Override public void onServiceConnected(ComponentName n, IBinder b) {}
                @Override public void onServiceDisconnected(ComponentName n) {}
            };
            try {
                if (ctx.bindService(new Intent(RecognitionService.SERVICE_INTERFACE).setComponent(c), s,
                    Context.BIND_AUTO_CREATE | Context.BIND_ALLOW_ACTIVITY_STARTS)) grant = s;
                else ctx.unbindService(s);
            } catch (RuntimeException ignored) { }
        }
        SpeechRecognizer r = create(c);
        r.triggerModelDownload(intent(tag), ctx.getMainExecutor(), new ModelDownloadListener() {
            @Override public void onProgress(int percent) {}
            @Override public void onScheduled() {}
            @Override public void onSuccess() { r.destroy(); d.on(true); }
            @Override public void onError(int e) { r.destroy(); d.on(false); }
        });
        return true;
    }

    private void release() { if (grant != null) { ctx.unbindService(grant); grant = null; } }

    void finish() { if (rec != null) rec.stopListening(); }

    void cancel() {
        if (out != null && rec != null) rec.cancel();
        out = null;
    }

    private void drop() { if (rec != null) { rec.destroy(); rec = null; } }

    /** 丢弃当前连接，下次重新建立。 */
    void reset() { cancel(); drop(); }

    void close() { cancel(); drop(); release(); }

    private void read(Bundle b) {
        ArrayList<String> a = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (a == null || a.isEmpty() || a.get(0) == null || a.get(0).trim().isEmpty()) return;
        last = a.get(0).trim();
        float[] f = b.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES);
        confidence = f == null || f.length == 0 ? 0 : f[0];
    }

    private void end(int error) {
        Events e = out;
        out = null;
        if (error != 0) drop();
        if (e != null) e.result(last, confidence, error);
    }

    /** 有的识别服务最终结果是空的，文字只出现在中间结果里，所以保留最后一次。 */
    @Override public void onResults(Bundle b) { read(b); end(0); }

    @Override public void onError(int code) {
        boolean silence = code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
        end(silence ? 0 : code);
    }

    @Override public void onPartialResults(Bundle b) {
        read(b);
        if (out != null && !last.isEmpty()) out.partial(last);
    }

    @Override public void onRmsChanged(float v) { if (out != null) out.level(v); }
    @Override public void onReadyForSpeech(Bundle b) {}
    @Override public void onBeginningOfSpeech() {}
    @Override public void onBufferReceived(byte[] b) {}
    @Override public void onEndOfSpeech() {}
    @Override public void onEvent(int t, Bundle b) {}
}
