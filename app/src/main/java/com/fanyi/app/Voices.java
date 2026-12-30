package com.fanyi.app;

import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 在 Google 语音包里按性别挑最自然的声音。编号没有官方性别标注，用 tools/pitch.py 实测过音高。 */
final class Voices {
    private static final List<String> FEMALE = Arrays.asList("ctc", "ccc", "ssa", "yuc", "yue", "jar", "iob", "tpf", "sfg", "dfz", "idc", "ism", "kob");
    private static final List<String> MALE = Arrays.asList("ctd", "cte", "ccd", "cce", "yud", "yuf", "iol", "tpd", "iom", "idd", "ide", "koc", "kod");

    /** cmn-tw-x-ctd-local → ctd */
    static String id(Voice v) {
        String[] a = v.getName().split("-");
        return a.length > 3 && a[2].equals("x") ? a[3] : "";
    }

    private static boolean matches(Voice v, Locale want) {
        String l = v.getLocale().getLanguage(), w = want.getLanguage();
        boolean same = w.equals("zh") ? l.equals("zh") || l.equals("cmn") || l.equals("yue") : l.equals(w);
        return same && v.getLocale().getCountry().equals(want.getCountry());
    }

    /** online：联网人声音质和语调更好，有网时优先。 */
    static Voice pick(TextToSpeech tts, Locale locale, boolean male, boolean online) {
        Set<Voice> all;
        try { all = tts.getVoices(); } catch (RuntimeException e) { return null; }
        if (all == null) return null;
        List<String> ids = male ? MALE : FEMALE;
        Voice best = null;
        int bestScore = Integer.MAX_VALUE;
        for (Voice v : all) {
            if (!matches(v, locale) || !ids.contains(id(v))) continue;
            if (v.isNetworkConnectionRequired() && !online) continue;
            Set<String> f = v.getFeatures();
            int score = ids.indexOf(id(v));
            if (online && !v.isNetworkConnectionRequired()) score += 20;
            if (f != null && f.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) score += 40;
            if (score < bestScore) { best = v; bestScore = score; }
        }
        return best;
    }

    private Voices() {}
}
