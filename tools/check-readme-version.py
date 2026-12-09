#!/usr/bin/env python3
"""يفشل لو README ذكر رقم بناء غير versionCode في build.gradle.kts، أو ذكر رقم في أكتر من سطرين (العربي وترجمته).
versionName اسم ظاهر (1.0، 1.1...) ومش بيتقارن هنا: التاج vNN هو رقم البناء.

Fails when the README names a build number other than the versionCode in build.gradle.kts, or names one
anywhere except the two lines of the release status paragraph (the Arabic line and its translation).
versionName is a display name (1.0, 1.1...) and is not compared here: the vNN tag is the build number.
"""
import re
import sys

MARKERS = ("النسخة المنشورة دلوقتي هي", "The published version is")
FIRST_TRACKED = 31  # v30 وما قبلها بيتذكروا في README كقاعدة تاريخية، مش كنسخة حالية.

gradle = open("app/build.gradle.kts", encoding="utf-8").read()
m = re.search(r'^\s*versionCode\s*=\s*(\d+)', gradle, re.M)
if not m:
    print("::error::versionCode not found in app/build.gradle.kts")
    sys.exit(2)
current = int(m.group(1))

bad = []
marked = 0
for n, line in enumerate(open("README.md", encoding="utf-8").read().splitlines(), 1):
    versions = [int(v) for v in re.findall(r"\bv(\d+)\b", line) if int(v) >= FIRST_TRACKED]
    if not versions:
        continue
    if line.lstrip("* ").startswith(MARKERS):
        marked += 1
        if any(v != current for v in versions):
            bad.append(f"README.md:{n} says v{versions[0]}, the app is v{current}")
    else:
        bad.append(f"README.md:{n} names a version outside the release status paragraph")
if marked != 2:
    bad.append(f"expected the Arabic line and its translation, found {marked} marker lines")
for b in bad:
    print("::error::" + b)
sys.exit(1 if bad else 0)
