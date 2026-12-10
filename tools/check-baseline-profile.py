#!/usr/bin/env python3
"""بيتأكد إن الـBaseline Profile اتحوّل لملف جوه الـAPK، مش سايب في الكود بس.

Checks that the Baseline Profile made it into the APK as a file, instead of sitting in the source
tree only.

    python3 tools/check-baseline-profile.py --strict app/build/outputs/bundle/release/app-release.aab
    python3 tools/check-baseline-profile.py --strict app/build/outputs/apk/release/app-arm64-v8a-release.apk

الملف اللي بنقيسه هو `assets/dexopt/baseline.prof` جوه الـAPK: أول أربع بايت `pro\\0`، وبعدهم
نسخة الصيغة، وبعدهم بيانات الملف. لو الملف مش موجود، الـprofileinstaller مالوش حاجة يركّبها،
والبروفايل بيبقى مجرد سطور نص في الريبو.
The file we look for is `assets/dexopt/baseline.prof` inside the APK: the first four bytes are
`pro\\0`, then the format version, then the data. When the file is missing, profileinstaller has
nothing to install and the profile is just lines of text in the repo.

بدون `--strict` الغياب تحذير مش خطأ، لأن أول تشغيل هو اللي بيقول إن AGP بيحط الملف فين بالظبط.
Without `--strict` a missing file is a warning, not an error, because the first run is what says
where exactly AGP puts it.
"""

import argparse
import sys
import zipfile

# مسار الملف في الـAPK، ومساره في الـAAB (AGP بيحفظه في BUNDLE-METADATA قبل ما Play يحوّله).
# The path inside an APK, and inside an AAB (AGP keeps it in BUNDLE-METADATA before Play converts it).
MEMBERS = (
    "assets/dexopt/baseline.prof",
    "BUNDLE-METADATA/com.android.tools.build.profiles/baseline.prof",
    "base/assets/dexopt/baseline.prof",
)
MAGIC = b"pro\x00"


def check(apk):
    """بيرجّع (حالة، رسالة): الحالة واحدة من ok / missing / broken / unreadable.

    Returns (state, message) where state is ok, missing, broken or unreadable.
    """
    try:
        with zipfile.ZipFile(apk) as archive:
            names = archive.namelist()
            member = next((m for m in MEMBERS if m in names), None)
            if member is None:
                # بعض إصدارات AGP بتحط الملف باسم مختلف جوه نفس المجلد، فبنقول اللي لقيناه.
                # Some AGP versions write it under another name in the same folder, so we say what we saw.
                near = [n for n in names if "dexopt" in n or "build.profiles/baseline" in n]
                if near:
                    return "missing", f"{apk}: no {MEMBERS[0]}; found instead: {', '.join(sorted(near))}"
                return "missing", f"{apk}: no baseline profile inside: no {MEMBERS[0]} and no {MEMBERS[1]}"
            data = archive.read(member)
    except (zipfile.BadZipFile, OSError) as error:
        return "unreadable", f"{apk}: cannot read the APK ({error})"

    if len(data) < 8:
        return "broken", f"{apk}: {member} is {len(data)} bytes, too short to be a profile"
    if not data.startswith(MAGIC):
        return "broken", f"{apk}: {member} does not start with the profile magic bytes"
    version = data[4:8]
    if not version.startswith(b"0") or not version.endswith(b"\x00"):
        return "broken", f"{apk}: {member} has an unexpected version field {version!r}"
    return "ok", f"{apk}: {member} is there, {len(data)} bytes, version {version[:3].decode('ascii', 'replace')}"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", nargs="+", help="ملف APK أو أكتر / one or more APK files")
    parser.add_argument(
        "--strict",
        action="store_true",
        help="الغياب يفشّل / a missing profile fails instead of warning",
    )
    args = parser.parse_args()

    failed = False
    for apk in args.apk:
        state, message = check(apk)
        if state == "ok":
            print(message)
        elif state == "missing":
            if args.strict:
                print(f"::error::{message}")
                failed = True
            else:
                print(f"::warning::{message}")
        else:
            # ملف موجود بس مش سليم: ده مش سؤال تشغيل أول، ده حاجة اتكسرت.
            # A file that is there but wrong is not a first-run question; something is broken.
            print(f"::error::{message}")
            failed = True

    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
