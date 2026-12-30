package com.fanyi.app;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** 国内版翻译：腾讯混元 Hy-MT3 1.8B，用 llama.cpp 在本机运行。模型首次使用时从魔搭下载，之后不联网。只在主线程调用。 */
final class Offline {
    interface Result { void on(String text, String problem); }

    private static final String URL = "https://modelscope.cn/models/Tencent-Hunyuan/Hy-MT3-1.8B-GGUF/resolve/master/Hy-MT3-1.8B-Q4_K_M.gguf";
    private static final String SHA = "bae6e591103654ff43ef0de7d1492f6e6df1f955505f6bb2cc52e86fc399a942";
    private static final long SIZE = 1348432160L, REST = 180_000;

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor(), net = Executors.newSingleThreadExecutor();
    private final Phrases phrases;
    private final File model;
    private final String key = UUID.randomUUID().toString();
    private String code = "en";
    private volatile Process server;
    private volatile int port;
    private volatile boolean downloading, closed;
    private final Runnable sleep = this::stopServer;

    Offline(Context c) {
        ctx = c.getApplicationContext();
        model = new File(ctx.getFilesDir(), "hy-mt3.gguf");
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("phrases.txt"), StandardCharsets.UTF_8))) {
            phrases = new Phrases(r.lines().collect(Collectors.toList()));
        } catch (IOException e) { throw new IllegalStateException(e); }
    }

    void use(String foreign, Consumer<String> notice) { code = foreign; wake(); }

    boolean knows(String text, boolean chinese) { return phrases.knows(text, chinese ? "zh" : code); }

    /** 还没下载翻译模型。 */
    boolean missing() { return !model.exists(); }

    /** 提前启动引擎，第一句就不用等。 */
    void wake() {
        main.removeCallbacks(sleep);
        if (!missing()) io.execute(() -> { try { ensure(); } catch (Exception e) { Log.w("fanyi", "engine", e); } });
    }

    /** 切到后台：过几分钟再放掉内存，马上回来就不用重新加载。 */
    void rest() { main.removeCallbacks(sleep); main.postDelayed(sleep, REST); }

    void translate(String text, boolean toChinese, Result r) {
        String from = toChinese ? code : "zh", hit = phrases.find(text, from, toChinese ? "zh" : code);
        if (hit != null) { r.on(hit, null); return; }
        if (missing()) { r.on(null, downloading ? "翻译模型还没下载完" : "还没有下载翻译模型，请到设置里下载"); return; }
        String to = toChinese ? "中文" : code.equals("ja") ? "日语" : code.equals("ko") ? "韩语" : code.equals("id") ? "印尼语" : "英语";
        io.execute(() -> {
            String out = null;
            for (int i = 0; i < 2 && out == null && !closed; i++) {
                try { out = ask(text, to); }
                catch (Exception e) { Log.w("fanyi", "translate", e); stopServer(); } // 引擎可能被系统回收，重启一次
            }
            String s = out;
            main.post(() -> r.on(s, s == null ? "翻译失败，请再说一遍" : null));
        });
    }

    private String ask(String text, String to) throws Exception {
        ensure();
        String prompt = "请将以下文本翻译为" + to + "。\n注意翻译的风格要严格符合【日常口语，自然简短】\n\n" + text;
        JSONObject q = new JSONObject().put("temperature", 0).put("max_tokens", 300)
            .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", prompt)));
        HttpURLConnection h = open("/v1/chat/completions", 60_000);
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/json");
        try (OutputStream o = h.getOutputStream()) { o.write(q.toString().getBytes(StandardCharsets.UTF_8)); }
        try (InputStream in = h.getInputStream(); BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String s = new JSONObject(r.lines().collect(Collectors.joining())).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content").trim();
            if (s.isEmpty()) throw new IOException("空结果");
            return s;
        } finally { h.disconnect(); }
    }

    private HttpURLConnection open(String path, int timeout) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL("http://127.0.0.1:" + port + path).openConnection();
        h.setConnectTimeout(2000);
        h.setReadTimeout(timeout);
        h.setRequestProperty("Authorization", "Bearer " + key);
        return h;
    }

    /** 确保引擎在运行。端口随机，还要密钥，别的 app 用不了。 */
    private void ensure() throws Exception {
        if (closed) throw new IOException("已关闭");
        if (server != null && server.isAlive()) return;
        try (ServerSocket s = new ServerSocket(0)) { port = s.getLocalPort(); }
        String dir = ctx.getApplicationInfo().nativeLibraryDir;
        ProcessBuilder b = new ProcessBuilder(dir + "/libtranslate-server.so", "-m", model.getPath(), "--host", "127.0.0.1", "--port", "" + port,
            "-c", "1024", "-np", "1", "-t", "" + Cpu.THREADS, "--api-key", key);
        b.environment().put("LD_LIBRARY_PATH", dir);
        b.directory(ctx.getCacheDir()).redirectErrorStream(true).redirectOutput(new File(ctx.getCacheDir(), "engine.log"));
        long t = System.currentTimeMillis();
        server = b.start();
        while (server != null && server.isAlive() && System.currentTimeMillis() - t < 180_000) {
            HttpURLConnection h = open("/health", 2000);
            try { if (h.getResponseCode() == 200) { Log.i("fanyi", "engine ready " + (System.currentTimeMillis() - t) + "ms"); return; } }
            catch (IOException ignored) { }
            finally { h.disconnect(); }
            Thread.sleep(150);
        }
        stopServer();
        throw new IOException("引擎启动失败");
    }

    private void stopServer() { Process p = server; server = null; if (p != null) p.destroy(); }

    /** 下载模型，断了可以接着下。notice 报告进度，done 在完成后调用。 */
    void download(Consumer<String> notice, Runnable done) {
        if (downloading) return;
        downloading = true;
        net.execute(() -> {
            String problem = null;
            File part = new File(model.getPath() + ".part");
            try {
                if (ctx.getFilesDir().getUsableSpace() < SIZE - part.length() + (200L << 20)) problem = "手机空间不够，需要空出 1.6 GB";
                else {
                    for (int tries = 0; part.length() < SIZE && !closed; ) {
                        long had = part.length();
                        try { fetch(part, notice); } catch (IOException e) { Log.w("fanyi", "download", e); }
                        tries = part.length() > had ? 0 : tries + 1; // 有进展就一直接着下
                        if (tries >= 5) throw new IOException("没有进展");
                        if (part.length() < SIZE) Thread.sleep(1500);
                    }
                    if (closed) return;
                    notice.accept("正在检查文件");
                    if (!SHA.equals(sha(part))) { part.delete(); problem = "下载的文件不完整，请重新下载"; }
                    else if (!part.renameTo(model)) problem = "翻译模型下载失败，请检查网络后再试";
                }
            } catch (Exception e) { problem = "翻译模型下载失败，请检查网络后再试"; }
            finally { downloading = false; }
            notice.accept(problem == null ? "翻译模型已就绪，可以说话了" : problem);
            if (problem == null) main.post(() -> { wake(); done.run(); });
        });
    }

    /** 用已经下载好的模型文件。先复制再校验，不影响下到一半的文件。 */
    void importFrom(Uri uri, Consumer<String> notice) {
        if (downloading) { notice.accept("翻译模型还没下载完"); return; }
        downloading = true;
        net.execute(() -> {
            String problem = "这不是需要的模型文件，请选 Hy-MT3-1.8B-Q4_K_M.gguf";
            File copy = new File(model.getPath() + ".import");
            try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
                if (ctx.getFilesDir().getUsableSpace() < SIZE + (200L << 20)) problem = "手机空间不够，需要空出 1.6 GB";
                else {
                    MessageDigest d = MessageDigest.getInstance("SHA-256");
                    long at = 0;
                    int shown = -1;
                    try (OutputStream o = new FileOutputStream(copy)) {
                        byte[] b = new byte[1 << 20];
                        for (int n; !closed && at <= SIZE && (n = in.read(b)) > 0; ) {
                            if (at == 0 && !(n > 3 && b[0] == 'G' && b[1] == 'G' && b[2] == 'U' && b[3] == 'F')) break; // 一眼就不是模型
                            o.write(b, 0, n);
                            d.update(b, 0, n);
                            at += n;
                            int p = (int) Math.min(100, at * 100 / SIZE);
                            if (p != shown) { shown = p; notice.accept("正在导入翻译模型（" + p + "%）"); }
                        }
                    }
                    if (at == SIZE && SHA.equals(hex(d)) && copy.renameTo(model)) {
                        problem = null;
                        new File(model.getPath() + ".part").delete();
                    }
                }
            } catch (Exception e) { Log.w("fanyi", "import", e); problem = "读取文件失败，请重新选择"; }
            finally { copy.delete(); downloading = false; }
            notice.accept(problem == null ? "翻译模型已就绪，可以说话了" : problem);
            if (problem == null) main.post(this::wake);
        });
    }

    private void fetch(File part, Consumer<String> notice) throws IOException {
        long at = part.length();
        HttpURLConnection h = (HttpURLConnection) new URL(URL).openConnection();
        h.setConnectTimeout(10_000);
        h.setReadTimeout(20_000);
        if (at > 0) h.setRequestProperty("Range", "bytes=" + at + "-");
        try (InputStream in = h.getInputStream(); RandomAccessFile o = new RandomAccessFile(part, "rw")) {
            if (at > 0 && h.getResponseCode() != 206) { at = 0; o.setLength(0); }
            o.seek(at);
            byte[] b = new byte[1 << 16];
            int shown = -1;
            for (int n; !closed && (n = in.read(b)) > 0; ) {
                o.write(b, 0, n);
                at += n;
                int p = (int) (at * 100 / SIZE);
                if (p != shown) { shown = p; notice.accept("正在下载翻译模型，只需一次（" + p + "%）"); }
            }
        } finally { h.disconnect(); }
    }

    private static String sha(File f) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[1 << 20];
            for (int n; (n = in.read(b)) > 0; ) d.update(b, 0, n);
        }
        return hex(d);
    }

    private static String hex(MessageDigest d) {
        StringBuilder s = new StringBuilder();
        for (byte x : d.digest()) s.append(String.format("%02x", x));
        return s.toString();
    }

    void close() { closed = true; main.removeCallbacksAndMessages(null); stopServer(); io.shutdownNow(); net.shutdownNow(); }
}
