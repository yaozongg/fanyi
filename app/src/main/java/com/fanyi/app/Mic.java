package com.fanyi.app;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** 录音并按停顿断句，得到 16 kHz 单声道 PCM。 */
final class Mic {
    static final int RATE = 16000;

    /** 控制录音：finish = 说完了，交去识别；cancel = 丢弃。 */
    static final class Recording { volatile boolean finish, cancel; }

    interface Level { void on(float rms); }

    /** 录一句话，停顿约 1.1 秒自动断句。没有听到人声时返回 null。 */
    @SuppressLint("MissingPermission")
    static byte[] record(Recording r, Level level) throws IOException {
        int chunk = RATE / 10;
        AudioRecord rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            Math.max(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), chunk * 8));
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) { rec.release(); throw new IOException("麦克风被占用"); }
        ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        short[] buf = new short[chunk];
        Endpoint cut = new Endpoint();
        try {
            rec.startRecording();
            while (!r.finish && !r.cancel) {
                int n = rec.read(buf, 0, chunk);
                if (n <= 0) throw new IOException("录音失败");
                double sum = 0;
                for (int k = 0; k < n; k++) sum += (double) buf[k] * buf[k];
                float rms = (float) Math.sqrt(sum / n);
                level.on(rms);
                ByteBuffer b = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN);
                b.asShortBuffer().put(buf, 0, n);
                pcm.write(b.array());
                boolean end = cut.add(rms);
                if (!cut.speech && pcm.size() > RATE * 2) { // 开口前只保留最近半秒
                    byte[] all = pcm.toByteArray();
                    pcm.reset();
                    pcm.write(all, all.length - RATE, RATE);
                }
                if (end) break;
            }
        } finally { rec.release(); }
        return r.cancel || !cut.speech ? null : pcm.toByteArray();
    }

    private Mic() {}
}
