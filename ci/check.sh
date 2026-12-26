#!/bin/bash
# Проверка на эмуляторе: нажимаем настоящие кнопки в шторке и сверяем громкость системы.
set -u
P=com.tablethelper.app
mkdir -p shots
exec > >(tee shots/log.txt) 2>&1
bad=0
ok(){ echo "OK   $1"; }
no(){ echo "FAIL $1"; bad=1; }
shot(){ adb exec-out screencap -p > "shots/$1.png"; }
vol(){ adb shell media volume --stream 3 --get | sed -n 's/.*volume is \([0-9]*\).*/\1/p' | tr -d '\r'; }
dump(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml > /tmp/u.xml; }
tap(){ dump; local xy; xy=$(python3 - "$1" <<'PY'
import sys,re,xml.etree.ElementTree as E
for n in E.parse('/tmp/u.xml').iter('node'):
    if n.get('resource-id')=='com.tablethelper.app:id/'+sys.argv[1]:
        a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds'))); print((a+c)//2,(b+d)//2); break
PY
); [ -n "$xy" ] && adb shell input tap $xy && sleep 2 || { no "нет кнопки $1 на экране"; return 1; }; }
seen(){ dump; grep -q "$1" /tmp/u.xml; }
want(){ local v; v=$(vol); [ "$v" = "$2" ] && ok "$1: уровень $v" || no "$1: уровень $v, ждали $2"; }

adb root; sleep 3; adb wait-for-device
adb shell "setprop persist.sys.locale ru-RU; stop; sleep 2; start"
sleep 15; until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done; sleep 15
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
adb shell settings put system screen_off_timeout 1800000
adb shell input keyevent 82
adb shell wm size; adb shell wm density
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 62
adb install -r out/tablet-helper.apk
adb shell am start -n $P/.MainActivity --ez huawei true; sleep 5; shot 01-first-start
adb shell dumpsys deviceidle whitelist +$P >/dev/null
adb shell input keyevent 3; adb shell am start -n $P/.MainActivity --ez huawei true; sleep 3; shot 02-huawei-step
tap status_done; shot 03-settings
adb shell input keyevent 3; sleep 2
adb shell cmd statusbar expand-notifications; sleep 3; shot 04-shade
M=$(adb shell media volume --stream 3 --get | sed -n 's/.*\.\.\([0-9]*\)\].*/\1/p' | tr -d '\r'); echo "max $M"
tap s7; want "деление 7" 11; shot 05-shade-70
tap up; want "плюс" 12
tap down; want "минус" 11
tap mute; want "без звука" 0; shot 06-shade-mute
tap mute; want "вернуть звук" 11
tap s10; want "деление 10" 15
tap s1; want "деление 1" 2
tap s4; want "деление 4" 6
seen "Громкость 40" && ok "подпись 40 %, шторка осталась открыта" || no "подпись 40 %"
adb shell media volume --stream 3 --set 12 >/dev/null; sleep 2
seen "Громкость 80" && ok "громкость изменена извне, панель обновилась" || no "панель не обновилась извне"
adb shell cmd statusbar collapse; sleep 1
adb shell dumpsys battery set level 21; sleep 2; seen "Осталось" && no "рано предупредило" || ok "21 %: молчит"
adb shell dumpsys battery set level 20; sleep 4; shot 07-alert-20
seen "Осталось 20" && ok "20 %: окно появилось" || no "20 %: окна нет"
tap ok; seen "Осталось" && no "окно не закрылось" || ok "окно закрылось"
adb shell dumpsys battery set level 19; sleep 2; seen "Осталось" && no "повтор на 19 %" || ok "19 %: молчит"
adb shell dumpsys battery set level 10; sleep 4; seen "Осталось 10" && ok "10 %: напомнило" || no "10 %: окна нет"
adb shell dumpsys battery set ac 1; sleep 3; seen "Осталось" && no "на зарядке окно висит" || ok "на зарядке окно закрылось само"
adb shell cmd statusbar expand-notifications; sleep 3; shot 08-shade-charging; adb shell cmd statusbar collapse
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 14; sleep 3; tap ok
echo "--- перезагрузка"
adb reboot; sleep 10; adb wait-for-device; until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done; sleep 30
adb shell input keyevent 82; sleep 2
adb shell dumpsys activity services $P | grep -q "isForeground=true" && ok "после перезагрузки служба работает сама" || no "после перезагрузки службы нет"
adb shell am start -n $P/.MainActivity; sleep 4; shot 09-after-reboot
seen "выключился при 14" && ok "запомнило заряд при выключении" || no "заряд при выключении не показан"
adb shell input keyevent 3; adb shell settings put system user_rotation 0; sleep 3
adb shell cmd statusbar expand-notifications; sleep 3; shot 10-shade-portrait; adb shell cmd statusbar collapse
adb shell settings put system user_rotation 1
adb shell wm density 240; sleep 6; adb shell cmd statusbar expand-notifications; sleep 3; shot 11-shade-density240
adb shell wm density reset
adb logcat -d | grep -E "FATAL EXCEPTION|TabletHelper" | head -20
[ $bad = 0 ] && echo "ИТОГ: всё прошло" || echo "ИТОГ: есть ошибки"
exit $bad
