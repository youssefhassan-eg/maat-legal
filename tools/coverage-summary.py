#!/usr/bin/env python3
"""بيقرا تقرير التغطية بتاع JaCoCo ويطبع الرقم، وبيكتبه في ملخص تشغيل GitHub كمان.

Reads JaCoCo's XML report and prints the number, and writes it into the GitHub run summary too.

    python3 tools/coverage-summary.py                       # الرقم في الطرفية
    python3 tools/coverage-summary.py --json                # نفس الرقم للآلة
    python3 tools/coverage-summary.py --fail-under 55       # حد أدنى من السطر، من غير ملف
    python3 tools/coverage-summary.py --floor tools/coverage-floor.json   # الحد الأدنى اللي في الريبو
    python3 tools/coverage-summary.py --self-test            # إثبات إن البوابة بتفشل على رقم أقل

الحد الأدنى في ملف (`--floor`) مش في الأمر: الأرقام بتتحفظ في الريبو وبتتحرك بكوميت، زي
`lint-baseline.xml` و`detekt-baseline.xml`. الملف فيه عدّادين: `line` و`branch`، والاتنين بوابة —
رقم أقل من أي واحد فيهم بيفشّل التشغيل. أول تشغيل من غير الملف بيكتبه بالأرقام الحالية وبيقف عشان
يتكومّت، فالحد الأدنى مايتشالش بحذف الملف.
The floor lives in a file (`--floor`), not in the command: the numbers are kept in the repository and
move by commit, like `lint-baseline.xml` and `detekt-baseline.xml`. The file carries two counters,
`line` and `branch`, and both are the gate: a number under either of them fails the run. The first
run without the file writes it from today's numbers and stops so it can be committed, so the floor
cannot be removed by deleting the file.
"""

import argparse
import contextlib
import io
import json
import os
import sys
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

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


def main(argv=None):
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
    parser.add_argument(
        "--floor",
        default=None,
        help="ملف الحد الأدنى (line وbranch)؛ لو مش موجود بيتكتب من الأرقام الحالية والخطوة بتفشل / floor file (line and branch); written from today's numbers when missing, and the run fails",
    )
    parser.add_argument(
        "--self-test",
        action="store_true",
        help="إثبات إن المقارنة بالحد الأدنى بتفشل على رقم أقل / prove the floor comparison fails on a lower number",
    )
    args = parser.parse_args(argv)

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

    if args.floor:
        return check_floor(args.floor, numbers)

    if args.fail_under is not None:
        lines = numbers.get("LINE")
        if lines and lines["percent"] < args.fail_under:
            print(
                f"::error::تغطية الأسطر {lines['percent']:.1f}% أقل من {args.fail_under:.1f}% "
                f"/ line coverage {lines['percent']:.1f}% is under {args.fail_under:.1f}%"
            )
            return 1

    return 0


# العدّادان اللي في ملف الحد الأدنى، والاسم في الملف ← نوع العدّاد في التقرير.
# The two counters the floor file carries, and the key in the file -> the counter type in the report.
FLOOR_KEYS = (("line", "LINE"), ("branch", "BRANCH"))


