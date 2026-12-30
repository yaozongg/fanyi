package com.fanyi.app;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

/** ML Kit 离线翻译。每种语言首次使用要下载约 30 MB 的翻译包。 */
final class Offline {
    interface Result { void on(String text, String problem); }

    private final Handler main = new Handler(Looper.getMainLooper());
    private Translator toZh, toForeign;
    private String code = "";

    /** 选定外语并提前下载翻译包。 */
    void use(String foreign) {
        if (foreign.equals(code)) return;
        close();
        code = foreign;
        toZh = make(foreign, "zh");
        toForeign = make("zh", foreign);
        toZh.downloadModelIfNeeded();
    }

    private static Translator make(String from, String to) {
        return Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build());
    }

    void translate(String text, boolean toChinese, Result r) { attempt(toChinese ? toZh : toForeign, text, 0, r); }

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

    void close() {
        if (toZh != null) toZh.close();
        if (toForeign != null) toForeign.close();
        toZh = toForeign = null;
        code = "";
    }
}
