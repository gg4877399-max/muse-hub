#!/usr/bin/env bash
# بناء Muse Hub من المصدر.
# بدك: JDK + Android SDK (build-tools 35.0.0 + platforms/android-34)
#   export JAVA_HOME=/path/to/jdk
#   export ANDROID_SDK=/path/to/android-sdk
# الناتج: dist/MuseHub.apk
set -euo pipefail
cd "$(dirname "$0")"
: "${JAVA_HOME:?حط JAVA_HOME على مجلد JDK}"
: "${ANDROID_SDK:?حط ANDROID_SDK على مجلد Android SDK}"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$ANDROID_SDK/build-tools/35.0.0"
ANDROID_JAR="$ANDROID_SDK/platforms/android-34/android.jar"
OUT="dist"
mkdir -p build/compiled build/classes build/dex build/libs build/gen "$OUT"
rm -rf build/libs/wg && mkdir -p build/libs/wg
unzip -o -q libs/tunnel-1.0.20250531.aar -d build/libs/wg
WG_JAR="build/libs/wg/classes.jar"
"$BT/aapt2" compile --dir res -o build/compiled/res.zip
"$BT/aapt2" link -o build/unsigned.apk --java build/gen -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml -A assets build/compiled/res.zip
find src build/gen -name '*.java' > build/sources.txt
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 \
  -cp "$ANDROID_JAR:$WG_JAR:libs/annotation-jvm-1.8.1.jar:libs/jspecify-1.0.0.jar" \
  -d build/classes @build/sources.txt
"$BT/d8" --min-api 24 --lib "$ANDROID_JAR" \
  --classpath libs/annotation-jvm-1.8.1.jar --classpath libs/jspecify-1.0.0.jar \
  --output build/dex $(find build/classes -name '*.class') "$WG_JAR"
cd build/dex && zip -q ../unsigned.apk classes.dex && cd ../..
rm -rf build/native && mkdir -p build/native/lib
cp -r build/libs/wg/jni/* build/native/lib/
cd build/native && zip -q -r ../unsigned.apk lib && cd ../..
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
# مفتاح توقيع محلي بينعمل عندك أول مرة — ما بيننشر أبداً، واحفظه
# حتى تقدر تحدّث فوق نسختك. النسخة الرسمية موقعة بمفتاح تاني.
if [ ! -f release.keystore ]; then
  PW="$(head -c 24 /dev/urandom | base64 | tr -d '/+=' | head -c 28)"
  printf 'storePassword=%s\nkeyPassword=%s\nkeyAlias=khder-public\n' "$PW" "$PW" > keystore.properties
  chmod 600 keystore.properties
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore release.keystore \
    -storepass "$PW" -keypass "$PW" -alias khder-public \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Khder Office Public,O=Khder,C=XX" >/dev/null 2>&1
  chmod 600 release.keystore
fi
PW="$(sed -n 's/^storePassword=//p' keystore.properties)"
"$BT/apksigner" sign --ks release.keystore --ks-pass "pass:$PW" --key-pass "pass:$PW" \
  --out "$OUT/MuseHub.apk" build/aligned.apk
echo "Built: $OUT/MuseHub.apk"
ls -lh "$OUT/MuseHub.apk"
sha256sum "$OUT/MuseHub.apk"
