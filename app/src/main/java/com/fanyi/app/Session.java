package com.fanyi.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 流程：听一句 → 翻译 → 朗读 → 继续听，直到再按一次。只在主线程调用。 */
final class Session {
    enum Phase { IDLE, LISTENING, WORKING, SPEAKING }

    interface View {
        void phase(Phase p);
        void partial(String text);
        void pair(String original, String translated, boolean toChinese);
        void message(String text);
        void level(float zeroToOne);
        void configChanged();
    }

    private static final int MAX_SILENT_ROUNDS = 6;

    private final Context ctx;
    private final Config cfg;
    private final View view;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newCachedThreadPool();
    private final Listener listener;
    private final Offline offline;
    private final Speaker speaker;

    private Phase phase = Phase.IDLE;
    private boolean on;      // 用户按下了开始，还没按停止
    private boolean gotText; // 这一轮已经拿到语音，正在处理
    private int turn;        // 每一轮加一，用来丢弃过期的回调
    private int silent, busyRetries;
    private Mic.Recording recording;

    Session(Context c, Config cfg, View v) {
        ctx = c;
        this.cfg = cfg;
        view = v;
        offline = new Offline(c);
        listener = new Listener(c);
        speaker = new Speaker(c);
        prepare();
    }

    /** 选项改变后调用。 */
    void prepare() {
        if (cfg.cloud) return;
        listener.prepare(cfg.foreignCode());
        offline.use(cfg.foreignCode(), this::notice);
        speaker.prepare(Locale.forLanguageTag(cfg.foreignTag()));
    }

    private void notice(String text) { main.post(() -> view.message(text)); }

    boolean needsModel() { return !cfg.cloud && offline.missing(); }

    void downloadModel() { abort(); offline.download(this::notice, () -> {}); }

    void importModel(android.net.Uri uri) { abort(); offline.importFrom(uri, this::notice); }

    void shown() { offline.wake(); }

    /** 离开 app：马上放开麦克风。 */
    void hidden() { abort(); offline.rest(); }

    boolean isOn() { return on; }

    void start() {
        speaker.stop();
        on = true;
        silent = busyRetries = 0;
        view.message("");
        listen();
    }

    /** 再按一下：正在听就把最后一句译完，正在朗读就立刻安静。 */
    void stop() {
        on = false;
        if (phase == Phase.LISTENING) {
            set(Phase.WORKING);
            if (recording != null) recording.finish = true;
            else listener.finish();
            int t = turn; // 有些识别服务停止后不再回调，避免一直卡住
            main.postDelayed(() -> { if (t == turn && phase == Phase.WORKING && !gotText) abort(); }, 6000);
        } else if (phase == Phase.SPEAKING) abort();
        else set(phase);
    }

    /** 立即丢弃一切。 */
    void abort() {
        on = false;
        turn++;
        listener.cancel();
        if (recording != null) { recording.cancel = true; recording = null; }
        speaker.stop();
        set(Phase.IDLE);
    }

    void restart() { if (on) { abort(); start(); } }

    private void set(Phase p) {
        if (BuildConfig.DEBUG && p != phase) Log.i("fanyi", "PHASE " + p);
        phase = p;
        view.phase(p);
    }

    private void listen() {
        int t = ++turn;
        gotText = false;
        set(Phase.LISTENING);
        String zh = cfg.zhRecognizeTag(), fo = cfg.foreignTag();
        if (cfg.cloud) { listenCloud(t); return; }
        if (!listener.available()) { fail("手机没有语音识别服务。请安装 Google 应用，或在设置里开启云端"); return; }
        if (cfg.direction == Config.AUTO && !listener.canReplay()) manual("这台手机不能自动判断语言，已切换为手动");
        if (cfg.direction == Config.AUTO || Listener.RECORDS) { listenBoth(t); return; }
        listener.start(cfg.direction == Config.TO_ZH ? fo : zh, null, false, new Hear(t) {
            @Override public void result(String text, float c, int error) {
                if (t != turn) return;
                if (error == 0) heard(text, ""); else failed(error);
            }
        });
    }

