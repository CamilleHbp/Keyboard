#!/bin/sh
# On the Pixel 1080x2424 emulator, download the pack in settings and focus a draft on French + English (QWERTY).
set -eu
serial=${1:-emulator-5554}
case "$serial" in emulator-*) ;; *) echo 'An emulator serial is required' >&2; exit 2 ;; esac
expected_code=${2:-}
case "$expected_code" in *[!0-9]*) echo 'Expected a numeric Gboard version code' >&2; exit 2 ;; esac
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-"$HOME/Library/Android/sdk"}}
platform="$sdk/platforms/android-35/android.jar"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
source_dir=$(dirname "$0")/glide-test
javac --release 8 -cp "$platform" -d "$tmp" "$source_dir/GoogleGlideSmoke.java"
"$sdk/build-tools/35.0.0/d8" --lib "$platform" --output "$tmp/glide-test.jar" "$tmp/GoogleGlideSmoke.class"
adb -s "$serial" push "$tmp/glide-test.jar" /data/local/tmp/glide-test.jar
for word in swipe bonjour; do
    adb -s "$serial" shell CLASSPATH=/data/local/tmp/glide-test.jar app_process /data/local/tmp GoogleGlideSmoke "$word"
    sleep 1
done
adb -s "$serial" exec-out uiautomator dump /dev/tty > "$tmp/ui"
python3 - "$tmp/ui" <<'PY'
from pathlib import Path
import sys
import xml.etree.ElementTree as ET
raw = Path(sys.argv[1]).read_text()
tree = ET.fromstring(raw[raw.index("<?xml"):raw.index("</hierarchy>") + len("</hierarchy>")])
edit = next(n for n in tree.iter("node") if n.get("class") == "android.widget.EditText" and n.get("focused") == "true")
result = edit.get("text", "").strip().casefold()
if result != "swipe bonjour":
    raise ValueError(f"Expected English 'swipe' followed by French 'bonjour', received {result!r}")
print("English: swipe. French: bonjour.")
PY
pid=$(adb -s "$serial" shell pidof helium314.keyboard | tr -d '\r')
adb -s "$serial" logcat --pid="$pid" -d -s nativeloader GoogleGlide > "$tmp/loader.txt"
grep -E "glide-${expected_code:-[0-9.]+}/libintegrated_shared_object[.]so.*: ok" "$tmp/loader.txt"
if grep -Eq 'Could not (complete the gesture|load the decoder)' "$tmp/loader.txt"; then
    grep 'GoogleGlide' "$tmp/loader.txt" | head -35 >&2
    exit 1
fi
echo 'PASS: Google glide typed English and French in one draft.'
