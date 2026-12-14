#!/bin/bash
# Manual build pipeline: aapt2 + javac + d8 + zipalign + apksigner. No Gradle.
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME}"; : "${KEYSTORE_PASSWORD:?Set KEYSTORE_PASSWORD in your environment or CI secrets}"; KEY_ALIAS=${KEY_ALIAS:-maplink}; KEYSTORE_PATH=${KEYSTORE_PATH:-keystore.jks}
BT=$ANDROID_HOME/build-tools/36.0.0
AJAR=$ANDROID_HOME/platforms/android-34/android.jar
MODE=${1:-test}
mkdir -p build/gen build/classes build/dex
rm -rf build/gen/* build/classes/* build/dex/*
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/base.apk -I "$AJAR" --manifest AndroidManifest.xml \
  --java build/gen --min-sdk-version 29 --target-sdk-version 34 \
  --version-code 3 --version-name 1.2 build/res.zip
find src build/gen -name '*.java' > build/sources.txt
javac -source 17 -target 17 -cp "$AJAR" -d build/classes @build/sources.txt
$BT/d8 --lib "$AJAR" --min-api 29 --output build/dex $(find build/classes -name '*.class')
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
$BT/zipalign -f 4 build/unsigned.apk build/aligned.apk
if [ ! -f "$KEYSTORE_PATH" ]; then
  keytool -genkeypair -keystore "$KEYSTORE_PATH" -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass "$KEYSTORE_PASSWORD" -keypass "$KEYSTORE_PASSWORD" \
    -dname "CN=Map Link, O=Morton, C=VN" >/dev/null 2>&1
fi
OUT=MapLink-test.apk
[ "$MODE" = release ] && OUT=MapLink-release.apk
$BT/apksigner sign --ks "$KEYSTORE_PATH" --ks-pass "pass:$KEYSTORE_PASSWORD" --key-pass "pass:$KEYSTORE_PASSWORD" \
  --out "$OUT" build/aligned.apk
$BT/apksigner verify --print-certs "$OUT" | head -3
ls -la "$OUT"
sha256sum "$OUT"
