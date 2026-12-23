#!/bin/bash
# Builds build/2pctStar.apk without Android Studio.
# Needs: JDK 17+, zipalign, apksigner, plus three files in $TOOLS:
#   aapt2        (from com.android.tools.build:aapt2 on maven.google.com)
#   r8.jar       (com.android.tools:r8 on maven.google.com)
#   android.jar  (org.robolectric:android-all 14 on Maven Central, or an SDK android.jar)
# Set KEYSTORE and KEYPASS to sign with your own key (alias "star").
set -euo pipefail
cd "$(dirname "$0")"
TOOLS=${TOOLS:?set TOOLS to the folder holding aapt2, r8.jar and android.jar}
: "${KEYSTORE:?}" "${KEYPASS:?}"
rm -rf build && mkdir -p build/gen build/classes build/dex
"$TOOLS/aapt2" compile --dir res -o build/res.zip
"$TOOLS/aapt2" link -o build/base.apk -I "$TOOLS/android.jar" --manifest AndroidManifest.xml -A assets --java build/gen build/res.zip
javac -nowarn -encoding UTF-8 --release 11 -classpath "$TOOLS/android.jar" -d build/classes $(find src build/gen -name '*.java')
java -cp "$TOOLS/r8.jar" com.android.tools.r8.D8 --release --min-api 26 --lib "$TOOLS/android.jar" --lib "$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -q ../base.apk classes*.dex)
zipalign -f -p 4 build/base.apk build/aligned.apk
apksigner sign --ks "$KEYSTORE" --ks-key-alias star --ks-pass env:KEYPASS --key-pass env:KEYPASS --out build/2pctStar.apk build/aligned.apk
apksigner verify build/2pctStar.apk
echo "Built build/2pctStar.apk"
