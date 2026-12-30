#!/bin/zsh
# 编译 iPhone 版并打包成 ipa（给巨魔 TrollStore 安装；Sideloadly、AltStore 会自己重签）
# 用法：./deps.sh 运行过一次后，./build.sh → ../翻译-iPhone.ipa；TESTS=1 ./build.sh 只编译测试版
set -e
cd "$(dirname "$0")"
export DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer
SDK=$(xcrun --sdk iphoneos --show-sdk-path); T=arm64-apple-ios16.0; V=vendor/src
B=build${TESTS:+-tests}; APP=$B/Payload/Fanyi.app
rm -rf $B; mkdir -p $APP
FW=(MLKitTranslate MLKitNaturalLanguage MLKitCommon)
F=(); for f in $FW; do F+=(-F $V/$f/Frameworks -Xcc -F$V/$f/Frameworks); done
xcrun -sdk iphoneos swiftc -target $T -sdk $SDK -O -swift-version 5 -parse-as-library ${TESTS:+-DTESTS} $F Sources/*.swift vendor/libdeps.a \
    -framework MLKitTranslate -framework MLKitNaturalLanguage -framework MLKitCommon \
    -framework Security -framework SystemConfiguration -framework CoreTelephony -framework LocalAuthentication \
    -lc++ -lz -lsqlite3 -liconv -Xlinker -ObjC -Xlinker -dead_strip -o $APP/Fanyi
[[ -n $TESTS ]] || xcrun -sdk iphoneos strip -x $APP/Fanyi
cp -R $V/MLKitTranslate/Frameworks/MLKitTranslate.framework/MLKitTranslate_resource.bundle $APP/
cp ../shared/phrases.txt $APP/

ICON=icon.png
sips -z 120 120 $ICON --out $APP/AppIcon60x60@2x.png >/dev/null
sips -z 180 180 $ICON --out $APP/AppIcon60x60@3x.png >/dev/null
python3 -I - $APP <<'P'
import plistlib, sys
plistlib.dump({
    "CFBundleDevelopmentRegion": "zh_CN", "CFBundleInfoDictionaryVersion": "6.0", "CFBundlePackageType": "APPL",
    "CFBundleIdentifier": "com.fanyi.app", "CFBundleName": "翻译", "CFBundleDisplayName": "翻译", "CFBundleExecutable": "Fanyi",
    "CFBundleShortVersionString": "1.5", "CFBundleVersion": "6", "MinimumOSVersion": "16.0",
    "CFBundleSupportedPlatforms": ["iPhoneOS"], "UIDeviceFamily": [1], "DTPlatformName": "iphoneos", "LSRequiresIPhoneOS": True,
    "UIRequiredDeviceCapabilities": ["arm64"], "UILaunchScreen": {}, "UISupportedInterfaceOrientations": ["UIInterfaceOrientationPortrait"],
    "UIApplicationSceneManifest": {"UIApplicationSupportsMultipleScenes": False},
    "CFBundleIcons": {"CFBundlePrimaryIcon": {"CFBundleIconFiles": ["AppIcon60x60"]}},
    "CFBundleURLTypes": [{"CFBundleURLName": "com.fanyi.app", "CFBundleURLSchemes": ["fanyi"]}],
    "NSMicrophoneUsageDescription": "用来听你说的话并翻译。Used to hear and translate your speech.",
    "NSSpeechRecognitionUsageDescription": "用来把说的话转成文字。Used to turn speech into text.",
}, open(sys.argv[1] + "/Info.plist", "wb"), fmt=plistlib.FMT_BINARY)
P
codesign -f -s - $APP 2>/dev/null
[[ -n $TESTS ]] && { echo "测试版 → ios/$APP"; exit; }
(cd $B && zip -qry ../../翻译-iPhone.ipa.new Payload) && mv ../翻译-iPhone.ipa.new.zip ../翻译-iPhone.ipa 2>/dev/null || mv ../翻译-iPhone.ipa.new ../翻译-iPhone.ipa
echo "OK → 翻译-iPhone.ipa ($(du -h ../翻译-iPhone.ipa | cut -f1))"
