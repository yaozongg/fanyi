package com.fanyi.app;

/** 北京话。听：换成书面说法再翻译；说：译文换成带儿化的说法，用普通话声音读。都是简体。 */
final class Beijing {
    private static final String[] TO_WRITTEN = {
        "米尔早", "明天早", "米尔晚", "明天晚", "米尔上", "明天上", "米尔下", "明天下", "米尔中", "明天中", "米尔见", "明天见", // “明儿”常被听成“米尔”
        "今儿个", "今天", "今儿", "今天", "明儿个", "明天", "明儿", "明天", "昨儿个", "昨天", "昨儿", "昨天",
        "后儿", "后天", "前儿", "前天", "哪儿", "哪里", "这儿", "这里", "那儿", "那里", "一点儿", "一点",
        "有点儿", "有点", "快点儿", "快点", "慢点儿", "慢点", "一块儿", "一起", "一会儿", "一会儿", "玩儿", "玩",
        "没事儿", "没事", "事儿", "事", "味儿", "味道", "聊天儿", "聊天", "小孩儿", "小孩", "拐弯儿", "拐弯",
        "胡同儿", "胡同", "门口儿", "门口", "倍儿", "非常", "压根儿", "根本", "麻溜儿", "赶快", "麻溜", "赶快",
        "门儿清", "很清楚", "爷们儿", "男人", "甭客气", "不客气", "甭", "不用", "咋卖", "多少钱", "怎么卖", "多少钱", "咋样", "怎么样", "咋", "怎么",
        "啥", "什么", "干嘛呢", "在做什么", "干吗呢", "在做什么", "干嘛", "做什么", "干吗", "做什么", "忒", "太",
        "瞅", "看", "得嘞", "好的", "劳驾", "请问", "回见", "再见", "起开", "让开", "没辙", "没办法",
        "溜达", "散步", "打的", "坐出租车", "您", "你",
    };
    private static final String[] TO_SPOKEN = {
        "不用谢", "甭客气", "不客气", "甭客气", "不用", "甭", "你好", "您好", "今天", "今儿", "明天", "明儿",
        "昨天", "昨儿", "哪里", "哪儿", "这里", "这儿", "那里", "那儿", "一点", "一点儿", "有点", "有点儿",
        "快点", "快点儿", "慢点", "慢点儿", "一会", "一会儿", "一起", "一块儿", "玩", "玩儿", "没事", "没事儿",
        "有事", "有事儿", "味道", "味儿", "聊天", "聊天儿", "小孩", "小孩儿", "拐弯", "拐弯儿", "胡同", "胡同儿",
        "门口", "门口儿", "非常", "倍儿",
    };
    /** 这些词里含有上面的字，不能拆。 */
    private static final String[] KEEP_WRITTEN = {"打的士", "打的电话"};
    private static final String[] KEEP_SPOKEN = {"这里面", "那里面", "哪里面", "一点点", "有点击", "玩具", "玩笑", "玩家", "玩耍", "玩弄", "有事业", "聊天室", "一会议", "小孩子", "用不用", "一起来", "今天气", "明天气", "昨天气", "非常规"};

    static String toWritten(String s) { return swap(s, TO_WRITTEN, KEEP_WRITTEN); }
    static String toSpoken(String s) { return swap(s, TO_SPOKEN, KEEP_SPOKEN); }

    private static String swap(String s, String[] words, String[] keep) {
        StringBuilder o = new StringBuilder();
        next:
        for (int i = 0; i < s.length(); ) {
            for (String k : keep) if (s.startsWith(k, i)) { o.append(k); i += k.length(); continue next; }
            int best = -1;
            for (int w = 0; w < words.length; w += 2)
                if (s.startsWith(words[w], i) && (best < 0 || words[w].length() > words[best].length()) && fits(s, i, words[w], words[w + 1])) best = w;
            if (best >= 0) { o.append(words[best + 1]); i += words[best].length(); } else o.append(s.charAt(i++));
        }
        return o.toString();
    }

    private static boolean fits(String s, int i, String from, String to) {
        int end = i + from.length();
        char after = end < s.length() ? s.charAt(end) : ' ';
        if (from.endsWith("儿") && "子童女媳".indexOf(after) >= 0) return false; // 这儿子、那儿童
        if (to.endsWith("儿") && after == '儿') return false;                    // 已经有儿化
        if (from.equals("一点")) { // “下午一点”“一点半”是钟点
            char before = i > 0 ? s.charAt(i - 1) : ' ';
            return "午上晨夜十天在到".indexOf(before) < 0 && "钟半整到前后左一二三四五六七八九十0123456789".indexOf(after) < 0;
        }
        return true;
    }

    private Beijing() {}
}