def check_floor(path, numbers):
    """بيقارن العدّادين بالحد الأدنى اللي في الملف، وبيكتب الملف لو مش موجود.

    Compares both counters with the floor in the file, and writes the file when it is missing.

    الملف مش موجود = أول تشغيل: بيتكتب بالأرقام المقاسة والخطوة بتفشل، فالحد الأدنى مايتحفظش لوحده
    في الـCI من غير كوميت حد شافه، ومايتشالش كمان بحذف الملف.
    A missing file is the first run: it is written with the measured numbers and the step fails, so
    the floor is never saved inside CI alone without a commit someone reviewed, and it cannot be
    removed by deleting the file either.

    مفتاح ناقص في الملف خطأ مش صفر: مفتاح مكتوب غلط مايصمتش البوابة.
    A missing key in the file is an error, not a zero: a mistyped key must not silence the gate.
    """
    measured = {kind: numbers[kind] for _, kind in FLOOR_KEYS if kind in numbers}
    if not measured:
        print("::warning::التقرير مافيهوش عدّادات، فمفيش مقارنة / the report has no counters, nothing to compare")
        return 0

    if not os.path.exists(path):
        values = {key: measured[kind]["percent"] for key, kind in FLOOR_KEYS if kind in measured}
        with open(path, "w", encoding="utf-8") as f:
            json.dump(values, f, ensure_ascii=False, indent=2)
            f.write("\n")
        printed = ", ".join(f"{k} {v:.1f}%" for k, v in values.items())
        print(
            f"::warning::{path} كان مش موجود، اتكتب بالأرقام الحالية ({printed}). "
            f"نزّله من الـartifact وكومّته / {path} was missing and was written with today's numbers "
            f"({printed}); download it from the artifact and commit it"
        )
        return 1

    try:
        with open(path, encoding="utf-8") as f:
            floor = json.load(f)
    except ValueError as error:
        print(f"::error::{path} مش JSON مقروء / {path} is not readable JSON: {error}")
        return 1

    problems = []
    for key, kind in FLOOR_KEYS:
        if kind not in measured:
            continue
        if key not in floor:
            problems.append(f"{path} مافيهوش مفتاح «{key}» / {path} has no '{key}' key")
            continue
        try:
            minimum = float(floor[key])
        except (TypeError, ValueError):
            problems.append(f"{path}: «{key}» مش رقم / '{key}' is not a number")
            continue
        percent = measured[kind]["percent"]
        if percent < minimum:
            problems.append(
                f"{kind} {percent:.1f}% أقل من الحد الأدنى {minimum:.1f}% في {path} "
                f"/ {kind} coverage {percent:.1f}% is under the {minimum:.1f}% floor in {path}"
            )
        else:
            print(f"{kind}: {percent:.1f}% ≥ {minimum:.1f}% / at or above the floor")

    for problem in problems:
        print(f"::error::{problem}")
    return 1 if problems else 0


def self_test():
    """إثبات البوابة: الملف بيتكتب أول مرة، والرقم الأقل في أي عدّاد بيفشل، والمساوي واللي فوقه بيعدّوا.

    Proving the gate: the file is written on the first run, a lower number in either counter fails,
    and equal or higher passes.
    """
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        floor = root / "coverage-floor.json"
        report = root / "report.xml"

        def run(line_covered, line_missed, branch_covered, branch_missed):
            report.write_text(
                '<?xml version="1.0" encoding="UTF-8"?>\n'
                '<report name="maat">'
                f'<counter type="LINE" missed="{line_missed}" covered="{line_covered}"/>'
                f'<counter type="BRANCH" missed="{branch_missed}" covered="{branch_covered}"/>'
                '</report>',
                encoding="utf-8",
            )
            with contextlib.redirect_stdout(io.StringIO()):
                return main(["--xml", str(report), "--floor", str(floor)])

        problems = []
        # ٦٠٪ أسطر و٥٠٪ فروع: نفس الأرقام في كل نداء إلا اللي بيتغيّر عن قصد.
        # 60% lines and 50% branches: the same numbers in every call except the one changed on purpose.
        if run(60, 40, 50, 50) != 1:
            problems.append("first run with no floor file should fail so the file gets committed")
        if not floor.exists():
            problems.append("first run did not write the floor file")
        else:
            written = json.loads(floor.read_text(encoding="utf-8"))
            if written.get("line") != 60.0 or written.get("branch") != 50.0:
                problems.append("the written floor is not today's numbers")
        if run(60, 40, 50, 50) != 0:
            problems.append("numbers equal to the floor should pass")
        if run(59, 41, 50, 50) != 1:
            problems.append("a line number below the floor should fail")
        if run(60, 40, 49, 51) != 1:
            problems.append("a branch number below the floor should fail")
        if run(61, 39, 51, 49) != 0:
            problems.append("numbers above the floor should pass")
        floor.write_text('{"line": 60.0}', encoding="utf-8")
        if run(61, 39, 51, 49) != 1:
            problems.append("a floor file with no branch key should fail instead of passing")
        floor.write_text("{not json", encoding="utf-8")
        if run(61, 39, 51, 49) != 1:
            problems.append("an unreadable floor file should fail instead of passing")

        for problem in problems:
            print(f"self-test failed: {problem}")
        if not problems:
            print("self-test ok: the floor is written once, a lower number in either counter fails, equal and higher pass")
        return 1 if problems else 0


if __name__ == "__main__":
    if "--self-test" in sys.argv[1:]:
        sys.exit(self_test())
    sys.exit(main())
