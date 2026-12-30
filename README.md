# 翻译

按一下，说一句，手机马上读出译文；再按一下停止。自动判断说的是中文还是外语，界面只有一页。

<img src="docs/screenshot.png" width="270" alt="界面截图">

## 下载：选哪个版本

| 版本 | 适合谁 | 语言 | 安装包 |
|---|---|---|---|
| **安卓国内版** | 在中国大陆用，或手机没有谷歌服务 | 普通话 ↔ 英语，另有日语、韩语 | [fanyi-cn-1.11.apk](https://github.com/yaozongg/fanyi/releases/download/v1.11/fanyi-cn-1.11.apk)（338 MB） |
| **安卓国内印尼版** | 同上，要说印尼语 | 普通话 ↔ 英语、印尼语；界面带印尼文 | [fanyi-cn-indo-1.11.apk](https://github.com/yaozongg/fanyi/releases/download/v1.11/fanyi-cn-indo-1.11.apk)（641 MB） |
| **安卓通用版** | 手机有谷歌服务，能连谷歌 | 普通话 ↔ 英语、印尼语，另有 10 种外语按需下载 | [fanyi-1.8.apk](https://github.com/yaozongg/fanyi/releases/download/v1.11/fanyi-1.8.apk)（34 MB） |
| **安卓印尼版** | 手机有谷歌服务，主要说印尼语 | 中文（台湾腔、普通话、粤语、北京话）↔ 印尼语、英语，另有 10 种外语按需下载；界面带印尼文 | [fanyi-indo-1.8.apk](https://github.com/yaozongg/fanyi/releases/download/v1.11/fanyi-indo-1.8.apk)（34 MB） |
| **iPhone 版** | iOS 16 以上 | 普通话 ↔ 英语 | [fanyi-iphone-1.5.ipa](https://github.com/yaozongg/fanyi/releases/download/v1.11/fanyi-iphone-1.5.ipa)（12 MB） |

四个安卓版可以同时安装，互不影响。

## 各版本用什么引擎

| | 国内版 / 国内印尼版 | 通用版 / 印尼版 | iPhone 版 |
|---|---|---|---|
| 听懂说话 | SenseVoice，手机上运行；印尼语用 Whisper small | 谷歌语音服务 | 苹果语音识别 |
| 翻译 | 腾讯混元 Hy-MT3 1.8B，手机上运行 | 谷歌 ML Kit 离线翻译 | 谷歌 ML Kit 离线翻译 |
| 朗读 | 手机自带引擎，没有就用自带人声；国内印尼版的英语和印尼语总用自带人声 | 谷歌人声 | 苹果人声 |
| 需要谷歌 | **不需要** | 需要 | 首次下载翻译包时需要 |
| 首次下载 | 1.3 GB（魔搭 ModelScope） | 每种语言约 30 MB，外加离线语音包 | 约 30 MB |

另外内置 112 组中、英、印尼语常用句，说中了直接用校对过的口语译文，见 [shared/phrases.txt](shared/phrases.txt)，可以自己往里加。

## 安装和第一次使用

### 安卓国内版、国内印尼版
1. 要求：安卓 10 以上、64 位。国内版要空闲空间 2 GB 以上，建议内存 8 GB 以上；国内印尼版要 3 GB 以上，建议内存 12 GB。
2. 下载安装包并点开；系统提示“不允许安装未知应用”时，按提示允许。
3. 打开后点“开始下载”，连着 Wi-Fi 等模型下完（1.35 GB）。中途断网或退出，下次会接着下。
   已经有模型文件的，点“选择文件”导入，不用再下。文件可以从[魔搭](https://modelscope.cn/models/Tencent-Hunyuan/Hy-MT3-1.8B-GGUF/files)下载，或由别人传来，名字是 `Hy-MT3-1.8B-Q4_K_M.gguf`。
4. 之后完全不联网也能用，录音和文字都留在手机上。

### 安卓通用版、印尼版
1. 要求：安卓 10 以上；自动判断语言需要安卓 13 以上和谷歌语音服务，否则改为手动选方向。
2. 第一次打开时联网，允许使用麦克风。
3. 想断网用，先到“设置 → 下载离线语音包”装好，再中外文各说一句。日语和粤语只能联网识别。

### iPhone 版
用巨魔（TrollStore）安装；没有巨魔时用 Sideloadly 重签（免费账号 7 天要重装）。

## 国内版有多快
在三星 Galaxy Z Flip7（内存 12 GB）上实测国内印尼版，从判断你说完，到开始读出译文：

| 说的话 | 等待 |
|---|---|
| 常用句 | 约 0.8 秒 |
| 普通句子 | 约 1.5 秒 |
| 二十多字的长句 | 约 3 秒 |
| 对方说印尼语 | 约 2 秒 |

判断你是否说完另需约 1 秒。选印尼语时，刚打开 app 的几秒内识别印尼语会慢一些。

## 按键启动
- **三星**：设置 → 高级功能 → 侧键 → 双击 → 打开应用。
- **其他安卓**：app 里“设置 → 设置按键启动”，设为默认数字助理后长按电源键；或把“翻译”加到下拉快捷开关。
- **iPhone**：轻点背面。步骤在 app 的“设置”里，快捷指令打开的地址是 `fanyi://toggle`。

## 隐私
- 国内版和国内印尼版只在下载模型时联网。
- 通用版、印尼版：没装离线语音包时，录音会交给谷歌识别；有网时译文会交给谷歌合成更自然的人声。
- iPhone 版：苹果不支持离线识别时，录音会交给苹果识别。
- 各版本都可以在设置里改用自己的微软 Azure 账号，默认关闭。这条线路还没有实测。

## 已知不足
- 国内版、国内印尼版：速度取决于手机，只在一台高端机上测过；偶尔会漏译或译得不够准；中文男声是女声降调；国内印尼版说印尼语比说中文多等一会儿，因为要多识别一遍。
- 通用版、印尼版：常用句以外的长句靠 ML Kit，译文偏生硬，偶尔会错。
- iPhone 版：只在 Mac 上跑通过流程，还没有在真 iPhone 上测过。

## 编译
```bash
# 安卓：需要 JDK 17、Gradle 9、Android SDK 36
gradle :app:assembleStdRelease :app:assembleIndoRelease   # 通用版、印尼版
app/cn-fetch.sh && gradle :app:assembleCnRelease :app:assembleCnidRelease   # 国内版、国内印尼版，先下载引擎和模型
# iPhone：需要 Xcode
ios/deps.sh && ios/build.sh
```

| 目录 | 内容 |
|---|---|
| `app/src/main` | 安卓各版本共用的界面和流程 |
| `app/src/google` | 通用版、印尼版的识别、翻译、朗读 |
| `app/src/cn` | 国内版、国内印尼版的识别、翻译、朗读 |
| `ios` | iPhone 版 |
| `shared/phrases.txt` | 常用句对照 |

## 用到的开源项目
- [Hy-MT3](https://modelscope.cn/models/Tencent-Hunyuan/Hy-MT3-1.8B-GGUF)（腾讯混元，Apache 2.0），由 [llama.cpp](https://github.com/ggml-org/llama.cpp)（MIT）运行
- [SenseVoiceSmall](https://github.com/FunAudioLLM/SenseVoice)（阿里巴巴通义实验室 FunAudioLLM，FunASR 模型许可协议），由 [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx)（Apache 2.0）运行
- [Whisper small](https://github.com/openai/whisper)（OpenAI，MIT），识别印尼语
- 自带人声：Matcha-TTS 中英模型（sherpa-onnx 发布）、[Piper](https://huggingface.co/rhasspy/piper-voices) 的 LJSpeech 女声和 John 男声（公有领域）、[Supertonic 3](https://huggingface.co/Supertone/supertonic-3)（英语和印尼语，OpenRAIL-M，使用时须遵守其用途限制）；英文发音规则来自 [eSpeak NG](https://github.com/espeak-ng/espeak-ng)（GPL 3.0）
- 谷歌 [ML Kit](https://developers.google.com/ml-kit/language/translation)
