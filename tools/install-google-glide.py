#!/usr/bin/env python3
"""Install the latest Keyboard release on one phone."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import tempfile
from urllib.request import urlopen

SITE = "https://download.camille.studio"


def fetch_keyboard(destination):
    with urlopen(SITE + "/api/v1/hellboard.json", timeout=30) as response:
        catalogue = json.load(response)
    latest = catalogue["latestByPlatform"]["android"]
    release = next(r for r in catalogue["releases"] if r["id"] == latest)
    if int(latest.rsplit("-", 1)[1]) < 4218:
        raise ValueError(f"Published Keyboard {latest} predates the app-pinned Google glide pack")
    asset = next(a for a in release["assets"] if a["platform"] == "android"
                 and a["channel"] == "release" and a["primary"])
    path = asset["url"]
    if not path.startswith("/apps/hellboard/" + latest + "/"):
        raise ValueError("Unexpected release asset URL")
    digest = hashlib.sha256()
    size = 0
    with urlopen(SITE + path, timeout=90) as response, destination.open("wb") as target:
        for chunk in iter(lambda: response.read(1024 * 1024), b""):
            size += len(chunk)
            if size > asset["size"]:
                raise ValueError("Oversized download")
            digest.update(chunk)
            target.write(chunk)
    if size != asset["size"] or digest.hexdigest() != asset["sha256"]:
        raise ValueError("Keyboard APK failed catalogue verification")
    return release["version"]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial", help="One device serial from adb devices")
    args = parser.parse_args()
    adb = ["adb", "-s", args.serial]
    if subprocess.check_output(adb + ["get-state"], text=True).strip() != "device":
        parser.error("Connect and authorize this phone for USB debugging")
    def shell(*command):
        return subprocess.check_output(adb + ["shell", *command], text=True).strip()
    if "arm64-v8a" not in shell("getprop", "ro.product.cpu.abilist64").split(",") or int(shell("getprop", "ro.build.version.sdk")) < 26:
        parser.error("The supported glide pack requires ARM64 and Android 8 or later")
    with tempfile.TemporaryDirectory(prefix="keyboard-install-") as temp:
        cache = Path(temp)
        keyboard = cache / "keyboard.apk"
        version = fetch_keyboard(keyboard)
        subprocess.run(adb + ["install", "-r", str(keyboard)], check=True)
        print(f"Installed Keyboard {version} on {args.serial}.")
        print("Open Keyboard Settings → Gesture Typing → Google glide typing to install the pack for this Keyboard version.")


if __name__ == "__main__":
    main()
