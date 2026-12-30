package com.fanyi.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/**
 * 声波图形。收音：红色竖条随声音从中间向两边扩散，安静时轻轻起伏；
 * 翻译：圆点依次跳动；朗读：绿色缓和波浪；停止：收成一排静止的灰点。
 */
final class WaveView extends View {
    private static final int BARS = 31, HALF = BARS / 2;
    private static final long STEP = 45; // 每隔多少毫秒向外推一格

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] history = new float[HALF + 1]; // 0 是中间，也就是最新的声音
    private final float[] shown = new float[BARS];
    private Session.Phase phase = Session.Phase.IDLE;
    private float level;
    private long lastStep;

    WaveView(Context c) {
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // 下方文字已说明状态
    }

    void phase(Session.Phase p) {
        if (p == phase) return;
        phase = p;
        level = 0;
        java.util.Arrays.fill(history, 0);
        invalidate();
    }

    /** 0 到 1。开方让小声说话也看得出来。 */
    void level(float v) { level = Math.max(level, (float) Math.sqrt(Math.max(0f, Math.min(1f, v)))); }

    private float target(int i, long now) {
        int d = Math.abs(i - HALF);
        switch (phase) {
            case LISTENING:
                float idle = 0.07f + 0.05f * (float) Math.sin(now / 260.0 - d * 0.55);
                return Math.max(idle, history[d] * (1f - 0.55f * d / HALF));
            case WORKING:
                return 0.32f * (float) Math.pow(Math.max(0, Math.sin(now / 190.0 - i * 0.32)), 4);
            case SPEAKING:
                return (0.22f + 0.2f * (float) Math.sin(now / 170.0 + i * 0.7)) * (1f - 0.6f * d / HALF);
            default:
                return 0;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        boolean animate = ValueAnimator.areAnimatorsEnabled(); // 尊重系统“移除动画”
        long now = animate ? SystemClock.uptimeMillis() : 0;
        long t = SystemClock.uptimeMillis();
        if (t - lastStep >= STEP) {
            System.arraycopy(history, 0, history, 1, HALF);
            history[0] = level;
            level *= 0.72f;
            lastStep = t;
        }
        float gap = getWidth() / (float) BARS, w = Math.min(gap * 0.5f, getHeight() * 0.12f), mid = getHeight() / 2f;
        paint.setColor(getContext().getColor(phase == Session.Phase.LISTENING ? R.color.live
            : phase == Session.Phase.IDLE ? R.color.dim : R.color.accent));
        paint.setAlpha(phase == Session.Phase.IDLE ? 110 : 255);
        boolean moving = phase != Session.Phase.IDLE;
        for (int i = 0; i < BARS; i++) {
            float goal = target(i, now);
            shown[i] += (goal - shown[i]) * (animate ? 0.35f : 1f);
            if (shown[i] > 0.004f) moving = true; else if (phase == Session.Phase.IDLE) shown[i] = 0;
            float h = w + shown[i] * (getHeight() - w), x = gap * (i + 0.5f);
            canvas.drawRoundRect(x - w / 2, mid - h / 2, x + w / 2, mid + h / 2, w / 2, w / 2, paint);
        }
        if (moving) postInvalidateOnAnimation(); // 停止并收平后不再重绘，不耗电
    }
}
