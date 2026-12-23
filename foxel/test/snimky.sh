#!/bin/bash
# Nainstaluje launcher do emulátoru skládacího telefonu a vyfotí ho v různých polohách.
APK=$(find apk -name '*.apk' | head -1); O=snimky; mkdir -p $O
P=cz.foxel.pixel; HOME_ACT=$P/app.lawnchair.LawnchairLauncher
snap() { sleep 4; adb exec-out screencap -p 2>/dev/null | python3 -c "import sys;d=sys.stdin.buffer.read();sys.stdout.buffer.write(d[max(d.find(b'\\x89PNG'),0):])" > $O/$1.png; echo "== $1" >> $O/rozmery.txt; adb shell wm size >> $O/rozmery.txt; adb shell wm density >> $O/rozmery.txt; adb shell dumpsys activity activities | grep -m1 'topResumedActivity' >> $O/rozmery.txt; }
adb wait-for-device; adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
tah() { # tah prstem po krocích, pomalý emulátor tak nepřeskočí konec: x odkud kam
  adb shell "input motionevent DOWN $1 $2; for i in 1 2 3 4 5 6 7 8; do input motionevent MOVE $1 \$(( $2 + ($3 - $2) * i / 8 )); done; input motionevent UP $1 $3"
}
# předloha: skutečný Pixel Launcher z emulátoru ve stejných rozměrech
adb shell settings put system screen_off_timeout 1800000; adb shell settings put system accelerometer_rotation 0
adb shell input keyevent WAKEUP; adb shell wm dismiss-keyguard; adb emu unfold >/dev/null 2>&1; sleep 3
for s in 1968x2184:vyska 2184x1968:sirka 1080x2520:vnejsi; do
  adb shell wm size ${s%%:*}; adb shell wm density 420; sleep 7; adb shell input keyevent HOME; snap pixel-${s##*:}
  adb shell dumpsys activity com.google.android.apps.nexuslauncher > $O/pixel-${s##*:}.txt 2>&1
  tah 540 1900 90; snap pixel-${s##*:}-aplikace; adb shell input keyevent HOME; sleep 2
done
adb shell wm size reset; adb shell wm density reset; sleep 4
adb shell cmd location set-location-enabled true; adb emu geo fix 13.97 49.96 >/dev/null 2>&1
adb install -r -g "$APK" 2>&1 | tee $O/instalace.txt
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put system screen_off_timeout 1800000
adb shell cmd locale set-app-locales $P --user 0 --locales cs-CZ
adb shell appwidget grantbind --package $P --user 0
adb shell dumpsys appwidget | grep -i 'smartspace' | head -5 > $O/widget.txt
adb shell cmd package set-home-activity $HOME_ACT
adb shell cmd role add-role-holder android.app.role.HOME $P 0
adb logcat -c
adb shell input keyevent WAKEUP; adb shell wm dismiss-keyguard; adb shell input keyevent HOME; sleep 12
adb shell settings put system accelerometer_rotation 0
# rozložený, rozměry vnitřního displeje Foldu 7
adb emu unfold >/dev/null 2>&1; sleep 3
adb shell wm size 1968x2184; adb shell wm density 420; sleep 6; adb shell input keyevent HOME
snap 1-vnitrni-vyska
adb shell wm size 2184x1968; sleep 6; adb shell input keyevent HOME
snap 2-vnitrni-sirka
tah 1092 1490 60; snap 3-vnitrni-aplikace
adb shell input keyevent HOME; sleep 2
adb shell dumpsys activity $HOME_ACT > $O/launcher-vnitrni.txt 2>&1
# vnější displej
adb shell wm size 1080x2520; adb shell wm density 420; sleep 8; adb shell input keyevent HOME
snap 4-vnejsi
tah 540 1900 90; snap 5-vnejsi-aplikace
adb shell input tap 540 330; sleep 2; adb shell input text "nas"; snap 6-hledani
adb shell input keyevent HOME; sleep 2; adb shell input keyevent HOME
# bez rozmazání, které je v emulátoru bez grafické karty velmi pomalé
adb shell settings put global disable_window_blurs 1; sleep 2
tah 540 1900 90; snap 5b-aplikace-bez-rozmazani; adb shell dumpsys activity $HOME_ACT | grep -m3 -E "mState:|topOpenView|mResumed" > $O/stav.txt
adb shell input tap 540 330; sleep 2; adb shell input text "nas"; snap 6b-hledani
adb shell input keyevent HOME; sleep 2; adb shell input keyevent HOME; sleep 1
tah 540 1900 90; snap 5c-aplikace-pomalu; adb shell input keyevent HOME; sleep 2
adb shell wm size 2184x1968; sleep 8; tah 1092 1490 60; snap 3b-vnitrni-aplikace; adb shell input keyevent HOME; adb shell wm size 1968x2184; sleep 8; tah 984 1700 60; snap 3c-vnitrni-vyska-aplikace; adb shell input keyevent HOME; adb shell wm size 1080x2520; sleep 8
adb shell cmd uimode night yes; sleep 8; snap 12-tmavy; tah 540 1900 90; snap 13-tmavy-aplikace; adb shell input tap 540 330; sleep 2; adb shell input text "nas"; snap 14-tmavy-hledani; adb shell input keyevent HOME; adb shell cmd uimode night no; sleep 6
adb logcat -d -s FoxelTah:D > $O/tah.txt
adb shell am start -n $P/app.lawnchair.ui.preferences.PreferenceActivity; snap 7-nastaveni
adb shell input swipe 540 1900 540 500 300; snap 8-nastaveni-dole
adb shell input keyevent HOME; sleep 2
adb shell dumpsys activity $HOME_ACT > $O/launcher-vnejsi.txt 2>&1
C=$(adb shell pm path com.android.chrome | head -1 | sed 's/package://' | tr -d '\r'); adb pull "$C" /tmp/chrome.apk >/dev/null 2>&1
A=$(ls $ANDROID_HOME/build-tools/*/aapt2 | tail -1); $A dump badging /tmp/chrome.apk 2>/dev/null | grep -E "^application|launchable" > $O/chrome.txt; $A dump xmltree /tmp/chrome.apk --file AndroidManifest.xml 2>/dev/null | grep -iE "icon" | head -20 >> $O/chrome.txt
adb logcat -d -s RoundIcons:D > $O/ikony.txt
# počasí: co se stáhlo, klepnutí na něj a žádost o polohu při prvním spuštění
adb logcat -d -s FoxelPocasi:I > $O/pocasi.txt; adb shell run-as $P cat shared_prefs/foxel_weather.xml >> $O/pocasi.txt 2>&1 || adb shell cat /data/data/$P/shared_prefs/foxel_weather.xml >> $O/pocasi.txt 2>&1
adb shell input keyevent HOME; sleep 2; snap 15-pocasi
# mikrofon a Lens v doku i v seznamu aplikací
kam() { sleep 5; echo "$1: $(adb shell dumpsys activity activities | grep -m1 topResumedActivity)" >> $O/ikonky.txt; adb exec-out screencap -p 2>/dev/null | python3 -c "import sys;d=sys.stdin.buffer.read();sys.stdout.buffer.write(d[max(d.find(b'\\x89PNG'),0):])" > $O/17-$1.png; adb shell input keyevent HOME; sleep 2; adb shell input keyevent HOME; sleep 2; }
adb shell input tap 775 2327; kam dok-mikrofon
adb shell input tap 907 2327; kam dok-lens
tah 540 1900 90; sleep 3; adb shell input tap 785 320; kam seznam-mikrofon
tah 540 1900 90; sleep 3; adb shell input tap 912 320; kam seznam-lens
adb logcat -d -s GoogleSearchBar FoxelLens >> $O/ikonky.txt
# totéž s vypnutým widgetem, nakreslený pruh a křížek na smazání textu
tah 540 1900 90; sleep 3; adb shell input tap 400 320; sleep 3; adb shell input text "nas"; sleep 10; snap 18-text
adb shell input tap 912 320; sleep 4; snap 18-smazano; adb shell input keyevent HOME; sleep 1; adb shell input keyevent HOME
adb shell appwidget revokebind --package $P --user 0; adb shell pm clear $P; adb shell cmd role add-role-holder android.app.role.HOME $P 0; sleep 2; adb shell input keyevent HOME; sleep 12; snap 16-zadost
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -oE 'text="[^"]+"' | head -20 >> $O/widget.txt
adb shell input keyevent BACK; sleep 2
# skutečné zavření a otevření
adb shell wm size reset; adb shell wm density reset; sleep 4; adb shell input keyevent HOME; sleep 3
snap 9-otevreny; adb emu fold; sleep 4; snap 10-zavreny
adb shell dumpsys activity activities | grep -i 'foxel' | head -20 > $O/po-zavreni.txt
adb emu unfold; sleep 4; snap 11-znovu-otevreny
adb shell run-as $P cat shared_prefs/foxel_fold_log.xml > $O/zaznam-pantu.txt 2>&1 || adb shell cat /data/data/$P/shared_prefs/foxel_fold_log.xml > $O/zaznam-pantu.txt 2>&1
adb logcat -d -b crash > $O/pady.txt
adb logcat -d | grep -iE "foxel|lawnchair|AndroidRuntime" | tail -400 > $O/log.txt
exit 0
