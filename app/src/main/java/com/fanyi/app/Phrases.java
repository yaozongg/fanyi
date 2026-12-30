package com.fanyi.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 常用句表（shared/phrases.txt）。说中了直接给准确译文，没说中就替换引擎容易译错的词。 */
final class Phrases {
    private static final String[] LANGS = {"zh", "en", "id"};
    /** 语言 → 归一化后的说法 → 各语言的标准说法 */
    private final Map<String, Map<String, String[]>> book = new HashMap<>();
    private final Map<String, List<String[]>> swaps = new HashMap<>();

    Phrases(Iterable<String> lines) {
        for (String l : LANGS) { book.put(l, new HashMap<>()); swaps.put(l, new ArrayList<>()); }
        for (String line : lines) {
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("> ", 2)) { swaps.get(line.substring(0, 2)).add(line.substring(4).split(" = ", 2)); continue; }
            String[] cols = line.split("\\|"), first = new String[LANGS.length];
            for (int i = 0; i < LANGS.length; i++) first[i] = cols[i].split("/")[0].trim();
            for (int i = 0; i < LANGS.length; i++) for (String s : cols[i].split("/")) book.get(LANGS[i]).putIfAbsent(key(s, LANGS[i]), first);
        }
    }

    /** 去掉标点、空格和客套开头结尾，便于匹配。 */
    static String key(String s, String lang) {
        String k = s.toLowerCase(Locale.ROOT).replaceAll("[\\p{P}\\p{S}\\s]+", lang.equals("zh") ? "" : " ").trim();
        String cut;
        switch (lang) {
            case "zh": k = k.replace('您', '你'); cut = k.replaceFirst("^请问(一下)?", "").replaceFirst("[啊呀呢哦]+$", ""); break;
            case "en": k = k.replaceAll("(?<=\\w) (s|m|re|ll|d|t|ve)\\b", "$1"); cut = k.replaceFirst(" please$", ""); break;
            default: cut = k.replaceFirst(" (ya|dong|kak|pak|bu|mas|mbak)$", "");
        }
        return cut.isEmpty() ? k : cut;
    }

    /** 表里有这句，而且不是一两个字的短词（短词容易听混）。 */
    boolean knows(String text, String lang) {
        Map<String, String[]> m = book.get(lang);
        return m != null && Judge.size(text) >= 2.9f && m.containsKey(key(text, lang));
    }

    /** 整句或每个分句都在表里才算说中，否则返回 null。 */
    String find(String text, String from, String to) {
        int col = Arrays.asList(LANGS).indexOf(to);
        Map<String, String[]> m = book.get(from);
        if (col < 0 || m == null) return null;
        String[] hit = m.get(key(text, from));
        if (hit != null) return hit[col];
        List<String> parts = new ArrayList<>();
        for (String s : text.split("[，。？！,.?!;；]+")) if (!s.trim().isEmpty()) parts.add(s);
        if (parts.size() == 1) { // 有的识别结果没有标点：你好请问洗手间在哪里
            String s = parts.get(0).trim();
            for (String hi : new String[]{"你好", "您好", "hello ", "hi ", "excuse me ", "halo ", "permisi "})
                if (s.toLowerCase(Locale.ROOT).startsWith(hi) && s.length() > hi.length()) { parts.set(0, hi); parts.add(s.substring(hi.length())); break; }
        }
        if (parts.size() < 2) return null;
        StringBuilder o = new StringBuilder();
        for (String s : parts) {
            hit = m.get(key(s, from));
            if (hit == null) return null;
            String t = hit[col];
            if (o.length() > 0 && !to.equals("zh")) o.append(' ');
            o.append(t);
            if ("？！?!".indexOf(t.charAt(t.length() - 1)) < 0) o.append(to.equals("zh") ? "。" : ".");
        }
        return o.toString();
    }

    String prepare(String text, String from) {
        List<String[]> l = swaps.get(from);
        if (l == null) return text;
        for (String[] s : l) text = text.replaceAll((from.equals("zh") ? "" : "(?i)") + s[0], s[1]);
        return text;
    }
}
