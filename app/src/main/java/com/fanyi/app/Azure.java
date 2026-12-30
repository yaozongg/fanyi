package com.fanyi.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** 可选的云端路线：一个 Azure AI 服务（多服务）密钥同时用于识别、翻译、朗读。所有方法都会阻塞。 */
final class Azure {
    static byte[] wav(byte[] pcm) {
        ByteBuffer b = ByteBuffer.allocate(44 + pcm.length).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + pcm.length).put("WAVEfmt ".getBytes()).putInt(16)
            .putShort((short) 1).putShort((short) 1).putInt(Mic.RATE).putInt(Mic.RATE * 2)
            .putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(pcm.length).put(pcm);
        return b.array();
    }

    /** 返回 {文字, 识别到的语种}。传多个 locale 时由服务自动判断。 */
    static String[] recognize(Config c, byte[] wav, String... locales) throws Exception {
        String edge = "----fanyi" + System.nanoTime();
        String def = new JSONObject().put("locales", new JSONArray(locales)).toString();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(("--" + edge + "\r\nContent-Disposition: form-data; name=\"definition\"\r\nContent-Type: application/json\r\n\r\n" + def
            + "\r\n--" + edge + "\r\nContent-Disposition: form-data; name=\"audio\"; filename=\"a.wav\"\r\nContent-Type: audio/wav\r\n\r\n")
            .getBytes(StandardCharsets.UTF_8));
        o.write(wav);
        o.write(("\r\n--" + edge + "--\r\n").getBytes(StandardCharsets.UTF_8));
        JSONObject j = new JSONObject(new String(post(c,
            "https://" + c.region + ".api.cognitive.microsoft.com/speechtotext/transcriptions:transcribe?api-version=2025-10-15",
            "multipart/form-data; boundary=" + edge, null, o.toByteArray()), StandardCharsets.UTF_8));
        JSONArray all = j.optJSONArray("combinedPhrases"), parts = j.optJSONArray("phrases");
        String text = all == null || all.length() == 0 ? "" : all.getJSONObject(0).optString("text");
        String lang = parts == null || parts.length() == 0 ? "" : parts.getJSONObject(0).optString("locale");
        return new String[]{text, lang};
    }

    static String translate(Config c, String text, String from, String to) throws Exception {
        byte[] body = new JSONArray().put(new JSONObject().put("Text", text)).toString().getBytes(StandardCharsets.UTF_8);
        byte[] r = post(c, "https://api.cognitive.microsofttranslator.com/translate?api-version=3.0&from=" + from + "&to=" + to,
            "application/json; charset=UTF-8", null, body);
        return new JSONArray(new String(r, StandardCharsets.UTF_8)).getJSONObject(0)
            .getJSONArray("translations").getJSONObject(0).getString("text");
    }

    static byte[] speak(Config c, String text, String voice) throws Exception {
        String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        String ssml = "<speak version='1.0' xml:lang='" + voice.substring(0, 5) + "'><voice name='" + voice + "'>" + safe + "</voice></speak>";
        return post(c, "https://" + c.region + ".tts.speech.microsoft.com/cognitiveservices/v1", "application/ssml+xml",
            "audio-24khz-48kbitrate-mono-mp3", ssml.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] post(Config c, String url, String type, String output, byte[] body) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        try {
            h.setConnectTimeout(8000);
            h.setReadTimeout(30000);
            h.setDoOutput(true);
            h.setFixedLengthStreamingMode(body.length);
            h.setRequestProperty("Content-Type", type);
            h.setRequestProperty("Ocp-Apim-Subscription-Key", c.key);
            h.setRequestProperty("Ocp-Apim-Subscription-Region", c.region);
            h.setRequestProperty("User-Agent", "fanyi");
            if (output != null) h.setRequestProperty("X-Microsoft-OutputFormat", output);
            try (OutputStream o = h.getOutputStream()) { o.write(body); }
            int code = h.getResponseCode();
            if (code == 401 || code == 403) throw new IOException("云端密钥或区域不正确（" + code + "）");
            if (code == 429) throw new IOException("云端额度用完或请求太快（429）");
            if (code / 100 != 2) throw new IOException("云端服务出错（" + code + "）");
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
                return o.toByteArray();
            }
        } finally { h.disconnect(); }
    }

    private Azure() {}
}
