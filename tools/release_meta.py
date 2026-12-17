#!/usr/bin/env python3
"""عنوان الإصدار وجسمه من RELEASE_NOTES.md وقت النشر.

بيقرا RELEASE_NOTES.md اللي بيكتبه صاحب الإصدار، وبيطلع منه:
  - العنوان اللي بيتكتب على صفحة الإصدار، عربي بالكامل وبالشكل «ماعت 1.1» — من غير حروف لاتينية ومن غير رقم البناء.
  - الجسم زي ما هو، بس سطر البصمة النائب بيتحوّل لسطر SHA-256 لكل APK اتبنى فعلًا.

الغرض إن الإصدار يتولد بالاسم والملاحظات من أول مرة، من غير تعديل بإيد بعد النشر.

The release title and body, built from RELEASE_NOTES.md at publish time.

It reads RELEASE_NOTES.md as written by the person preparing the release and produces:
  - the title shown on the release page, Arabic only, in the shape "ماعت 1.1" — no Latin
    letters and no build number;
  - the body unchanged, except the placeholder fingerprint line becomes one SHA-256 line
    per APK that was actually built.

The point is that a release is created with the right name and notes the first time, with no
hand edit after publishing.

الاستخدام / Usage:
    python3 tools/release_meta.py --notes RELEASE_NOTES.md --gradle app/build.gradle.kts \\
        --apk-dir app/build/outputs/apk/release --title-out title.txt --body-out body.md
    python3 tools/release_meta.py --self-test
"""

import argparse
import hashlib
import os
import re
import sys
import tempfile

NOTES_PREFIX = "ملاحظات إصدار "
PLACEHOLDER = "SHA-256:"
VERSION_RE = re.compile(r"\d+(?:\.\d+)*")


def version_name(gradle_text):
    """versionName من app/build.gradle.kts. / versionName from the Gradle file."""
    m = re.search(r'^\s*versionName\s*=\s*"([^"]+)"', gradle_text, re.M)
    if not m:
        raise SystemExit("::error::versionName not found in the Gradle file / مفيش versionName في ملف البناء")
    return m.group(1)


def title_from_notes(notes, version):
    """العنوان من أول سطر في الملاحظات. / The title from the first heading of the notes."""
    first = notes.lstrip().splitlines()[0].strip() if notes.strip() else ""
    if not first.startswith("#"):
        raise SystemExit("::error::RELEASE_NOTES.md must start with a heading / لازم الملف يبدأ بعنوان")
    heading = first.lstrip("#").strip()
    if not heading.startswith(NOTES_PREFIX):
        raise SystemExit(
            "::error::the first heading must start with %r / أول عنوان لازم يبدأ بـ«%s»"
            % (NOTES_PREFIX.strip(), NOTES_PREFIX.strip())
        )
    rest = heading[len(NOTES_PREFIX):].strip()
    if "·" not in rest:
        raise SystemExit("::error::the heading must carry «<name> · vNN» / العنوان لازم يكون «<اسم> · vNN»")
    name = rest.split("·")[0].strip()
    # العنوان من غير اسم إصدار مش عنوان: بيفشل بدل ما يطلع عنوان ناقص.
    # A heading with no release name is not a title: it fails instead of producing a partial one.
    if not name:
        raise SystemExit(
            "::error::the notes heading carries no release name / عنوان الملاحظات مفيهوش اسم إصدار: %r" % heading
        )
    # رقم النسخة في الاسم لازم يساوي versionName في البناء، وإلا الإصدار هيتنشر باسم غلط.
    # The version in the name must equal versionName in the build, or the release publishes a wrong name.
    found = VERSION_RE.search(name)
    if not found:
        raise SystemExit(
            "::error::the release name carries no version number / اسم الإصدار مفيهوش رقم نسخة: %r" % name
        )
    if found.group(0) != version:
        raise SystemExit(
            "::error::the notes say version %s but the build says versionName %s / "
            "الملاحظات بتقول نسخة %s والبناء بيقول versionName %s"
            % (found.group(0), version, found.group(0), version)
        )
    # العنوان عربي بالكامل: اسم الإصدار زي ما هو، من غير «Maat» ومن غير رقم البناء.
    # The title is Arabic only: the release name as written, with no "Maat" and no build number.
    return name


def apk_digests(apk_dir):
    """SHA-256 لكل APK في المجلد، مرتّب بالاسم. / SHA-256 of every APK, sorted by name."""
    if not apk_dir or not os.path.isdir(apk_dir):
        return []
    out = []
    for name in sorted(os.listdir(apk_dir)):
        if not name.endswith(".apk"):
            continue
        path = os.path.join(apk_dir, name)
        h = hashlib.sha256()
        with open(path, "rb") as fh:
            for chunk in iter(lambda: fh.read(1 << 20), b""):
                h.update(chunk)
        out.append((name, h.hexdigest()))
    return out


