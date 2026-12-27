#!/usr/bin/env bash
# بناء «قاوم التشتت» من غير Android Studio.
# المتغيرات المطلوبة من البيئة:
#   JAVA_HOME           مسار JDK
#   ANDROID_SDK_ROOT    مسار Android SDK (فيه build-tools و platforms)
#   KEYSTORE_PATH       مسار مفتاح التوقيع (ما يترفعش على GitHub أبدًا)
#   KEYSTORE_PASS       كلمة سر مفتاح التوقيع
#   KEY_ALIAS           اسم المفتاح جوه الـkeystore
set -euo pipefail
B="$(cd "$(dirname "$0")" && pwd)"
BT="$ANDROID_SDK_ROOT/build-tools/34.0.0"
AJ="$ANDROID_SDK_ROOT/platforms/android-34/android.jar"
export PATH="$JAVA_HOME/bin:$PATH"
rm -rf "$B/classes" "$B/compiled" "$B/out" && mkdir -p "$B/classes" "$B/compiled" "$B/out"
javac -encoding UTF-8 -source 8 -target 8 -cp "$AJ" -d "$B/classes" $(find "$B/src" -name '*.java')
"$BT/d8" --lib "$AJ" --output "$B/out" $(find "$B/classes" -name '*.class')
"$BT/aapt2" compile --dir "$B/res" -o "$B/compiled/res.zip"
"$BT/aapt2" link -o "$B/out/unsigned.apk" -I "$AJ" --manifest "$B/AndroidManifest.xml" -A "$B/assets" "$B/compiled/res.zip" --min-sdk-version 24 --target-sdk-version 34
cd "$B/out" && zip -q unsigned.apk classes.dex
"$BT/zipalign" -f -p 4 "$B/out/unsigned.apk" "$B/out/aligned.apk"
"$BT/apksigner" sign --ks "$KEYSTORE_PATH" --ks-pass "pass:$KEYSTORE_PASS" --key-pass "pass:$KEYSTORE_PASS" --ks-key-alias "$KEY_ALIAS" --out "$B/out/qawem-eltashattot.apk" "$B/out/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs "$B/out/qawem-eltashattot.apk" | grep -E "Verified|SHA-256 digest|v2 scheme|v3 scheme"
ls -la "$B/out/qawem-eltashattot.apk"
