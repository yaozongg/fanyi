# 翻译

| 版本 | 语言 | 安装包 |
|---|---|---|
| 安卓通用版 | 标准普通话 ↔ 英语、印尼语，另有 10 种外语按需下载 | [fanyi-1.8.apk](https://github.com/yaozongg/fanyi/releases/download/v1.8/fanyi-1.8.apk) |
| 安卓印尼版 | 中文（台湾腔、普通话、粤语、北京话）↔ 印尼语、英语，另有 10 种外语按需下载 | [fanyi-indo-1.8.apk](https://github.com/yaozongg/fanyi/releases/download/v1.8/fanyi-indo-1.8.apk) |
| iPhone 版 | 标准普通话 ↔ 英语 | [fanyi-iphone-1.5.ipa](https://github.com/yaozongg/fanyi/releases/download/v1.8/fanyi-iphone-1.5.ipa) |

常用句的准确译文在 `shared/phrases.txt`，三个版本共用，可以直接往里加。

## iPhone
iOS 16 以上。用巨魔（TrollStore）安装；没有巨魔时用 Sideloadly 重签。源码在 `ios/`。
- **轻点背面启动**：app 里“设置”有步骤，快捷指令打开的地址是 `fanyi://toggle`。
- 识别和朗读用苹果自带服务，翻译用 ML Kit，第一次使用要联网下载翻译包。
- 编译：装好 Xcode，运行一次 `ios/deps.sh`，再运行 `ios/build.sh`。

## 安卓
安卓 10 以上。打开就收音，再打开一次（或点圆钮）停止。外语和中文互译并朗读。

## 按键启动
- **长按电源键**：app 里“设置 → 设置按键启动”，把“默认数字助理”选成“翻译”。会取代原来的 Gemini / Google 助理。
- **三星**：系统设置 → 高级功能 → 侧键 → 双击 → 打开应用 → 翻译。
- **下拉快捷开关**：编辑快捷开关，把“翻译”拖进去。

## 两条线路
- **手机自带（默认）**：Google 语音识别 + ML Kit 离线翻译 + Google 文字转语音。免费，不用密钥。
  没装离线语音包时，录音会交给 Google 在线识别；粤语（印尼版）和日语只能在线识别。
  出国前在“设置 → 下载离线语音包”装好，并先联网各译一句，之后断网也能用。
- 有网时朗读用 Google 的联网人声（译文会发给 Google 合成），更自然；没网或网慢时用离线人声。
- 自动判断语言需要安卓 13 以上和 Google 语音服务，否则改为手动选方向。
- **云端（可选）**：在设置里填自己的 Azure AI 服务密钥和区域。

## 编译
```bash
. ./env.sh && gradle :app:assembleRelease   # std 与 indo（印尼版）两个安装包
```
