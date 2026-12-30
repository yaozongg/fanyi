package com.fanyi.app;

import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 在 Google 语音包里挑中文男声、女声。 */
final class Voices {
    /** Google 语音包的内部编号（没有官方性别标注）。 */
    private static final List<String> FEMALE = Arrays.asList("ctc", "ccc", "ssa", "yuc", "yue", "jar");
    private static final List<String> MALE = Arrays.asList("ctd", "cte", "ccd", "cce", "yud", "yuf");

    /** cmn-tw-x-ctd-local → ctd */
    static String id(Voice v) {
        String[] a = v.getName().split("-");
        return a.length > 3 && a[2].equals("x") ? a[3] : "";
    }

    static boolean isMale(Voice v) { return v != null && MALE.contains(id(v)); }

    static boolean matches(Voice v, Locale want) {
        String lang = v.getLocale().getLanguage();
        return (lang.equals("zh") || lang.equals("cmn") || lang.equals("yue"))
            && v.getLocale().getCountry().equals(want.getCountry());
    }

    static Voice pick(TextToSpeech tts, Locale locale, boolean male) {
        Set<Voice> all;
        try { all = tts.getVoices(); } catch (RuntimeException e) { return null; }
        if (all == null) return null;
        List<String> ids = male ? MALE : FEMALE;
        Voice best = null;
        int bestScore = Integer.MAX_VALUE;
        for (Voice v : all) {
            if (!matches(v, locale) || !ids.contains(id(v))) continue;
            Set<String> f = v.getFeatures();
            int score = ids.indexOf(id(v));
            if (v.isNetworkConnectionRequired()) score += 10;
            if (f != null && f.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) score += 20;
            if (score < bestScore) { best = v; bestScore = score; }
        }
        return best;
    }

    private Voices() {}
}
