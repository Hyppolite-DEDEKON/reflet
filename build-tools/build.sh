#!/bin/bash
# Construit l'APK avec les seuls paquets Ubuntu : aapt apksigner zipalign dalvik-exchange libandroid-23-java android-framework-res libasm-java
set -e; cd "$(dirname "$0")/.."; O=${1:-/tmp/reflet-build}; KEY=${2:?clé .jks}; rm -rf $O; mkdir -p $O/{gen,tools,stub,cls}
export JAVA_TOOL_OPTIONS=; S=app/src/main; A=/usr/lib/android-sdk/platforms/android-23/android.jar
javac -nowarn -cp /usr/share/java/asm.jar -d $O/tools build-tools/Augment.java
javac -nowarn -source 8 -target 8 -bootclasspath $A -d $O/stub $(find build-tools/stubs -name '*.java') 2>/dev/null
java -cp $O/tools:/usr/share/java/asm.jar Augment $A $O/android.jar
sed 's/<manifest /<manifest package="app.reflet.partage" /' $S/AndroidManifest.xml > $O/AndroidManifest.xml
aapt package -f -m -J $O/gen -M $O/AndroidManifest.xml -S $S/res -A $S/assets -I /usr/share/android-framework-res/framework-res.apk \
  --rename-manifest-package com.didavie.reflet --min-sdk-version 26 --target-sdk-version 36 --version-code 2 --version-name 0.2 -0 arsc -F $O/a.apk
javac -Xlint:-options -Xlint:deprecation -Xlint:-deprecation -source 8 -target 8 -encoding UTF-8 -bootclasspath $O/stub:$O/android.jar -d $O/cls $O/gen/app/reflet/partage/R.java $(find $S/java -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output=$O/classes.dex $O/cls
(cd $O && aapt add a.apk classes.dex >/dev/null && zipalign -f 4 a.apk b.apk)
apksigner sign --ks $KEY --ks-pass pass:android --out $O/Reflet.apk $O/b.apk && apksigner verify --verbose --min-sdk-version 26 $O/Reflet.apk | head -5; ls -l $O/Reflet.apk
