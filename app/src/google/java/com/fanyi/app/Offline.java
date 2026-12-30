package com.fanyi.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** ML Kit 离线翻译。每种语言首次使用要下载约 30 MB 的翻译包。 */
final class Offline {
    interface Result { void on(String text, String problem); }

    private final Handler main = new Handler(Looper.getMainLooper());
    private Translator toZh, toForeign;
    private String code = "";
    private final Phrases phrases;

    Offline(Context c) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("phrases.txt"), StandardCharsets.UTF_8))) {
            phrases = new Phrases(r.lines().collect(Collectors.toList()));
        } catch (IOException e) { throw new IllegalStateException(e); } // 随安装包自带，不会缺
    }

    /** 选定外语并提前下载翻译包。 */
    void use(String foreign, Consumer<String> notice) {
        if (foreign.equals(code)) return;
        close();
        code = foreign;
        toZh = make(foreign, "zh");
        toForeign = make("zh", foreign);
        Translator t = toZh;
        // 用到哪种才下载哪种；已经下载过就不出声
        RemoteModelManager.getInstance().isModelDownloaded(new TranslateRemoteModel.Builder(foreign).build()).addOnSuccessListener(have -> {
            if (t != toZh) return;
            if (!have) notice.accept("正在下载翻译包，只需一次");
            t.downloadModelIfNeeded()
                .addOnSuccessListener(x -> { if (t == toZh && !have) notice.accept("翻译包已就绪，可以说话了"); })
                .addOnFailureListener(e -> { if (t == toZh) notice.accept("翻译包下载失败，首次使用请先联网"); });
        });
    }

    private static Translator make(String from, String to) {
        return Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build());
    }

    boolean knows(String text, boolean chinese) { return phrases.knows(text, chinese ? "zh" : code); }

    void translate(String text, boolean toChinese, Result r) {
        String from = toChinese ? code : "zh", hit = phrases.find(text, from, toChinese ? "zh" : code);
        if (hit != null) r.on(hit, null);
        else attempt(toChinese ? toZh : toForeign, phrases.prepare(text, from), 0, r);
    }

    /** 刚下载完时词典可能还没就绪，失败后稍等再试。 */
    private void attempt(Translator t, String text, int tries, Result r) {
        t.downloadModelIfNeeded()
            .addOnFailureListener(e -> r.on(null, "翻译包下载失败，首次使用请先联网"))
            .addOnSuccessListener(x -> t.translate(text)
                .addOnSuccessListener(s -> r.on(s, null))
                .addOnFailureListener(e -> {
                    Log.w("fanyi", "translate failed, try " + tries, e);
                    if (tries < 4) main.postDelayed(() -> attempt(t, text, tries + 1, r), 700);
                    else r.on(null, "翻译失败，请再说一遍");
                }));
    }

    // 国内版才需要自己管理模型，见 cn 目录
    boolean missing() { return false; }
    void download(Consumer<String> notice, Runnable done) {}
    void importFrom(android.net.Uri uri, Consumer<String> notice) {}
    void wake() {}
    void rest() {}

    void close() {
        if (toZh != null) toZh.close();
        if (toForeign != null) toForeign.close();
        toZh = toForeign = null;
        code = "";
    }
}
