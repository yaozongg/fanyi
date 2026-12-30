#!/bin/zsh
# 下载国内版用的开源引擎和模型（识别、朗读、翻译引擎）→ app/src/{cn,cnstd,cnid}/assets、app/src/cn/jniLibs、app/libs。只需运行一次。
# 翻译模型 1.3 GB 不进安装包，由 app 首次使用时从魔搭下载。需要 llvm-strip（brew install llvm）。
set -e
cd "$(dirname "$0")"; T=$(mktemp -d); A=src/cn/assets; E=src/cnstd/assets; N=src/cnid/assets; L=src/cn/jniLibs/arm64-v8a; mkdir -p $A $E $N $L libs
R=https://github.com/k2-fsa/sherpa-onnx/releases/download
get() { curl -sSfL --retry 4 -o $T/$1 "$2"; [[ $1 == *.tbz ]] && tar xjf $T/$1 -C $T && rm $T/$1; return 0; }
get a.tbz $R/asr-models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2 &
get m.tbz $R/tts-models/matcha-icefall-zh-en.tar.bz2 &
get vocos.onnx $R/vocoder-models/vocos-16khz-univ.onnx &
# 只用公有领域的人声，可以随安装包公开分发
for v in ljspeech-high john-medium; do get $v.tbz $R/tts-models/vits-piper-en_US-$v-int8.tar.bz2 & done
# sherpa-onnx 2.0 起去掉了英文发音规则，先不升级
get sherpa.aar $R/v1.13.8/sherpa-onnx-static-link-onnxruntime-1.13.8.aar &
get llama.tgz https://github.com/ggml-org/llama.cpp/releases/download/b13833/llama-b13833-bin-android-arm64.tar.gz &
# 国内印尼版：Whisper small 听印尼语，Supertonic 3 读英语和印尼语
W=https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main
get we.onnx $W/small-encoder.int8.onnx &
get wd.onnx $W/small-decoder.int8.onnx &
get wt.txt $W/small-tokens.txt &
get st.tbz $R/tts-models/sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2 &
wait
mv $T/we.onnx $N/w-encoder.onnx; mv $T/wd.onnx $N/w-decoder.onnx; mv $T/wt.txt $N/w-tokens.txt
D=$T/sherpa-onnx-supertonic-3-tts-int8-2026-05-11; for f in duration_predictor text_encoder vector_estimator vocoder; do cp $D/$f.int8.onnx $N/st-$f.onnx; done
cp $D/tts.json $N/st-tts.json; cp $D/unicode_indexer.bin $N/st-indexer.bin; cp $D/voice.bin $N/st-voice.bin
D=$T/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17; cp $D/model.int8.onnx $A/asr.onnx; cp $D/tokens.txt $A/asr-tokens.txt
D=$T/matcha-icefall-zh-en; cp $D/model-steps-3.onnx $A/zh.onnx; cp $D/tokens.txt $A/zh-tokens.txt; cp $D/lexicon.txt $A/zh-lexicon.txt; cp $D/{date,number,phone}-zh.fst $A/; cp $T/vocos.onnx $A/vocos.onnx
for v in ljspeech-high:female john-medium:male; do D=$T/vits-piper-en_US-${v%:*}-int8; cp $D/*.onnx $E/en-${v#*:}.onnx; cp $D/tokens.txt $E/en-${v#*:}-tokens.txt; done
(cd $D && zip -qr - espeak-ng-data) > $A/espeak.zip
unzip -qo $T/sherpa.aar classes.jar 'jni/arm64-v8a/*' -d $T/aar; cp $T/aar/classes.jar libs/sherpa-onnx.jar; cp $T/aar/jni/arm64-v8a/*.so $L/
tar xzf $T/llama.tgz -C $T; ST=$(ls /opt/homebrew/opt/llvm*/bin/llvm-strip /opt/homebrew/Cellar/llvm*/*/bin/llvm-strip 2>/dev/null | head -1)
for f in $T/llama-*/{libllama-common,libllama-server-impl,libllama,libmtmd,libggml,libggml-base}.so $T/llama-*/libggml-cpu-android_armv*.so; do $ST --strip-unneeded -o $L/$(basename $f) $f; done
$ST --strip-unneeded -o $L/libtranslate-server.so $T/llama-*/llama-server   # 可执行文件，要叫 lib*.so 才会被安装出来
rm -rf $T; du -sh $A $L
