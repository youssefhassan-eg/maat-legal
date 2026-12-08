#!/usr/bin/env python3
"""يفشل لو README ذكر إصدار غير اللي في build.gradle.kts، أو ذكر إصدار في أكتر من سطرين (العربي وترجمته).

Fails when the README names a version other than the one in build.gradle.kts, or names a version
anywhere except the two lines of the release status paragraph (the Arabic line and its translation).
"""
import re
import sys

MARKERS = ("النسخة المنشورة دلوقتي هي", "The published version is")
FIRST_TRACKED = 31  # v30 وما قبلها بيتذكروا في README كقاعدة تاريخية، مش كنسخة حالية.

gradle = open("app/build.gradle.kts", encoding="utf-8").read()
m = re.search(r'versionName\s*=\s*"(\d+)"', gradle)
if not m:
    print("::error::versionName not found in app/build.gradle.kts")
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
