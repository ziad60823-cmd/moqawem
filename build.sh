#!/usr/bin/env bash
# بناء Anti-distraction 2.24-personal.38 من غير Android Studio.
# الأسرار والمعرّفات من متغيرات البيئة بس، ومش موجودة في الريبو:
#   JAVA_HOME              مسار JDK
#   ANDROID_SDK_ROOT       مسار Android SDK (فيه build-tools و platforms)
#   KEYSTORE_PATH          مسار مفتاح التوقيع (ما يترفعش على GitHub أبدًا)
#   KEYSTORE_PASS          كلمة سر مفتاح التوقيع
#   KEY_ALIAS              اسم المفتاح جوه الـkeystore
#   GOOGLE_WEB_CLIENT_ID   معرّف عميل جوجل (بيتحقن مكان الـplaceholder وقت البناء)
# البناء الكامل محتاج libs/ وmanual/ المحليين (مش في الريبو).
set -euo pipefail
: "${JAVA_HOME:?}" "${ANDROID_SDK_ROOT:?}" "${KEYSTORE_PATH:?}" "${KEYSTORE_PASS:?}" "${KEY_ALIAS:?}" "${GOOGLE_WEB_CLIENT_ID:?}"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$ANDROID_SDK_ROOT/build-tools/34.0.0"
AJ="$ANDROID_SDK_ROOT/platforms/android-34/android.jar"
B="$(cd "$(dirname "$0")" && pwd)"
W="$B/manual"
rm -rf "$W/compiled" "$W/gen" "$W/classes" "$W/out" "$W/src-injected" && mkdir -p "$W/compiled" "$W/gen" "$W/classes" "$W/out" "$W/src-injected"
# حقن Client ID في نسخة مؤقتة من السورس، الأصل في الريبو placeholder
cp -r "$B/src/." "$W/src-injected/"
sed -i "s|__GOOGLE_WEB_CLIENT_ID__|$GOOGLE_WEB_CLIENT_ID|g" "$W/src-injected/com/ziad/rakkezmaaya/MainActivity.java"
i=0
"$BT/aapt2" compile --dir "$B/res" -o "$W/compiled/app.zip"
while read -r d; do i=$((i+1)); "$BT/aapt2" compile --dir "$d" -o "$W/compiled/lib$i.zip" || echo "RES FAIL $d"; done < "$W/resdirs.txt"
PKGS=$(cat "$W/packages.txt")
"$BT/aapt2" link -o "$W/out/unsigned.apk" -I "$AJ" --manifest "$W/AndroidManifest.xml" -A "$B/assets" "$W"/compiled/*.zip --min-sdk-version 24 --target-sdk-version 34 --version-code 76 --version-name 2.24-personal.38 --extra-packages "$PKGS" --java "$W/gen" --auto-add-overlay
echo LINK_OK
CP="$AJ:$(paste -sd: "$W/jars.txt")"
javac -encoding UTF-8 -source 8 -target 8 -cp "$CP" -d "$W/classes" $(find "$W/src-injected" "$W/gen" -name '*.java') > "$W/javac.log" 2>&1; echo "javacexit:$?"; tail -3 "$W/javac.log"
echo JAVAC_OK
"$BT/d8" --min-api 24 --lib "$AJ" --output "$W/out" $(find "$W/classes" -name '*.class') $(cat "$W/jars.txt") > "$W/d8.log" 2>&1; echo "d8exit:$?"; grep -i '^error' "$W/d8.log" | head -5 || true
echo D8_OK
cd "$W/out" && zip -q unsigned.apk classes*.dex
"$BT/zipalign" -f -p 4 "$W/out/unsigned.apk" "$W/out/aligned.apk"
"$BT/zipalign" -c -p 4 "$W/out/aligned.apk" && echo ZIPALIGN_OK
"$BT/apksigner" sign --ks "$KEYSTORE_PATH" --ks-pass "pass:$KEYSTORE_PASS" --key-pass "pass:$KEYSTORE_PASS" --ks-key-alias "$KEY_ALIAS" --out "$W/out/moqawem-personal38.apk" "$W/out/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs "$W/out/moqawem-personal38.apk" | grep -E "Verified|SHA-256 digest|v2 scheme|v3 scheme"
ls -la "$W/out/moqawem-personal38.apk"
sha256sum "$W/out/moqawem-personal38.apk"
