set -e
mkdir shots
adb install app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n uz.qoriqchi/.MainActivity
sleep 6; adb exec-out screencap -p > shots/1.png
read W H <<<"$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tr x ' ')"
adb shell input tap $((W/2)) $((H*30/100)); sleep 12; adb exec-out screencap -p > shots/2.png
for i in 1 2 3 4; do adb shell input tap $((W*(2*i+1)/10)) $((H*92/100)); sleep 3; adb exec-out screencap -p > shots/$((i+2)).png; done
adb logcat -d -b crash > shots/crash.txt
echo "=== CRASH ==="; cat shots/crash.txt; echo "=== END ==="
if grep -q uz.qoriqchi shots/crash.txt; then exit 1; fi
adb shell pidof uz.qoriqchi
