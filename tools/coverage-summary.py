#!/usr/bin/env python3
"""بيقرا تقرير التغطية بتاع JaCoCo ويطبع الرقم، وبيكتبه في ملخص تشغيل GitHub كمان.

Reads JaCoCo's XML report and prints the number, and writes it into the GitHub run summary too.

    python3 tools/coverage-summary.py                       # الرقم في الطرفية
    python3 tools/coverage-summary.py --json                # نفس الرقم للآلة
    python3 tools/coverage-summary.py --fail-under 55       # حد أدنى، لو حبيت بعدين

مفيش حد أدنى افتراضي: الرقم بيتقاس ويتحرك، ومحدش بيتقفل برّه عشانه. الـCI بيستخدمه عشان
التغطية تبان في نفس صفحة التشغيل بدل ما حد يفتح Codecov.
There is no default minimum: the number is measured and watched, and nothing is locked out by it.
CI uses this so coverage shows on the run page itself instead of someone opening Codecov.
"""

import argparse
import json
import os
import sys
import xml.etree.ElementTree as ET

# الأنواع اللي بنطبعها، بالترتيب. النوع اللي مش موجود في التقرير بيتشال بهدوء.
# The counters we print, in order. A counter the report does not carry is dropped quietly.
KINDS = ("LINE", "BRANCH", "METHOD", "CLASS")

LABELS = {
    "LINE": ("الأسطر", "lines"),
    "BRANCH": ("الفروع", "branches"),
    "METHOD": ("الدوال", "methods"),
    "CLASS": ("الأصناف", "classes"),
}


def read_counters(path):
    """بيرجّع {النوع: (مغطى، الإجمالي)} من عدّادات التقرير الكلية.

    Returns {kind: (covered, total)} from the report-level counters.
    """
    root = ET.parse(path).getroot()
    out = {}
    # عدّادات المستوى الأول هي الإجمالي؛ اللي جوه <package> و<class> تفاصيل مش مجموع.
    # Top-level counters are the total; the ones inside <package> and <class> are detail, not a sum.
    for counter in root.findall("counter"):
        kind = counter.get("type")
        if kind not in KINDS:
            continue
        covered = int(counter.get("covered", "0"))
        missed = int(counter.get("missed", "0"))
        out[kind] = (covered, covered + missed)
    return out


def percent(covered, total):
    return 0.0 if total == 0 else 100.0 * covered / total


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--xml",
        default="app/build/reports/jacoco/jacocoTestReport/jacocoTestReport.xml",
        help="مسار تقرير JaCoCo / path to the JaCoCo XML report",
    )
    parser.add_argument("--json", action="store_true", help="اطبع JSON / print JSON")
    parser.add_argument(
        "--fail-under",
        type=float,
        default=None,
        help="حد أدنى لنسبة الأسطر، من غير قيمة مفيش فشل / minimum line percent, none by default",
    )
    args = parser.parse_args()

    if not os.path.exists(args.xml):
        # مفيش تقرير معناه التغطية ماشتغلتش، وده مش سبب كافي يفشّل تشغيل ناجح.
        # No report means coverage did not run, which is not enough to fail an otherwise good run.
        print(f"::warning::مفيش تقرير تغطية في {args.xml} / no coverage report at {args.xml}")
        return 0

    counters = read_counters(args.xml)
    if not counters:
        print(f"::warning::التقرير في {args.xml} مافيهوش عدّادات / the report has no counters")
        return 0

    numbers = {
        kind: {
            "covered": covered,
            "total": total,
            "percent": round(percent(covered, total), 1),
        }
        for kind, (covered, total) in counters.items()
    }

    if args.json:
        print(json.dumps(numbers, ensure_ascii=False, indent=2))
    else:
        print("التغطية / Coverage")
        for kind in KINDS:
            if kind not in numbers:
                continue
            n = numbers[kind]
            ar, en = LABELS[kind]
            print(f"  {kind:<7} {n['percent']:5.1f}%  ({n['covered']}/{n['total']})  {ar} / {en}")

    # ملخص التشغيل: جدول صغير بيبان في صفحة الـCI من غير ما حد يفتح حاجة تانية.
    # The run summary: a small table on the CI page itself, without opening anything else.
    summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_path and not args.json:
        with open(summary_path, "a", encoding="utf-8") as summary:
            summary.write("### التغطية / Coverage\n\n")
            summary.write("| | النسبة / Percent | مغطى / Covered | الإجمالي / Total |\n")
            summary.write("| --- | ---: | ---: | ---: |\n")
            for kind in KINDS:
                if kind not in numbers:
                    continue
                n = numbers[kind]
                ar, en = LABELS[kind]
                summary.write(
                    f"| {ar} / {en} | {n['percent']:.1f}% | {n['covered']} | {n['total']} |\n"
                )
            summary.write("\n")

    if args.fail_under is not None:
        lines = numbers.get("LINE")
        if lines and lines["percent"] < args.fail_under:
            print(
                f"::error::تغطية الأسطر {lines['percent']:.1f}% أقل من {args.fail_under:.1f}% "
                f"/ line coverage {lines['percent']:.1f}% is under {args.fail_under:.1f}%"
            )
            return 1

    return 0


if __name__ == "__main__":
    sys.exit(main())
