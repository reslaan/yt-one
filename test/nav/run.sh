#!/bin/bash
# Runs the navigation itself (Browser.java) against a stand-in for Android. Needs android-35.jar and asm (from any Gradle).
set -euo pipefail
cd "$(dirname "$0")/../.."
JAR=${ANDROID_JAR:-/home/claude/dl/android-35.jar} ASM=${ASM_JAR:-/opt/gradle-8.14.9/lib/asm-9.8.jar} O=build/nav S=src/com/reslan/ytone
rm -rf $O && mkdir -p $O/tool $O/fake
javac -nowarn -cp "$ASM" -d $O/tool test/nav/tool/Hollow.java test/nav/run/All.java
java -cp "$O/tool:$ASM" Hollow "$JAR" $O/android.jar
javac -nowarn -Xlint:none -XDignore.symbol.file -cp $O/android.jar -d $O/fake $(find test/nav/fake -name '*.java') test/nav/run/NavTest.java $S/{Check,Browser,Tab,PageView,PageBridge,FrontList,Queue,Watched,Settings,Links}.java $S/filter/*.java
java -cp $O/tool All $O/fake $O/android.jar