    private abstract class Hear implements Listener.Events {
        private final int t;
        Hear(int t) { this.t = t; }
        @Override public void partial(String text) { if (t == turn) view.partial(text); }
        @Override public void level(float rms) { if (t == turn) view.level(Math.max(0f, Math.min(1f, (rms + 2f) / 12f))); }
    }

    /** 自动模式：录下一句，用中文和外语各识别一遍，选更可信的。 */
    private void listenBoth(int t) {
        Mic.Recording r = recording = new Mic.Recording();
        io.execute(() -> {
            try {
                byte[] pcm = Mic.record(r, v -> main.post(() -> { if (t == turn) view.level(Math.min(1f, v / 4000f)); }));
                main.post(() -> {
                    if (t != turn) return;
                    recording = null;
                    if (pcm == null) heard("", ""); else judge(pcm);
                });
            } catch (Exception e) { main.post(() -> { if (t == turn) fail(reason(e)); }); }
        });
    }

    void judge(byte[] pcm) {
        gotText = true;
        set(Phase.WORKING);
        int t = turn;
        if (Listener.RECORDS) {
            listener.detect(pcm, cfg.foreignCode(), (text, lang) -> {
                if (BuildConfig.DEBUG) Log.i("fanyi", "HEAR " + lang + " " + text);
                if (t == turn) heard(text, lang.isEmpty() ? cfg.foreignTag() : lang);
            });
            return;
        }
        String zhTag = cfg.zhRecognizeTag(), foTag = cfg.foreignTag();
        replay(pcm, zhTag, t, 0, (zh, zc) -> {
            if (BuildConfig.DEBUG) Log.i("fanyi", "HEAR zh " + zc + " " + zh);
            boolean known = offline.knows(Config.simplified(zh), true);
            if (known) { heard(zh, zhTag); return; } // 是常用句，不必再用外语识别一遍
            replay(pcm, foTag, t, 0, (fo, fc) -> {
                if (BuildConfig.DEBUG) Log.i("fanyi", "HEAR fo " + fc + " " + fo);
                boolean chinese = !offline.knows(fo, false) && Judge.isChinese(zh, zc, fo, fc);
                heard(chinese ? zh : fo, chinese ? zhTag : foTag);
            });
        });
    }

    private interface Heard { void on(String text, float confidence); }

    /** 没有离线语音包、只能在线识别的语言。 */
    private final Set<String> online = new HashSet<>(Arrays.asList("yue-Hant-HK", "ja-JP"));

    /** 识别录好的一句。优先离线；偶发错误或超时用同一段录音重试，不用重说。 */
    private void replay(byte[] pcm, String tag, int t, int tries, Heard next) {
        boolean offline = !online.contains(tag);
        boolean[] ended = {false};
        Hear h = new Hear(t) {
            @Override public void partial(String text) {}
            @Override public void result(String text, float c, int error) {
                if (t != turn || ended[0]) return;
                ended[0] = true;
                if (error == 0) next.on(text, c);
                else if (offline && (error == 12 || error == 13)) { online.add(tag); replay(pcm, tag, t, tries, next); }
                // 谷歌的离线识别被打断后可能一直报忙，联网识别不受影响
                else if (offline && error == 8 && tries >= 1) { online.add(tag); replay(pcm, tag, t, 0, next); }
                else if (transientError(error) && tries < 2)
                    main.postDelayed(() -> { if (t == turn) replay(pcm, tag, t, tries + 1, next); }, 300);
                else failed(error);
            }
        };
        listener.start(tag, pcm, offline, h);
        main.postDelayed(() -> {
            if (t != turn || ended[0]) return;
            listener.reset(); // 断线后识别服务可能迟迟不返回
            h.result("", 0, 2);
        }, 6000);
    }

