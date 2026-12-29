#!/usr/bin/env python3
"""Build a phone-importable glide pack from a supported Google Keyboard APK."""
import argparse
import hashlib
import lzma
from pathlib import Path
import tempfile
from urllib.request import urlopen
import zipfile

LIB = "libintegrated_shared_object.so"
HASHES = {
    LIB: "4ab2629d3a184759bb70759f6316ef25d5d65729fe3b6dd24d0cbef35e0516d3",
    "en.dict": "0c2675d5fa925c66350585de1dc7986f3ff7f8fc4b3dd9980b49236c16e6e98b",
    "fr.dict": "fc4693f40152d03e64062e41fb4bd28caaf101487b80a3aa47e25369db3a8909",
}
FRENCH_URL = "https://www.gstatic.com/android/keyboard/dictionarypack/prod/fr-fr_d3_2026062209_89828a24f2f7457cmain.dict"


def verified(name, data):
    if hashlib.sha256(data).hexdigest() != HASHES[name]:
        raise ValueError(f"{name} differs from the verified Gboard 18.4.1 ARM64 contract")
    return data


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path, help="Gboard 18.4.1 ARM64 base APK")
    parser.add_argument("output", type=Path)
    parser.add_argument("--french-xz", type=Path, help="Use a local compressed French dictionary")
    args = parser.parse_args()
    with zipfile.ZipFile(args.apk) as apk:
        library = verified(LIB, apk.read("lib/arm64-v8a/" + LIB))
        english = verified("en.dict", lzma.decompress(apk.read("res/iZX.dict")))
    if args.french_xz:
        compressed = args.french_xz.read_bytes()
    else:
        with urlopen(FRENCH_URL, timeout=60) as response:
            compressed = response.read(16661089)
    if hashlib.sha256(compressed).hexdigest() != "607358670825df7b445474a6344d386eb4285185fb291193d866b63b6151d9e8":
        raise ValueError("Unexpected French dictionary download")
    french = verified("fr.dict", lzma.decompress(compressed))
    with tempfile.TemporaryDirectory(dir=args.output.parent) as temp:
        path = Path(temp, "pack.zip")
        with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as pack:
            for name, data in ((LIB, library), ("en.dict", english), ("fr.dict", french)):
                pack.writestr(name, data)
        path.replace(args.output)
    print(args.output)


if __name__ == "__main__":
    main()
