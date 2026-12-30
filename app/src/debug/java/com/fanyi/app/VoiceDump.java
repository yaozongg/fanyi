package com.fanyi.app;

import android.app.Activity;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;

import java.io.File;

/** 调试用：把每个中文声音合成到文件，供 tools/pitch.py 测音高。 */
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
            if (!l.equals("zh") && !l.equals("cmn") && !l.equals("yue")) continue;
            Log.i("VoiceDump", "voice " + v.getName() + " " + v.getLocale() + " net=" + v.isNetworkConnectionRequired() + " " + v.getFeatures());
            tts.setVoice(v);
            tts.synthesizeToFile("今天天氣很好，我們一起去公園散步。", null, new File(getExternalFilesDir(null), v.getName() + ".wav"), v.getName());
            n++;
        }
        Log.i("VoiceDump", "queued " + n);
    }

    @Override protected void onDestroy() { tts.shutdown(); super.onDestroy(); }
}
