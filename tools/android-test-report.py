#!/usr/bin/env python3
"""تقرير اختبارات الجهاز: اسم كل تست وقع ورسالة فشله من ملفات JUnit.

On-device test report: the name of every failing test and its message, read from the JUnit XML
files the connected run writes.

الملفات اللي بيكتبها `connectedDebugAndroidTest` مش مرفوعة على الريبو، واللوج بتاع التشغيل محتاج
توكن. الأمر ده بيطبع الفشل بصيغة `::error::` فيتعمل تعليق على التشغيل وعلى الـPR، فالسبب يبان من غير
ما حد يفتح لوج.

The files `connectedDebugAndroidTest` writes are not on the repo, and the run's log needs a token.
This command prints each failure as an `::error::` line, so it becomes an annotation on the run and
the pull request and the reason is visible without anyone opening the log.

الاستخدام / Usage:
    python3 tools/android-test-report.py                      # كل الفشل من المسار الافتراضي
    python3 tools/android-test-report.py --annotate            # نفس الكلام بصيغة ::error::
    python3 tools/android-test-report.py --dir <path> --limit 10

بيخرج بصفر دايمًا: ده تقرير مش بوابة، والبوابة هي خطوة الاختبارات نفسها.
It always exits zero: this is a report, not a gate; the gate is the test step itself.
"""

import argparse
import glob
import os
import sys
import xml.etree.ElementTree as ET

DEFAULT_DIR = os.path.join("app", "build", "outputs", "androidTest-results")


def first_line(text):
    """أول سطر مفيد من رسالة الفشل. / The first useful line of a failure message."""
    if not text:
        return ""
    for line in text.strip().splitlines():
        line = line.strip()
        if line:
            return line[:600]
    return ""


def cases(path):
    """كل testcase في ملف واحد. / Every testcase in one file."""
    try:
        root = ET.parse(path).getroot()
    except (ET.ParseError, OSError) as exc:
        print(f"::warning::تعذرت قراية {path}: {exc} / cannot read {path}: {exc}")
        return
    for case in root.iter("testcase"):
        failures = list(case.iter("failure")) + list(case.iter("error"))
        message = ""
        if failures:
            node = failures[0]
            message = first_line(node.text) or first_line(node.get("message"))
            if not message:
                message = "no message in the report"
        yield case.get("classname") or "?", case.get("name") or "?", bool(failures), message


def main():
    parser = argparse.ArgumentParser(add_help=True)
    parser.add_argument("--dir", default=DEFAULT_DIR)
    parser.add_argument("--annotate", action="store_true")
    parser.add_argument("--limit", type=int, default=5)
    args = parser.parse_args()

    files = sorted(glob.glob(os.path.join(args.dir, "**", "*.xml"), recursive=True))
    if not files:
        print(f"::error::مفيش تقرير اختبارات جهاز في {args.dir} / no androidTest report under {args.dir}")
        print("connectedDebugAndroidTest ماكتبش نتيجة: البناء أو التثبيت فشل قبل أي تست.")
        print("connectedDebugAndroidTest wrote no result: the build or the install failed before any test.")
        return 0

    ran = 0
    failures = []
    for path in files:
        for classname, name, failed, message in cases(path):
            ran += 1
            if failed:
                failures.append((classname, name, message))

    prefix = "::error::" if args.annotate else ""
    for classname, name, message in failures[: args.limit]:
        print(f"{prefix}{classname}#{name}: {message}")
    if len(failures) > args.limit:
        print(f"{prefix}... و{len(failures) - args.limit} تست كمان وقعوا / {len(failures) - args.limit} more failing tests")

    print(f"ran={ran} failed={len(failures)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
