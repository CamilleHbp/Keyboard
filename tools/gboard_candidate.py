"""Discover a stable ARM64 Gboard build and derive the app's decoder contract."""
import argparse
import base64
import hashlib
from html.parser import HTMLParser
import json
import lzma
import os
from pathlib import Path
import re
import subprocess
import tempfile
from urllib.parse import parse_qs, urlsplit
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
PIN = ROOT / "app/src/main/assets/google-glide.json"
PACKAGE = "com.google.android.inputmethod.latin"
SOURCE = f"https://d.apkpure.net/b/XAPK/{PACKAGE}"
CURL = [
    "curl",
    "-fsS",
    "--retry",
    "2",
    "--max-time",
    "180",
    "--proto",
    "=https",
    "--proto-redir",
    "=https",
    "-A",
    "Keyboard-Glide/1 Android",
]
SDK = Path(
    os.environ.get("ANDROID_HOME")
    or os.environ.get("ANDROID_SDK_ROOT")
    or Path.home() / "Library/Android/sdk"
)
BUILD_TOOLS = SDK / "build-tools/37.0.0"
SIGNERS = {
    "7ce83c1b71f3d572fed04c8d40c5cb10ff75e6d87d9df6fbd53f0468c2905053",
    "f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83",
}


def check(condition, message):
    if not condition:
        raise ValueError(message)


class Arm64Versions(HTMLParser):
    def __init__(self):
        super().__init__()
        self.releases = set()

    def handle_starttag(self, tag, attributes):
        record = dict(attributes)
        if record.get("data-dt-package-name") != PACKAGE:
            return
        version = re.fullmatch(r"(\d+(?:\.\d+)+)-release-arm64-v8a", record.get("data-dt-version", ""))
        code = record.get("data-dt-version-code", "")
        if version and code.isdecimal():
            self.releases.add((int(code), version[1]))


def latest():
    headers = subprocess.check_output(
        CURL + ["-I", SOURCE + "?version=latest"], text=True
    )
    location = urlsplit(re.search(r"(?im)^location:\s*([^\r\n]+)", headers)[1])
    check(
        location.scheme == "https" and location.hostname == "data.winudf.com",
        "Unexpected distribution host",
    )
    identity = base64.urlsafe_b64decode(location.path.split("/")[-1] + "===").decode()
    code = int(re.fullmatch(re.escape(PACKAGE) + r"_(\d+)_[a-f0-9]+", identity)[1])
    filename = parse_qs(location.query)["filename"][0]
    version = re.search(r"_(\d+(?:\.\d+)+)-release-arm64-v8a_APKPure\.(?:xapk|apk)$", filename)
    if version:
        return code, version[1]
    listing = f"https://apkpure.net/gboard-the-google-keyboard-app/{PACKAGE}/versions"
    parser = Arm64Versions()
    parser.feed(subprocess.check_output(CURL + ["-L", listing], text=True))
    parser.close()
    check(parser.releases, "Distributor listed no stable ARM64 Gboard versions")
    return max(parser.releases)


def download(url, target, limit):
    subprocess.run(
        CURL + ["-L", "--max-filesize", str(limit), "-o", target, url], check=True
    )


def describe(data):
    return {"size": len(data), "sha256": hashlib.sha256(data).hexdigest()}


def derive(code, version):
    with tempfile.TemporaryDirectory() as work:
        work = Path(work)
        bundle, base = work / "gboard.xapk", work / "base.apk"
        try:
            download(SOURCE.replace("/XAPK/", "/APK/") + f"?versionCode={code}", base, 150_000_000)
            package_format = "APK"
        except subprocess.CalledProcessError:
            download(SOURCE + f"?versionCode={code}", bundle, 180_000_000)
            with ZipFile(bundle) as z:
                entry = z.getinfo(PACKAGE + ".apk")
                check(entry.file_size <= 150_000_000, "Oversized base APK")
                base.write_bytes(z.read(entry))
            package_format = "XAPK"
        sig = subprocess.check_output(
            [BUILD_TOOLS / "apksigner", "verify", "--verbose", "--print-certs", base],
            text=True,
        )
        signers = set(
            re.findall(
                r"^V3\.[01] Signer: .* certificate SHA-256 digest: ([0-9a-f]{64})$",
                sig,
                re.M,
            )
        )
        check(
            bool(signers) and signers <= SIGNERS,
            "Unrecognized Gboard signing certificate",
        )
        badging = subprocess.check_output(
            [BUILD_TOOLS / "aapt2", "dump", "badging", base], text=True
        )
        check(
            badging.startswith(
                f"package: name='{PACKAGE}' versionCode='{code}' versionName='{version}-release-arm64-v8a'"
            ),
            "Signed package does not match the discovered build",
        )
        minimum = re.search(r"(?m)^(?:minSdkVersion|sdkVersion):'([0-9]+)'$", badging)
        check(
            minimum and int(minimum[1]) <= 26,
            "Gboard raised its minimum Android version; review the Keyboard device compatibility check",
        )
        resources = subprocess.check_output(
            [BUILD_TOOLS / "aapt2", "dump", "resources", base], text=True
        )
        metadata = re.search(
            r" raw/metadata\n\s+\(\) \(file\) (res/\S+\.json)", resources
        )[1]
        with ZipFile(base) as apk:
            lib = apk.getinfo("lib/arm64-v8a/libintegrated_shared_object.so")
            check(lib.file_size <= 96_000_000, "Oversized decoder")
            library = describe(apk.read(lib))
            entries = json.loads(apk.read(metadata))["metadataEntries"]
        models, versions = {}, set()
        for lang, locale in (("en", "en-US"), ("fr", "fr-FR")):
            (model,) = [e for e in entries if e["locale"] == locale]
            url = model["url"]
            check(
                url.startswith(
                    "https://www.gstatic.com/android/keyboard/dictionarypack/prod/"
                ),
                "Unexpected dictionary URL",
            )
            limit = int(model["originalFileSize"])
            check(
                0 < limit <= 96_000_000 and 0 < int(model["filesize"]) <= 96_000_000,
                "Oversized dictionary",
            )
            target = work / f"{lang}.xz"
            download(url, target, int(model["filesize"]))
            data = target.read_bytes()
            check(
                len(data) == int(model["filesize"])
                and hashlib.md5(data).hexdigest() == model["md5_checksum"],
                f"Compressed {locale} dictionary differs from Google's signed metadata",
            )
            decoder = lzma.LZMADecompressor(
                format=lzma.FORMAT_XZ, memlimit=80 * 1024 * 1024
            )
            output = decoder.decompress(data, max_length=limit + 1)
            check(
                decoder.eof
                and not decoder.unused_data
                and len(output) == limit
                and hashlib.md5(output).hexdigest() == model["checksum"],
                f"Incorrect {locale} dictionary",
            )
            models[lang] = dict(describe(output), url=url)
            versions.add(int(model["version"]))
        check(len(versions) == 1, "The bridge needs independent model versions")
        return dict(
            bridge=1,
            packageFormat=package_format,
            abi="arm64-v8a",
            minSdk=26,
            version=version,
            code=code,
            modelVersion=versions.pop(),
            library=library,
            models=models,
        )


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--output",
        type=Path,
        help="Verify upstream files and write the candidate contract",
    )
    args = parser.parse_args()
    code, version = latest()
    pinned = json.loads(PIN.read_text())
    check(code >= pinned["code"], "Upstream release is older than the app pin")
    print(
        f"Gboard {version} ({code}), Keyboard currently pins {pinned['version']} ({pinned['code']})"
    )
    if args.output:
        args.output.write_text(json.dumps(derive(code, version), indent=2) + "\n")
