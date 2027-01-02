mkdir -p shots; exec > >(tee shots/proba.txt) 2>&1; P=io.github.jkusa87art.wifiscanner
adb install -r -g android/app/build/outputs/apk/debug/app-debug.apk; adb shell am start -W -n $P/.MainActivity; sleep 6
kan() { adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb exec-out cat /sdcard/u.xml | grep -q 'GHz' ; } # wybór pasma widać tylko w zakładce kanałów
s() { adb exec-out screencap -p > shots/$1.png; }
s 1-start; kan && echo "stan na starcie: kanaly" || echo "stan na starcie: sieci"
adb shell input swipe 850 1200 250 1210 200; sleep 2; s 2-w-lewo; kan && echo "OK w lewo: kanaly" || echo "BLAD w lewo"
adb shell input swipe 250 1200 850 1210 200; sleep 2; s 3-w-prawo; kan && echo "BLAD w prawo" || echo "OK w prawo: sieci"
adb shell input swipe 540 1500 560 900 200; sleep 1; kan && echo "BLAD przewijanie zmienia zakladke" || echo "OK przewijanie nie zmienia"
adb shell pidof $P; adb logcat -d | grep -E 'FATAL|AndroidRuntime' | head
