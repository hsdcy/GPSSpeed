#!/bin/bash
set -e

# 按实际环境覆盖以下变量：
#   ANDROID_SDK_ROOT=/path/to/android-sdk
#   JAVA_HOME=/path/to/jdk17
#   GPSSPEED_KEYSTORE=/path/to/your.jks
#   GPSSPEED_KS_PASS=your-keystore-password
ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_SDK_ROOT:-$HOME/android-sdk}"
JAVA_HOME="${JAVA_HOME:-$HOME/jdk17}"
BT="$SDK/build-tools/36.0.0"
PLAT="$SDK/platforms/android-36/android.jar"
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"

cd "$ROOT"
rm -rf build && mkdir -p build/gen build/classes build/dex

# 版本号唯一来源：app/build.gradle（避免脚本内写死后"关于详情"版本对不上）
VC=$(sed -n 's/.*versionCode[[:space:]]*\([0-9][0-9]*\).*/\1/p' app/build.gradle | head -1)
VN=$(sed -n 's/.*versionName[[:space:]]*"\([^"]*\)".*/\1/p' app/build.gradle | head -1)
[ -n "$VC" ] && [ -n "$VN" ] || { echo "cannot read versionCode/versionName from app/build.gradle"; exit 1; }
echo "version: $VN ($VC)"

$BT/aapt2 compile --dir app/src/main/res -o build/res.zip
# aapt2 直编需要 manifest 内含 package 属性；Android Studio/Gradle 使用 namespace
sed 's|<manifest xmlns:android="http://schemas.android.com/apk/res/android">|<manifest xmlns:android="http://schemas.android.com/apk/res/android"\n    package="io.github.hsdcy.gpsspeed">|' \
  app/src/main/AndroidManifest.xml > build/AndroidManifest-link.xml
$BT/aapt2 link -o build/base.apk -I "$PLAT" \
  --manifest build/AndroidManifest-link.xml --java build/gen \
  -A app/src/main/assets --min-sdk-version 23 --target-sdk-version 36 \
  --version-code "$VC" --version-name "$VN" build/res.zip

find app/src/main/java build/gen -name '*.java' > build/sources.txt
javac --release 8 -encoding UTF-8 -cp "$PLAT" -d build/classes @build/sources.txt

find build/classes -name '*.class' > build/classes.txt
$BT/d8 --release --min-api 23 --lib "$PLAT" --output build/dex @build/classes.txt
cp build/base.apk build/unsigned.apk
(cd build && zip -q -j unsigned.apk dex/classes.dex)
$BT/zipalign -f -p 4 build/unsigned.apk build/aligned.apk

KS="${GPSSPEED_KEYSTORE:-$ROOT/keystore/gpsspeed.jks}"
KS_PASS="${GPSSPEED_KS_PASS:-gpsspeed123}"
if [ ! -f "$KS" ]; then
  mkdir -p "$(dirname "$KS")"
  keytool -genkeypair -keystore "$KS" -alias gpsspeed -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -dname "CN=GPSSpeed, O=GPSSpeed, C=CN" -noprompt
fi
$BT/apksigner sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --min-sdk-version 23 --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$ROOT/build/GPS测速-Android.apk" build/aligned.apk
$BT/apksigner verify --verbose "$ROOT/build/GPS测速-Android.apk" | head -7
ls -l "$ROOT/build/GPS测速-Android.apk"