    /** 1、2 网络，5 客户端，8 忙，11 服务断开 */
    private static boolean transientError(int code) { return code == 1 || code == 2 || code == 5 || code == 8 || code == 11; }

    private void manual(String why) {
        cfg.direction = Config.TO_ZH;
        cfg.save();
        view.configChanged();
        view.message(why);
    }

    private void listenCloud(int t) {
        Mic.Recording r = recording = new Mic.Recording();
        String zh = cfg.chinese == Config.YUE ? "zh-HK" : "zh-CN", fo = cfg.foreignTag();
        String[] tags = cfg.direction == Config.AUTO ? new String[]{fo, zh}
            : new String[]{cfg.direction == Config.TO_ZH ? fo : zh};
        io.execute(() -> {
            try {
                byte[] pcm = Mic.record(r, v -> main.post(() -> { if (t == turn) view.level(Math.min(1f, v / 4000f)); }));
                if (r.cancel) return;
                main.post(() -> { if (t == turn) { recording = null; if (pcm != null) { gotText = true; set(Phase.WORKING); } } });
                String[] a = pcm == null ? new String[]{"", ""} : Azure.recognize(cfg, Azure.wav(pcm), tags);
                main.post(() -> { if (t == turn) heard(a[0], a[1]); });
            } catch (Exception e) { main.post(() -> { if (t == turn) fail(reason(e)); }); }
        });
    }

    private static String reason(Exception e) {
        String m = e.getMessage();
        return m != null && Config.looksChinese(m) ? m : "连接失败，请检查网络和设置";
    }

    /** 听到一句。lang 只在自动模式下有值。 */
    void heard(String text, String lang) {
        if (text.trim().isEmpty()) {
            view.partial("");
            if (!on) set(Phase.IDLE);
            else if (++silent >= MAX_SILENT_ROUNDS) { abort(); view.message("一段时间没有听到说话，已停止"); }
            else listen();
            return;
        }
        silent = busyRetries = 0;
        gotText = true;
        boolean zh = cfg.direction == Config.TO_FOREIGN;
        if (cfg.direction == Config.AUTO) {
            zh = lang.isEmpty() ? Config.looksChinese(text) : Config.isChineseTag(lang);
        }
        translate(text, !zh);
    }

    private void translate(String text, boolean toChinese) {
        set(Phase.WORKING);
        int t = turn;
        String source = toChinese ? text : show(text);
        if (cfg.cloud) {
            String zh = cfg.chinese == Config.YUE ? "yue" : "zh-Hans", fo = cfg.foreignCode();
            String heard = !toChinese && cfg.chinese == Config.BEIJING ? Beijing.toWritten(Config.simplified(text)) : text;
            io.execute(() -> {
                try {
                    String s = Azure.translate(cfg, heard, toChinese ? fo : zh, toChinese ? zh : fo);
                    main.post(() -> { if (t == turn) say(source, s, toChinese); });
                } catch (Exception e) { main.post(() -> { if (t == turn) fail(reason(e)); }); }
            });
        } else {
            offline.use(cfg.foreignCode(), this::notice);
            String plain = toChinese ? text : Config.simplified(text);
            if (!toChinese && cfg.chinese == Config.YUE) plain = Cantonese.toWritten(plain);
            if (!toChinese && cfg.chinese == Config.BEIJING) plain = Beijing.toWritten(plain);
            offline.translate(plain, toChinese, (s, problem) -> {
                if (t != turn) return;
                if (problem != null) fail(problem); else say(source, s, toChinese);
            });
        }
    }

    /** 粤语显示繁体，其余显示简体。 */
    private String show(String zh) { return cfg.chinese == Config.YUE ? Config.traditional(zh) : Config.simplified(zh); }

