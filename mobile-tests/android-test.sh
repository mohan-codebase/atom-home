#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"; BT="$SDK/build-tools/35.0.0"
mkdir -p mobile-tests/build/classes mobile-tests/build/dex
"$BT/aapt2" link -I "$SDK/platforms/android-35/android.jar" --manifest mobile-tests/AndroidManifest.xml -o mobile-tests/build/test.apk
javac --release 8 -cp "$SDK/platforms/android-35/android.jar:Android/build/classes" -d mobile-tests/build/classes mobile-tests/*Checks.java
jar cf mobile-tests/build/test.jar -C mobile-tests/build/classes .
"$BT/d8" --lib "$SDK/platforms/android-35/android.jar" --classpath Android/build/classes.jar --min-api 26 --output mobile-tests/build/dex mobile-tests/build/test.jar
(cd mobile-tests/build/dex && zip -q -j ../test.apk classes*.dex)
"$BT/zipalign" -f 4 mobile-tests/build/test.apk mobile-tests/build/test-aligned.apk
"$BT/apksigner" sign --ks Android/.signing/debug.keystore --ks-pass pass:android --key-pass pass:android --out mobile-tests/build/test-signed.apk mobile-tests/build/test-aligned.apk
adb -s emulator-5554 install -r dist/Atom-Control-Android.apk
adb -s emulator-5554 install -r mobile-tests/build/test-signed.apk
adb -s emulator-5554 shell pm clear local.atomcontrol.mobile >/dev/null  # start from no saved fan report
CHECK_RUNNER="${1:-AndroidChecks}"
CHECK_OUTPUT=$(adb -s emulator-5554 shell am instrument -w "local.atomcontrol.tests/local.atomcontrol.mobile.$CHECK_RUNNER")
printf '%s\n' "$CHECK_OUTPUT"
[[ "$CHECK_OUTPUT" == *"PASS:"* && "$CHECK_OUTPUT" != *"FAIL:"* && "$CHECK_OUTPUT" != *"INSTRUMENTATION_FAILED"* && "$CHECK_OUTPUT" != *"Process crashed"* ]]
