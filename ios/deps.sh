#!/bin/zsh
# 下载并编译离线翻译引擎（ML Kit Translate）和它的依赖 → vendor/。只需运行一次。
set -e
cd "$(dirname "$0")"
export DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer
V=$PWD/vendor; mkdir -p $V/src $V/obj; cd $V/src
get() { # 名称 网址
    [[ -f $1/.ok ]] && return
    mkdir -p $1; curl -sSfL --retry 4 --retry-all-errors --connect-timeout 15 -o $1.tgz "$2"
    tar -xzf $1.tgz -C $1 ${3:+--strip-components=1}; rm $1.tgz; touch $1/.ok
}
G=https://codeload.github.com
get MLKitTranslate https://dl.google.com/dl/cpdc/2beeb631ff9efd40/MLKitTranslate-8.0.0.tar.gz &
get MLKitNaturalLanguage https://dl.google.com/dl/cpdc/16c4bb76b6337f56/MLKitNaturalLanguage-10.0.0.tar.gz &
get MLKitCommon https://dl.google.com/dl/cpdc/00f258dabdb58dfa/MLKitCommon-14.0.0.tar.gz &
get gdt $G/google/GoogleDataTransport/tar.gz/refs/tags/CocoaPods-10.1.0 1 &
get gul $G/google/GoogleUtilities/tar.gz/refs/tags/CocoaPods-8.1.0 1 &
get gtmsf $G/google/gtm-session-fetcher/tar.gz/refs/tags/v3.5.0 1 &
get gtm $G/google/google-toolbox-for-mac/tar.gz/refs/tags/v4.2.1 1 &
get nanopb $G/nanopb/nanopb/tar.gz/refs/tags/0.3.9.10 1 &
get promises $G/google/promises/tar.gz/refs/tags/2.4.0 1 &
get zip $G/ZipArchive/ZipArchive/tar.gz/refs/tags/2.6.0 1 &
wait
for d in MLKitTranslate MLKitNaturalLanguage MLKitCommon gdt gul gtmsf gtm nanopb promises zip; do [[ -f $d/.ok ]] || { echo "没有下载成功：$d，请再运行一次"; exit 1; }; done

SDK=$(xcrun --sdk iphoneos --show-sdk-path)
mkdir -p inc/nanopb inc/GoogleUtilities; cp nanopb/pb*.h inc/nanopb/
find gul/GoogleUtilities -name '*.h' -path '*Public*' -exec cp {} inc/GoogleUtilities/ \;
CC=(xcrun -sdk iphoneos clang -target arm64-apple-ios16.0 -isysroot $SDK -Os -w)
OBJC=($CC -fobjc-arc -fmodules -Iinc -Iinc/nanopb -Igdt -Igul -Igul/GoogleUtilities/Environment/Public -Ipromises/Sources/FBLPromises/include
    -Igtmsf/Sources/Core/Public -Igtmsf/Sources/Core -Igtm -Igtm/Foundation
    -Izip/SSZipArchive -Izip/SSZipArchive/include -Izip/SSZipArchive/minizip
    -DPB_FIELD_32BIT=1 -DPB_NO_PACKED_STRUCTS=1 -DPB_ENABLE_MALLOC=1 -DGDTCOR_VERSION=10.1.0
    -DHAVE_ARC4RANDOM_BUF -DHAVE_INTTYPES_H -DHAVE_PKCRYPT -DHAVE_STDINT_H -DHAVE_WZAES -DHAVE_ZLIB -DZLIB_COMPAT)
rm -f $V/obj/*(N) $V/libdeps.a
FILES=(gdt/GoogleDataTransport/GDTC*Library/**/*.[mc] gul/GoogleUtilities/{Environment,Logger,UserDefaults}/**/*.m gul/third_party/IsAppEncrypted/**/*.m(N)
    gtmsf/Sources/Core/*.m gtm/Foundation/{GTMLogger,GTMStringEncoding,GTMNSData+zlib}.m nanopb/pb_{common,encode,decode}.c
    promises/Sources/FBLPromises/*.m zip/SSZipArchive/*.m zip/SSZipArchive/minizip/*.c)
one() { # gtm 用的是手动内存管理
    "${OBJC[@]}" $([[ $1 == *.c || $1 == gtm/* ]] && echo -- -fno-objc-arc | cut -c4-) -c $1 -o $V/obj/${${1//\//_}%.*}.o || { echo "编译失败 $1"; touch $V/obj/FAILED; } }
i=0; for f in $FILES; do one $f & (( ++i % 6 == 0 )) && wait; done; wait
[[ -e $V/obj/FAILED ]] && exit 1
xcrun libtool -static -o $V/libdeps.a $V/obj/*.o 2>/dev/null
echo "OK $(ls $V/obj | wc -l) 个文件 → vendor/libdeps.a"
