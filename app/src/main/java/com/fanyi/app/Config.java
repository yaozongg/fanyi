package com.fanyi.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.icu.text.Transliterator;

/** 用户选项，存在应用私有目录。 */
final class Config {
    /** 名称, 语音识别代码, 翻译代码, Azure 女声, Azure 男声 */
    private static final String[][] ALL = {
        {"英语", "en-US", "en", "en-US-JennyNeural", "en-US-GuyNeural"},
        {"日语", "ja-JP", "ja", "ja-JP-NanamiNeural", "ja-JP-KeitaNeural"},
        {"韩语", "ko-KR", "ko", "ko-KR-SunHiNeural", "ko-KR-InJoonNeural"},
        {"法语", "fr-FR", "fr", "fr-FR-DeniseNeural", "fr-FR-HenriNeural"},
        {"德语", "de-DE", "de", "de-DE-KatjaNeural", "de-DE-ConradNeural"},
        {"西班牙语", "es-ES", "es", "es-ES-ElviraNeural", "es-ES-AlvaroNeural"},
        {"葡萄牙语", "pt-BR", "pt", "pt-BR-FranciscaNeural", "pt-BR-AntonioNeural"},
        {"意大利语", "it-IT", "it", "it-IT-ElsaNeural", "it-IT-DiegoNeural"},
        {"俄语", "ru-RU", "ru", "ru-RU-SvetlanaNeural", "ru-RU-DmitryNeural"},
        {"泰语", "th-TH", "th", "th-TH-PremwadeeNeural", "th-TH-NiwatNeural"},
        {"越南语", "vi-VN", "vi", "vi-VN-HoaiMyNeural", "vi-VN-NamMinhNeural"},
        {"印尼语", "id-ID", "id", "id-ID-GadisNeural", "id-ID-ArdiNeural"},
    };
    /** 国内版的识别引擎只会中、英、日、韩、粤；国内印尼版另加了印尼语引擎。 */
    static final String[][] FOREIGN = !BuildConfig.CHINA ? ALL
        : BuildConfig.CHINA_ID ? new String[][]{ALL[0], ALL[ALL.length - 1]} : new String[][]{ALL[0], ALL[1], ALL[2]};
    /** 直接列出来的外语，也是配了常用句的外语。 */
    static boolean isMain(int i) { return FOREIGN[i][2].equals("en") || FOREIGN[i][2].equals("id"); }
    /** 界面多一行印尼文。 */
    static final boolean SHOW_ID = BuildConfig.INDONESIAN || BuildConfig.CHINA_ID;
    static final int TW = 0, CN = 1, YUE = 2, BEIJING = 3;
    static final String[] CHINESE = {"台湾腔", "普通话", "粤语", "北京话"};
    static final String[] ZH_TAG = {"zh-TW", "zh-CN", "zh-HK", "zh-CN"};
    static final String[][] ZH_AZURE = {
        {"zh-TW-HsiaoChenNeural", "zh-TW-YunJheNeural"},
        {"zh-CN-XiaoxiaoNeural", "zh-CN-YunxiNeural"},
        {"zh-HK-HiuGaaiNeural", "zh-HK-WanLungNeural"},
        {"zh-CN-XiaoxiaoNeural", "zh-CN-YunxiNeural"},
    };
    static final int AUTO = 0, TO_ZH = 1, TO_FOREIGN = 2;

    private final SharedPreferences p;
    int foreign, chinese, direction;
    boolean male, cloud;
    String key, region;

    Config(Context c) {
        p = c.getSharedPreferences("config", Context.MODE_PRIVATE);
        foreign = find(p.getString("language", oldLanguage()));
        chinese = BuildConfig.INDONESIAN ? p.getInt("chinese", TW) : CN; // 通用版只用标准普通话
        direction = p.getInt("direction", AUTO);
        male = p.getBoolean("male", false);
        cloud = p.getBoolean("cloud", false);
        key = p.getString("key", "");
        region = p.getString("region", "");
    }

    /** 1.2 及以前存的是序号，按当时的顺序换算。 */
    private String oldLanguage() {
        String[] old = {"en", "ja", "ko", "fr", "de", "es", "pt", "it", "ru", "th", "vi", "id"};
        return old[Math.max(0, Math.min(p.getInt("foreign", BuildConfig.INDONESIAN ? 11 : 0), old.length - 1))];
    }

    private static int find(String code) {
        for (int i = 0; i < FOREIGN.length; i++) if (FOREIGN[i][2].equals(code)) return i;
        return BuildConfig.INDONESIAN ? FOREIGN.length - 1 : 0; // 选过的语言已删除时，回到本版默认
    }

    void save() {
        p.edit().putString("language", foreignCode()).putInt("chinese", chinese).putInt("direction", direction)
            .putBoolean("male", male).putBoolean("cloud", cloud)
            .putString("key", key).putString("region", region).apply();
    }

    String foreignName() { return FOREIGN[foreign][0]; }
    String foreignTag() { return FOREIGN[foreign][1]; }
    String foreignCode() { return FOREIGN[foreign][2]; }
    /** 台湾腔只影响读音；普通话识别统一用 cmn-Hans-CN。 */
    String zhRecognizeTag() { return chinese == YUE ? "yue-Hant-HK" : "cmn-Hans-CN"; }
    String azureVoice(boolean toChinese) {
        return toChinese ? ZH_AZURE[chinese][male ? 1 : 0] : FOREIGN[foreign][male ? 4 : 3];
    }

    static boolean isChineseTag(String tag) {
        String t = tag.toLowerCase();
        return t.startsWith("zh") || t.startsWith("cmn") || t.startsWith("yue");
    }

    /** 没有语种标签时按文字判断：有汉字且没有假名、谚文就是中文。 */
    static boolean looksChinese(String s) {
        boolean han = false;
        for (int i = 0; i < s.length(); i++) {
            Character.UnicodeScript u = Character.UnicodeScript.of(s.charAt(i));
            if (u == Character.UnicodeScript.HIRAGANA || u == Character.UnicodeScript.KATAKANA
                || u == Character.UnicodeScript.HANGUL) return false;
            han |= u == Character.UnicodeScript.HAN;
        }
        return han;
    }

    static String simplified(String s) { return Transliterator.getInstance("Hant-Hans").transliterate(s); }
    static String traditional(String s) { return Transliterator.getInstance("Hans-Hant").transliterate(s); }
}
