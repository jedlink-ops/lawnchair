#!/bin/bash
# Zkouška CleanOS v emulátoru: spojení, skutečné příkazy, párování a snímky.
O=snimky; mkdir -p $O; exec > >(tee $O/prubeh.txt) 2>&1; adb() { timeout ${T:-60} "$(type -P adb)" "$@"; }; set -x; P=cz.foxel.cleanos
APP=$(find apk -name '*debug.apk' ! -name '*androidTest*' | head -1); TEST=$(find apk -name '*androidTest*.apk' | head -1)
say() { echo "== $*" | tee -a $O/vysledek.txt; }
snap() { sleep ${2:-3}; adb exec-out screencap -p > $O/$1.png; }
texts() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml; }
tap() { # klepne na prvek podle textu
  python3 - "$1" <<'P'
import re,subprocess,sys
subprocess.run(['timeout','40','adb','shell','uiautomator','dump','/sdcard/u.xml'],capture_output=True)
x=subprocess.run(['timeout','40','adb','exec-out','cat','/sdcard/u.xml'],capture_output=True,text=True).stdout
for n in re.findall(r'<node[^>]*>',x):
    t=re.search(r' text="([^"]*)"',n); d=re.search(r'content-desc="([^"]*)"',n); b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
    if b and any(m and re.fullmatch(sys.argv[1],m[1]) for m in(t,d)):
        a=list(map(int,b.groups())); subprocess.run(['timeout','40','adb','shell','input','tap',str((a[0]+a[2])//2),str((a[1]+a[3])//2)]); print('klepnuto',sys.argv[1]); sys.exit(0)
print('nenalezeno',sys.argv[1]); sys.exit(1)
P
}
T=300 adb wait-for-device
adb install -r -g "$APP" && adb install -r -g "$TEST" || exit 1
for f in $(find stubs -name '*.apk' 2>/dev/null); do adb install -r "$f" >/dev/null 2>&1 || say "náhražka $f nejde"; done
adb shell settings put system screen_off_timeout 1800000
adb shell input keyevent WAKEUP; adb shell wm dismiss-keyguard
adb shell wm size 1080x2520; adb shell wm density 420; sleep 5
say "Systém: $(adb shell getprop ro.build.version.release) sdk $(adb shell getprop ro.build.version.sdk), port $(adb shell getprop service.adb.tcp.port), secure $(adb shell getprop ro.adb.secure)"
# bez spojení
# první spuštění: hned musí být vidět návod, nikdy ne věčné hledání
adb shell settings put global development_settings_enabled 0; adb shell svc wifi disable; sleep 3
adb shell am start -W -n $P/.MainActivity >/dev/null; snap 01-krok1 5; texts | grep -q "Zapni možnosti" && say "krok 1 v pořádku" || say "CHYBA krok 1"
adb shell settings put global development_settings_enabled 1; adb shell input keyevent HOME; sleep 2; adb shell am start -W -n $P/.MainActivity >/dev/null; snap 01-krok2 4
adb shell svc wifi enable; sleep 12; adb shell input keyevent HOME; sleep 2; adb shell am start -W -n $P/.MainActivity >/dev/null; snap 01-krok3 4
tap "Už mám spárováno, připojit"; sleep 30; snap 01-nenalezeno 1; texts | grep -q "Nepodařilo se připojit" && say "nenalezené spojení v pořádku" || say "CHYBA nenalezené spojení"
adb shell cmd uimode night yes; adb shell wm size 2184x1968; sleep 6; snap 01-tmavy; adb shell cmd uimode night no; adb shell wm size 1080x2520; sleep 5
adb logcat -c
# spojení a povolení klíče
adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity --ei port 5555 >/dev/null; sleep 5
tap "Always allow.*" || true; tap "Allow|Allow debugging" || true; sleep 4
adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity --ei port 5555 >/dev/null; snap 02-prehled 12
for i in 1:uklid 2:vymena 3:pixel 4:nastroje; do adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity --ei port 5555 --ei tab ${i%%:*} >/dev/null; snap 03-${i##*:} 11; done
adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity --ei port 5555 --ei tab 1 >/dev/null; sleep 10; tap "Rozbalit"; snap 04-uklid-rozbaleny
tap "Odebrat [0-9]+"; snap 05-potvrzeni; tap "Odebrat"; sleep 25; snap 06-vysledek
adb shell pm list packages --user 0 | grep -E 'samsung|sec\.|facebook' > $O/zbylo.txt
# rozložený displej
adb shell wm size 2184x1968; sleep 6; adb shell cmd uimode night yes
for i in 0:prehled 1:uklid 2:vymena 3:pixel; do adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity --ei port 5555 --ei tab ${i%%:*} >/dev/null; snap 07-rozlozeny-${i##*:} 11; done
adb shell cmd uimode night no; adb shell wm size reset; adb shell wm density reset
# skutečné příkazy
adb shell am force-stop $P
T=400 adb shell am instrument -w -e port 5555 -e notClass "$P.PhoneTest#f_parovani" $P.test/androidx.test.runner.AndroidJUnitRunner 2>&1 | tee $O/testy.txt | tail -60
# bezdrátové párování kódem
adb shell am force-stop $P; adb shell settings put global development_settings_enabled 1; adb shell svc wifi enable; sleep 4
adb shell settings put global adb_wifi_enabled 1; sleep 4; tap "Always allow.*"; tap "Allow" ; sleep 3
adb shell am start -a android.settings.ADB_WIFI_SETTINGS >/dev/null 2>&1 || true
adb shell am start -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS --es ":settings:fragment_args_key" toggle_adb_wireless >/dev/null; sleep 5
snap 08-ladeni 1; tap "Wireless debugging"; sleep 4; snap 09-bezdratove 1; tap "Pair device with pairing code"; sleep 5; snap 10-kod 1
X=$(texts); CODE=$(echo "$X" | grep -oE 'text="[0-9]{6}"' | head -1 | tr -dc 0-9); PP=$(echo "$X" | grep -oE 'text="[0-9.]+:[0-9]+"' | tail -1 | sed 's/.*://' | tr -dc 0-9); TLS=$(adb shell getprop service.adb.tls.port | tr -dc 0-9)
say "Párovací kód ${#CODE} číslic, port $PP, připojovací port $TLS"
if [ -n "$CODE" ] && [ -n "$PP" ]; then
  T=400 adb shell am instrument -w -e code "$CODE" -e pairPort "$PP" -e tlsPort "${TLS:-0}" -e class "$P.PhoneTest#f_parovani" $P.test/androidx.test.runner.AndroidJUnitRunner 2>&1 | tee $O/parovani.txt | tail -20
fi
adb logcat -d -s CleanTest:I > $O/zapis.txt; adb logcat -d -b crash > $O/pady.txt; adb logcat -d | grep -E 'CleanOS|CleanTest|AdbConnection|adbd|TestRunner|FATAL' | tail -400 > $O/log.txt

