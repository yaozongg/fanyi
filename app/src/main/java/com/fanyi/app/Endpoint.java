package com.fanyi.app;

/** 按音量断句，每 0.1 秒看一次。门槛跟着最近 3 秒里最安静的时候走，嘈杂环境也能断开。 */
final class Endpoint {
    private final float[] recent = new float[30];
    private int count, loud, quiet;
    boolean speech;

    /** 返回 true 表示这句话结束了，或一直没人说话。 */
    boolean add(float rms) {
        recent[count % 30] = rms;
        float floor = count < 10 ? 100 : Float.MAX_VALUE; // 第一秒还不知道环境多吵，按安静算
        for (int i = 0; i < Math.min(count + 1, 30); i++) floor = Math.min(floor, recent[i]);
        boolean voiced = rms > Math.max(300, floor * 3);
        count++;
        loud = voiced ? loud + 1 : 0;
        quiet = voiced ? 0 : quiet + 1;
        if (loud >= 2) speech = true;
        return speech ? quiet >= 11 || count >= 550 : count >= 100;
    }
}