def body_from_notes(notes, digests, warn=True):
    """الجسم: الملاحظات زي ما هي، وسطر البصمة النائب بيتحوّل لسطور حقيقية."""
    lines = notes.splitlines()
    if not digests:
        return notes
    out = []
    replaced = False
    for line in lines:
        if line.strip().startswith(PLACEHOLDER):
            for name, digest in digests:
                out.append("- `%s` — SHA-256: `%s`" % (name, digest))
            replaced = True
        else:
            out.append(line)
    if not replaced and warn:
        print("::warning::no SHA-256 placeholder line in RELEASE_NOTES.md, the body is used as it is")
    body = "\n".join(out)
    if notes.endswith("\n") and not body.endswith("\n"):
        body += "\n"
    return body


def self_test():
    """يتأكد إن العنوان والجسم بيتطلعوا صح، وإن الملاحظات الناقصة بتفشّل بصوت عالي."""
    notes = (
        "# ملاحظات إصدار ماعت 1.1 · v44\n\n"
        "## البصمة\n\n"
        "SHA-256: يُكتب وقت النشر.\n\n"
        "---\n\nتذييل.\n"
    )
    version = version_name('android {\n  defaultConfig {\n    versionName = "1.1"\n  }\n}\n')
    assert version == "1.1", version
    title = title_from_notes(notes, version)
    assert title == "ماعت 1.1", title
    # حروف لاتينية في العنوان مرفوضة: الصفحة عربية بالكامل.
    # Latin letters in the title are refused: the page is Arabic only.
    assert not re.search(r"[A-Za-z]", title), title
    body = body_from_notes(notes, [("app-arm64-v8a-release.apk", "ab" * 32)])
    assert "- `app-arm64-v8a-release.apk` — SHA-256: `%s`" % ("ab" * 32) in body, body
    assert "SHA-256: يُكتب وقت النشر." not in body, body
    assert "تذييل." in body, body
    # الملاحظات اللي مفيهاش سطر نائب بتفضل زي ما هي.
    # Notes with no placeholder line are used as they are.
    plain = "# ملاحظات إصدار ماعت 1.1 · v44\n\nنص.\n"
    assert body_from_notes(plain, [("a.apk", "cd" * 32)], warn=False) == plain
    # عنوان مش بالشكل المتفق عليه بيفشّل، مش بيطلع اسم مخترع.
    # A heading in the wrong shape fails instead of inventing a name.
    for bad in (
        "# ملاحظات إصدار ماعت 1.1\n",
        "# عنوان تاني\n",
        # اسم فاضي: كان بيطلع عنوان ناقص ويمشي.
        # An empty name: it used to produce a partial title and pass.
        "# ملاحظات إصدار · v44\n",
        "# ملاحظات إصدار  · v44\n",
        # اسم من غير رقم نسخة.
        # A name with no version number.
        "# ملاحظات إصدار ماعت · v44\n",
    ):
        try:
            title_from_notes(bad, version)
        except SystemExit:
            pass
        else:
            raise AssertionError("a malformed heading was accepted: %r" % bad)
    # رقم نسخة مخالف للبناء بيفشّل ويقول الاتنين.
    # A version that disagrees with the build fails and names both.
    try:
        title_from_notes("# ملاحظات إصدار ماعت 1.1 · v44\n", "1.2")
    except SystemExit as exc:
        msg = str(exc)
        assert "1.1" in msg and "1.2" in msg, msg
    else:
        raise AssertionError("a version that disagrees with the build was accepted")
    # بصمة ملف حقيقي.
    # A digest of a real file.
    with tempfile.TemporaryDirectory() as d:
        p = os.path.join(d, "app-universal-release.apk")
        with open(p, "wb") as fh:
            fh.write(b"maat")
        got = apk_digests(d)
        want = hashlib.sha256(b"maat").hexdigest()
        assert got == [("app-universal-release.apk", want)], got
    print("self-test: كل الحالات صح / all cases correct")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--notes", default="RELEASE_NOTES.md")
    ap.add_argument("--gradle", default="app/build.gradle.kts")
    ap.add_argument("--apk-dir", default="")
    ap.add_argument("--title-out", default="")
    ap.add_argument("--body-out", default="")
    ap.add_argument("--self-test", action="store_true")
    args = ap.parse_args()

    if args.self_test:
        self_test()
        return 0

    notes = open(args.notes, encoding="utf-8").read()
    gradle = open(args.gradle, encoding="utf-8").read()
    title = title_from_notes(notes, version_name(gradle))
    body = body_from_notes(notes, apk_digests(args.apk_dir))

    if args.title_out:
        with open(args.title_out, "w", encoding="utf-8") as fh:
            fh.write(title)
    if args.body_out:
        with open(args.body_out, "w", encoding="utf-8") as fh:
            fh.write(body)
    print(title)
    return 0


if __name__ == "__main__":
    sys.exit(main())
