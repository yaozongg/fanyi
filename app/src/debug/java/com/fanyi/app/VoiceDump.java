package com.fanyi.app;

import android.app.Activity;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;

import java.io.File;

/** 调试用：把中文、英语、印尼语的每个声音合成到文件，供 tools/pitch.py 测音高。 */
public class VoiceDump extends Activity {
    private TextToSpeech tts;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        tts = new TextToSpeech(this, s -> runOnUiThread(this::dump), "com.google.android.tts");
    }

    private void dump() {
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) {}
            @Override public void onDone(String id) { Log.i("VoiceDump", "done " + id); }
            @Override public void onError(String id) { Log.i("VoiceDump", "error " + id); }
        });
        int n = 0;
        for (Voice v : tts.getVoices()) {
            String l = v.getLocale().getLanguage();
            String c = v.getLocale().getCountry(), text = l.equals("en") && c.equals("US") ? "Sure, no problem! Just go straight, and it'll be on your left."
                : l.equals("in") || l.equals("id") ? "Oke, nggak apa-apa. Lurus aja, nanti ada di sebelah kiri ya."
                : l.equals("zh") || l.equals("cmn") || l.equals("yue") ? "好啊，没问题！你直走，然后左转就到了。" : null;
            String only = getIntent().getStringExtra("only"); // 只录一种语言，例如 en
            if (text == null || only != null && !only.equals(l)) continue;
            Log.i("VoiceDump", "voice " + v.getName() + " " + v.getLocale() + " q=" + v.getQuality() + " net=" + v.isNetworkConnectionRequired() + " " + v.getFeatures());
            tts.setVoice(v);
            tts.synthesizeToFile(text, null, new File(getExternalFilesDir(null), v.getName() + ".wav"), v.getName());
            n++;
        }
        Log.i("VoiceDump", "queued " + n);
    }

    @Override protected void onDestroy() { tts.shutdown(); super.onDestroy(); }
}
