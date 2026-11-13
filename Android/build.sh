#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
BT="$SDK/build-tools/35.0.0"
export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"
mkdir -p build/classes build/dex ../dist .signing
"$BT/aapt2" compile --dir res -o build/resources.zip
"$BT/aapt2" link -I "$SDK/platforms/android-35/android.jar" --manifest AndroidManifest.xml --java build/generated -o build/unsigned.apk build/resources.zip
javac --release 8 -classpath "$SDK/platforms/android-35/android.jar" -d build/classes src/local/atomcontrol/mobile/*.java build/generated/local/atomcontrol/mobile/R.java
jar cf build/classes.jar -C build/classes .
"$BT/d8" --lib "$SDK/platforms/android-35/android.jar" --min-api 26 --output build/dex build/classes.jar
(cd build/dex && zip -q -j ../unsigned.apk classes*.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
if [ ! -f .signing/debug.keystore ]; then
 keytool -genkeypair -keystore .signing/debug.keystore -storepass android -keypass android -alias androiddebugkey -dname "CN=Atom Control Development" -keyalg RSA -keysize 2048 -validity 10000 >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks .signing/debug.keystore --ks-pass pass:android --key-pass pass:android --out '../dist/Atom-Control-Android.apk' build/aligned.apk
"$BT/apksigner" verify '../dist/Atom-Control-Android.apk'
echo "Built dist/Atom-Control-Android.apk"
