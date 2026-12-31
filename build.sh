#!/bin/bash
# Builds build/dera.apk. Needs: aapt, dalvik-exchange, zipalign, apksigner (apt), JDK, android-35.jar and android-34.jar.
set -euo pipefail
cd "$(dirname "$0")"
JAR=${ANDROID_JAR:-/home/claude/dl/android-35.jar}
# or, from Maven Central, org.robolectric:android-all for 15 and 14: the code comes out the same
# this aapt is too old to read the resources of android-35.jar
RES_JAR=${ANDROID_RES_JAR:-/home/claude/dl/android-34.jar}
rm -rf build/apk build/gen build/obj && mkdir -p build/gen build/obj build/apk build/t
javac -nowarn -d build/t src/com/reslan/ytone/filter/*.java src/com/reslan/ytone/Links.java src/com/reslan/ytone/IconLinks.java tools/*.java test/*.java
java -cp build/t CompileLists assets/filters.bin lists/{easylist,easyprivacy,Liste_AR,easylist-cookies,filters,quick-fixes}.txt
java -cp build/t EngineTest assets/filters.bin | tail -1
java -cp build/t com.reslan.ytone.LinksTest
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$RES_JAR"
javac -nowarn -Xlint:-options --release 8 -cp "$JAR" -d build/obj $(find src vendor/onnxruntime build/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=30 --output=build/apk/classes.dex build/obj
aapt package -f -M AndroidManifest.xml -S res -A assets -I "$RES_JAR" -F build/unsigned.apk
(cd build/apk && aapt add ../unsigned.apk classes.dex > /dev/null)
zipalign -f -p 4 build/unsigned.apk build/aligned.apk
# signing.properties: ks=, alias=, pass= . Losing the key means installed copies can't be updated.
prop() { grep -E "^$1=" signing.properties | cut -d= -f2-; }
export KS_PASS=$(prop pass)
apksigner sign --ks "$(prop ks)" --ks-key-alias "$(prop alias)" --ks-pass env:KS_PASS --key-pass env:KS_PASS --out build/dera.apk build/aligned.apk
apksigner verify --print-certs build/dera.apk | head -2
ls -la build/dera.apk
