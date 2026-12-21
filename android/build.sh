#!/usr/bin/env bash
# Membangun APK Monitoring Pekerjaan tanpa Gradle (aapt2 + javac + d8 + apksigner).
# Kebutuhan: JDK 17+, ANDROID_HOME berisi platforms;android-35 dan build-tools;35.0.0.
# Tanda tangan: KEYSTORE, KS_PASS, KEY_ALIAS (wajib sama untuk setiap pembaruan).
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?set ANDROID_HOME}" "${KEYSTORE:?set KEYSTORE}" "${KS_PASS:?set KS_PASS}"
KEY_ALIAS="${KEY_ALIAS:-monitoring}"
BT="$ANDROID_HOME/build-tools/35.0.0"; PLATFORM="$ANDROID_HOME/platforms/android-35/android.jar"
OUT=build; rm -rf "$OUT"; mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes" "$OUT/dex"
"$BT/aapt2" compile --dir src/main/res -o "$OUT/res/res.zip"
"$BT/aapt2" link -I "$PLATFORM" --manifest src/main/AndroidManifest.xml -o "$OUT/base.apk" \
  --java "$OUT/gen" --min-sdk-version 24 --target-sdk-version 35 --auto-add-overlay "$OUT/res/res.zip"
javac -source 17 -target 17 -nowarn -classpath "$PLATFORM" -d "$OUT/classes" \
  $(find src/main/java "$OUT/gen" -name '*.java')
"$BT/d8" --min-api 24 --lib "$PLATFORM" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cp "$OUT/base.apk" "$OUT/unaligned.apk"
(cd "$OUT/dex" && zip -q -j ../unaligned.apk classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/unaligned.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --ks-key-alias "$KEY_ALIAS" \
  --out "$OUT/MonitoringPekerjaan.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --print-certs "$OUT/MonitoringPekerjaan.apk" | head -3
echo "APK: $(pwd)/$OUT/MonitoringPekerjaan.apk"