    private void say(String source, String translated, boolean toChinese) {
        view.message("");
        String result = toChinese && cfg.chinese == Config.BEIJING ? Beijing.toSpoken(Config.simplified(translated)) : translated;
        if (BuildConfig.DEBUG) Log.i("fanyi", "PAIR " + source + " => " + result);
        view.pair(source, toChinese ? show(result) : result, toChinese);
        read(result, toChinese);
    }

    private void read(String text, boolean toChinese) {
        set(Phase.SPEAKING);
        int t = turn;
        Speaker.Done done = problem -> {
            if (t != turn) return;
            if (problem != null) view.message(problem);
            if (on) listen(); else set(Phase.IDLE);
        };
        if (cfg.cloud) {
            String voice = cfg.azureVoice(toChinese);
            io.execute(() -> {
                try {
                    byte[] mp3 = Azure.speak(cfg, text, voice);
                    main.post(() -> { if (t == turn) speaker.play(mp3, done); });
                } catch (Exception e) { main.post(() -> { if (t == turn) done.on(reason(e)); }); }
            });
            return;
        }
        Locale l = Locale.forLanguageTag(toChinese ? Config.ZH_TAG[cfg.chinese] : cfg.foreignTag());
        speaker.speak(toChinese && (cfg.chinese == Config.TW || cfg.chinese == Config.YUE) ? Config.traditional(text) : text, l, cfg.male, done);
    }

    /** 重读一句，或试听声音。收音时不打断。 */
    void replay(String text, boolean toChinese) {
        if (on || phase == Phase.WORKING) return;
        turn++;
        read(text, toChinese);
    }

    private void failed(int code) {
        Log.w("fanyi", "speech error " + code);
        // 5 客户端、8 忙、11 服务断开：多为刚切换时的偶发问题，稍等重试
        if ((code == 5 || code == 8 || code == 11) && on && busyRetries++ < 3) {
            int t = turn;
            main.postDelayed(() -> { if (t == turn && on) listen(); }, 400);
            return;
        }
        boolean auto = cfg.direction == Config.AUTO;
        switch (code) {
            case 1: case 2: case 4: fail("语音识别连接失败，请检查网络（" + code + "）"); break;
            case 9: fail("没有麦克风权限"); break;
            case 12:
                abort();
                if (auto) manual("这种语言不能自动判断，已切换为手动，请再按一次");
                else view.message("手机的语音识别不支持这种语言，可在设置里改用云端");
                break;
            case 13: downloadSpeech(); break;
            default: fail("语音识别出错（" + code + "），请再试一次");
        }
    }

    /** 逐个下载当前两种语言的离线语音包，完成后提示。 */
    void downloadSpeech() {
        boolean auto = cfg.direction == Config.AUTO;
        abort();
        if (auto) download(new String[]{cfg.zhRecognizeTag(), cfg.foreignTag()}, 0, true);
        else download(new String[]{cfg.direction == Config.TO_ZH ? cfg.foreignTag() : cfg.zhRecognizeTag()}, 0, false);
    }

    private void download(String[] tags, int i, boolean auto) {
        if (i == tags.length) { online.retainAll(Arrays.asList("yue-Hant-HK", "ja-JP")); view.message("离线语音包已就绪，按一下开始"); return; }
        if (online.contains(tags[i]) && (tags[i].startsWith("yue") || tags[i].startsWith("ja"))) { download(tags, i + 1, auto); return; }
        view.message("请在弹窗里点下载（已经装好的会直接跳过）");
        boolean started = listener.download(tags[i], auto, ok -> {
            if (ok) download(tags, i + 1, auto);
            else view.message("语音识别包没有下载成功，请检查网络后再按一次");
        });
        if (!started) view.message("缺少语音识别包，请在系统设置的“语音”里下载这种语言");
    }

    private void fail(String why) { abort(); view.message(why); }

    void close() {
        abort();
        main.removeCallbacksAndMessages(null);
        listener.close();
        speaker.close();
        offline.close();
        io.shutdownNow();
    }
}
