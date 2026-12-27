set -x
mkdir -p out; P=io.github.jkusa87art.wifiscanner
adb install android/app/build/outputs/apk/release/app-release.apk
shot() { sleep 2; adb exec-out screencap -p > out/$1.png; }
key() { for k in "$@"; do adb shell input keyevent $k; sleep 0.4; done; }
run() { adb shell am force-stop $P; adb shell wm size $1; adb shell wm density $2; sleep 5; adb shell am start -W -n $P/.MainActivity $3; sleep 5; }
adb logcat -c
adb shell settings put system accelerometer_rotation 0
run 1920x1080 320; shot tv-start
key 20; shot n1-skanuj
key 20; shot n2-dol
key 22; shot n3-lista
key 20 20; shot n4-trzecia
key 22; shot n5-prawo
key 19 19; shot n6-gora
key 21; shot n7-lewo
key 21 23; shot n8-lewo-ok
run 1920x1080 320; key 20 19; shot n9-kolo
key 23; shot n10-ustawienia
key 4; run 1920x1080 320; key 20 20 20 23; shot n11-szukaj
adb shell cmd locale set-app-locales $P --locales de
run 1920x1080 320; shot tv-niemiecki
adb shell cmd uimode night yes; run 1920x1080 320; key 20 20 22 20; shot tv-ciemny
run 1920x1080 320 "--ez demo false"; shot tv-brak-zgody
adb shell cmd uimode night no
run 1080x2340 420; shot tel-pion
adb shell input tap 800 690; shot tel-kanaly
run 2340x1080 420; shot tel-bok
run 1600x2560 320; shot tablet-pion
adb logcat -d -s AndroidRuntime:E | tail -40 | tee out/log.txt
