package com.fanyi.app;

import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;

import java.util.HashMap;
import java.util.Map;

/** 界面文字：中文下面附小号英文。所有对照集中在这里。 */
final class Bi {
    private static final Map<String, String> EN = new HashMap<>();
    static {
        String[] t = {
            "英语", "English", "日语", "Japanese", "韩语", "Korean", "法语", "French", "德语", "German", "西班牙语", "Spanish",
            "葡萄牙语", "Portuguese", "意大利语", "Italian", "俄语", "Russian", "泰语", "Thai", "越南语", "Vietnamese", "印尼语", "Indonesian",
            "台湾腔", "Taiwanese", "普通话", "Mandarin", "粤语", "Cantonese", "北京话", "Beijing", "男声", "Male", "女声", "Female",
            "自动", "Auto", "设置", "Settings", "外语", "Foreign language", "中文", "Chinese", "保存", "Save", "取消", "Cancel",
            "按一下开始说话", "Tap to speak", "正在听，再按一下停止", "Listening, tap to stop", "正在翻译", "Translating",
            "正在朗读，读完继续听", "Speaking, will keep listening", "正在朗读", "Speaking",
            "设置按键启动", "Set up button launch", "下载离线语音包", "Download offline speech packs",
            "使用云端（微软 Azure）", "Use cloud (Microsoft Azure)", "Azure 密钥", "Key", "区域，例如 eastasia", "Region",
            "三星：系统“设置 → 高级功能 → 侧键”，双击选打开“翻译”。其他手机：设为默认数字助理，长按电源键启动。再按一次停止。",
            "Samsung: Settings → Advanced features → Side button, set double press to open this app. Other phones: set it as the default digital assistant and hold the power button. Press again to stop.",
            "开启后，录音和文字会发送到你的 Azure 账号处理，可能产生费用。", "Audio and text are sent to your Azure account and may incur charges.",
            "需要麦克风权限才能收音，请在系统设置里允许", "Microphone permission is needed. Allow it in system settings.",
            "密钥或区域没有填对，仍使用手机自带", "Key or region is invalid. Still using on-device services.",
            "一段时间没有听到说话，已停止", "No speech for a while, stopped",
            "手机没有语音识别服务。请安装 Google 应用，或在设置里开启云端", "No speech recognition service. Install the Google app, or turn on cloud in Settings.",
            "这台手机不能自动判断语言，已切换为手动", "Auto detection is not available, switched to manual",
            "这种语言不能自动判断，已切换为手动，请再按一次", "This language cannot be auto-detected, switched to manual. Tap again.",
            "手机的语音识别不支持这种语言，可在设置里改用云端", "This language is not supported on the phone. Try cloud in Settings.",
            "没有麦克风权限", "No microphone permission",
            "离线语音包已就绪，按一下开始", "Offline speech packs ready, tap to start",
            "请在弹窗里点下载（已经装好的会直接跳过）", "Tap Download in the pop-up (installed packs are skipped)",
            "语音识别包没有下载成功，请检查网络后再按一次", "Download failed. Check the network and tap again.",
            "缺少语音识别包，请在系统设置的“语音”里下载这种语言", "Speech pack missing. Download it in system voice settings.",
            "第一次使用要下载翻译模型，约 1.3 GB，建议连 Wi-Fi。下载后不联网也能翻译。常用句现在就能用。已经有模型文件的，点“选择文件”导入。", "The translation model (about 1.3 GB) is needed once. Wi-Fi recommended. Works offline afterwards. Common phrases already work. If you already have the model file, tap Choose file.",
            "选择文件", "Choose file", "正在导入翻译模型", "Importing translation model", "读取文件失败，请重新选择", "Cannot read the file, please choose again",
            "这不是需要的模型文件，请选 Hy-MT3-1.8B-Q4_K_M.gguf", "Wrong file. Choose Hy-MT3-1.8B-Q4_K_M.gguf", "手机没有文件选择器", "No file picker available",
            "下载翻译模型", "Download translation model", "以后再说", "Later", "开始下载", "Download",
            "正在下载翻译模型，只需一次", "Downloading translation model, only once", "正在检查文件", "Checking the file",
            "翻译模型已就绪，可以说话了", "Translation model ready, go ahead", "翻译模型还没下载完", "The translation model is still downloading",
            "还没有下载翻译模型，请到设置里下载", "Translation model missing. Download it in Settings.",
            "手机空间不够，需要空出 1.6 GB", "Not enough storage. Free up 1.6 GB.", "下载的文件不完整，请重新下载", "The download is damaged, please try again",
            "翻译模型下载失败，请检查网络后再试", "Download failed. Check the network and try again.",
            "更多语言", "More languages", "正在下载翻译包，只需一次", "Downloading translation pack, only once",
            "翻译包已就绪，可以说话了", "Translation pack ready, go ahead",
            "翻译包下载失败，首次使用请先联网", "Translation pack download failed. Connect to the internet for first use.",
            "翻译失败，请再说一遍", "Translation failed, please say it again",
            "连接失败，请检查网络和设置", "Connection failed. Check the network and settings.",
            "麦克风被占用", "Microphone is in use", "录音失败", "Recording failed",
            "朗读失败，请检查手机的文字转语音设置", "Speech failed. Check text-to-speech settings.",
            "手机没有可用的文字转语音引擎", "No text-to-speech engine available",
            "手机缺少这种语言的语音包，可在系统“文字转语音”里下载", "Voice missing. Download it in text-to-speech settings.",
            "朗读失败", "Speech failed", "播放失败", "Playback failed",
            "语音识别连接失败，请检查网络", "Speech recognition connection failed. Check the network.",
            "语音识别出错，请再试一次", "Speech recognition error, please try again",
            "云端密钥或区域不正确", "Cloud key or region is incorrect",
            "云端额度用完或请求太快", "Cloud quota used up or too many requests", "云端服务出错", "Cloud service error",
        };
        for (int i = 0; i < t.length; i += 2) EN.put(t[i], t[i + 1]);
    }

    /** 错误信息里的“（代码）”不参与查找。 */
    private static String plain(String zh) { return zh.replaceAll("（\\d+%?）", ""); }
    static String en(String zh) { return EN.get(plain(zh)); }
    static String id(String zh) { return BiId.MAP.get(plain(zh)); }

    /** 中文下面的说明：英文，印尼版再加一行印尼文。 */
    static String sub(String zh) { return join(en(zh), id(zh), "\n"); }
    static String join(String en, String id, String gap) { return Config.SHOW_ID && id != null ? en + gap + id : en; }

    static CharSequence of(String zh) { return of(zh, sub(zh), 0.72f); }

    static CharSequence of(String zh, String en, float size) {
        if (en == null || zh.isEmpty()) return zh;
        SpannableStringBuilder b = new SpannableStringBuilder(zh).append('\n').append(en);
        b.setSpan(new RelativeSizeSpan(size), zh.length() + 1, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return b;
    }

    static CharSequence[] all(String[] zh) {
        CharSequence[] r = new CharSequence[zh.length];
        for (int i = 0; i < r.length; i++) r[i] = of(zh[i]);
        return r;
    }

    private Bi() {}
}
