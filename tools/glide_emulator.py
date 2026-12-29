"""Exercise the release APK in an isolated, read-only ARM64 emulator."""
import os
from pathlib import Path
import re
import subprocess
import tempfile
import time
import xml.etree.ElementTree as ET
from gboard_candidate import ROOT, SDK, check

PACKAGE = "helium314.keyboard"
IME = PACKAGE + "/.latin.LatinIME"
SERIAL = "emulator-5574"


def adb(*args, timeout=60):
    return subprocess.check_output(
        ["adb", "-s", SERIAL, *map(str, args)], text=True, timeout=timeout
    ).strip()


def shell(*args):
    return adb("shell", *args)


def screen():
    raw = adb("exec-out", "uiautomator", "dump", "/dev/tty", timeout=20)
    if "<?xml" not in raw or "</hierarchy>" not in raw:
        return ET.Element("empty")
    return ET.fromstring(raw[raw.index("<?xml") : raw.index("</hierarchy>") + 12])


def label(n):
    return n.get("text") or n.get("content-desc") or ""


def wait_node(pattern, timeout=30, kind=None):
    until = time.monotonic() + timeout
    while time.monotonic() < until:
        tree = screen()
        for node in tree.iter("node"):
            if re.fullmatch(pattern, label(node), re.I | re.S) and (
                not kind or node.get("class") == kind
            ):
                return node
        time.sleep(0.3)
    raise RuntimeError(
        f"Missing {pattern!r}. Visible: {[label(n) for n in tree.iter('node') if label(n)][:35]}"
    )


def tap(node):
    x, y, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
    shell("input", "tap", (x + right) // 2, (y + bottom) // 2)
    time.sleep(0.4)


def prepare(apk, pin):
    adb("install", "-r", apk)
    shell("input", "keyevent", "KEYCODE_WAKEUP")
    shell("wm", "dismiss-keyguard")
    shell("settings", "put", "secure", "show_ime_with_hard_keyboard", "1")
    shell("ime", "enable", IME)
    shell("ime", "set", IME)
    shell("am", "start", "-n", PACKAGE + "/.settings.SettingsActivity")
    for _ in range(5):
        row = wait_node(r"Configure the keyboard|Google glide typing|Gesture Typing|Later|Done")
        if label(row).lower() == "google glide typing":
            break
        tap(row)
    tap(wait_node(r"Google glide typing"))
    wait_node(r"Gboard " + re.escape(pin["version"]) + r".*", timeout=240)
    print("Installed pinned English and French pack", flush=True)
    shell("input", "keyevent", "4")
    tap(wait_node(r"Languages? & Layouts?"))
    tap(wait_node(r"Search"))
    shell("input", "text", "French")
    row = wait_node(r"French", kind="android.widget.TextView")
    _, y, _, b = map(int, re.findall(r"\d+", row.get("bounds")))
    for switch in screen().iter("node"):
        if switch.get("checkable") != "true":
            continue
        _, t, _, bot = map(int, re.findall(r"\d+", switch.get("bounds")))
        if t <= (y + b) // 2 <= bot:
            if switch.get("checked") != "true":
                tap(switch)
            break
    else:
        raise RuntimeError("French language switch missing")
    wait_node(r"French \+ English")
    # Use the language search itself as a private, disposable text field.
    field = next(
        n for n in screen().iter("node") if n.get("class") == "android.widget.EditText"
    )
    tap(field)
    shell("input", "keyevent", "KEYCODE_MOVE_END", *(["KEYCODE_DEL"] * 6))
    shell("input", "swipe", 535, 2225, 535, 2225, 720)
    tap(wait_node(r"French \+ English(?:\s+Keyboard)?"))
    time.sleep(0.6)
    field = next(
        n
        for n in screen().iter("node")
        if n.get("class") == "android.widget.EditText" and n.get("focused") == "true"
    )
    check(
        not field.get("text") or field.get("text") == "Search",
        "Expected an empty test field",
    )
    subprocess.run(
        ["sh", ROOT / "scripts/test-google-glide.sh", SERIAL, str(pin["code"])],
        check=True,
    )


def test(apk, pin):
    devices = subprocess.check_output(["adb", "devices"], text=True)
    check(SERIAL not in devices, f"Test port {SERIAL} already occupied")
    with tempfile.TemporaryFile() as log:
        proc = subprocess.Popen(
            [
                SDK / "emulator/emulator",
                "-avd",
                os.getenv("GLIDE_AVD", "VerveDo_API_37"),
                "-port",
                "5574",
                "-read-only",
                "-no-snapshot",
                "-no-window",
                "-no-audio",
                "-gpu",
                "swiftshader_indirect",
            ],
            stdout=log,
            stderr=subprocess.STDOUT,
        )
        try:
            adb("wait-for-device", timeout=120)
            until = time.monotonic() + 120
            while shell("getprop", "sys.boot_completed") != "1":
                check(
                    proc.poll() is None and time.monotonic() < until,
                    "Emulator boot failed",
                )
                time.sleep(2)
            check(
                "arm64-v8a" in shell("getprop", "ro.product.cpu.abilist64"),
                "ARM64 is required",
            )
            # This process owns a disposable read-only AVD instance. Reset only the test app.
            if "package:" + PACKAGE in shell("pm", "list", "packages", PACKAGE).splitlines():
                adb("uninstall", PACKAGE)
            prepare(apk, pin)
        finally:
            proc.terminate()
            try:
                proc.wait(timeout=15)
            except subprocess.TimeoutExpired:
                proc.kill()
                proc.wait()
