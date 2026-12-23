#!/bin/bash
# Prázdné aplikace se jmény Samsungu, aby bylo v emulátoru co uklízet.
set -e; SDK=$ANDROID_HOME; BT=$(ls -d $SDK/build-tools/* | sort -V | tail -1); JAR=$(ls -d $SDK/platforms/android-*/android.jar | sort -V | tail -1); mkdir -p stubs/tmp
[ -f stubs/k.jks ] || keytool -genkeypair -keystore stubs/k.jks -storepass android -alias a -keyalg RSA -validity 3000 -dname CN=stub 2>/dev/null
for p in com.samsung.android.bixby.agent com.samsung.android.bixby.wakeup com.samsung.android.rubin.app com.samsung.android.app.spage com.samsung.sree com.facebook.services com.facebook.system com.samsung.android.arzone com.samsung.android.app.tips com.samsung.android.game.gamehome com.samsung.android.voc com.sec.android.app.kidshome com.sec.android.app.sbrowser com.samsung.android.calendar com.sec.android.app.popupcalculator com.sec.android.app.clockpackage com.samsung.android.dialer com.samsung.android.messaging com.sec.android.gallery3d com.sec.android.app.myfiles com.samsung.android.scloud; do
  echo "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"$p\"><uses-sdk android:minSdkVersion=\"30\" android:targetSdkVersion=\"35\"/><application android:hasCode=\"false\" android:label=\"x\"/></manifest>" > stubs/tmp/AndroidManifest.xml
  $BT/aapt2 link --manifest stubs/tmp/AndroidManifest.xml -I $JAR -o stubs/tmp/u.apk
  $BT/zipalign -f 4 stubs/tmp/u.apk stubs/tmp/a.apk
  $BT/apksigner sign --ks stubs/k.jks --ks-pass pass:android --out stubs/$p.apk stubs/tmp/a.apk
done
rm -rf stubs/tmp; ls stubs | wc -l
