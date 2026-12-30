package com.fanyi.app;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** 同一句话用中文和外语各识别一遍后，判断说的是哪种。 */
final class Judge {
    /** 两三个字的常用语太短，按分数容易输给外语的音译（如 니하오），直接认作中文。 */
    private static final Set<String> COMMON = new HashSet<>(Arrays.asList(
        "你好", "您好", "你好吗", "谢谢", "谢谢你", "谢谢您", "再见", "早上好", "晚上好", "对不起", "不好意思", "没关系", "多少钱", "好的", "不用", "不要", "可以"));

    /** 外语的 Hello、Halo 常被中文识别器写成这些字。 */
    private static final Set<String> GREETING = new HashSet<>(Arrays.asList("哈喽", "哈啰", "哈罗", "哈咯", "嗨"));

    static boolean isChinese(String zh, float zhConfidence, String other, float otherConfidence) {
        if (zh.isEmpty()) return false;
        // 中文识别器听到英语会直接写出英文
        if (han(zh) * 2 < size(zh)) return false;
        if (!other.isEmpty() && GREETING.contains(zh)) return false;
        if (other.isEmpty() || COMMON.contains(zh)) return true;
        return size(zh) * weight(zhConfidence) >= size(other) * weight(otherConfidence);
    }

    /** 置信度大多落在 0.6 到 0.95 之间，减去底数才有区分度。没有置信度时按中等处理。 */
    private static float weight(float c) { return c <= 0 ? 0.25f : Math.max(0.05f, c - 0.6f); }

    private static int han(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (Character.UnicodeScript.of(s.charAt(i)) == Character.UnicodeScript.HAN) n++;
        return n;
    }

    /** 大约相当于几个汉字：汉字、假名、谚文按字算，字母文字约 2.9 个字母算一个音节。 */
    static float size(String s) {
        float n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isLetterOrDigit(c)) continue;
            switch (Character.UnicodeScript.of(c)) {
                case HAN: case HIRAGANA: case KATAKANA: case HANGUL: n += 1; break;
                default: n += 1 / 2.9f;
            }
        }
        return n;
    }

    private Judge() {}
}
