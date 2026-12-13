#!/usr/bin/env python3
"""بوابة تقرير التستات: التقرير موجود، وفيه عدّاد اختبارات مقروء، والعدّاد مش صفر.

The test report gate: the report is there, it carries a readable test counter, and the counter is
not zero.

    python3 tools/check-test-report.py app/build/reports/tests/testDebugUnitTest/index.html

خطوة التستات بقت تفشّل البناء لو gradle فشل، بس سكوت gradle لوحده مش دليل: تشغيل من غير تقرير، أو
بتقرير فيه صفر اختبار، بيعدّي أخضر وما بيثبتش حاجة. الخطوة دي بتقفل الباب ده: التقرير اللي
الـartifact بيترفع منه لازم يكون موجود وفيه اختبارات اتنفذت فعلًا.

The test step now fails the build when gradle fails, but gradle's silence on its own is not proof: a
run with no report, or a report with zero tests, goes green and proves nothing. This step closes
that door: the report the artifact is uploaded from has to exist and to say tests actually ran.
"""

import re
import sys
from pathlib import Path

# عدّاد الاختبارات في تقرير Gradle: صندوق `id="tests"` وأول عدّاد جواه.
# The test counter in Gradle's report: the `id="tests"` box and the first counter inside it.
COUNTER = re.compile(r'id="tests".*?<div class="counter">(\d+)</div>', re.S)

DEFAULT_REPORT = "app/build/reports/tests/testDebugUnitTest/index.html"

# أرقام وقت شاشة السوابق اللي اختبار CassationTimingTest بيطبعها. Gradle بيحفظ الـstdout في ملف
# الـXML لكل كلاس، والخطوة دي بتطلعه في اللوج عشان الرقم يبقى مقروء من غير ما نفتح artifact.
# The case-law screen's timings, printed by CassationTimingTest. Gradle keeps each class's stdout in
# its XML result file, and this step lifts the line into the log so the number is readable without
# opening an artifact.
RESULTS = Path("app/build/test-results/testDebugUnitTest")
TIMING = re.compile(r"CASES_TIMING[^\n<]*")


def print_timings():
    """بيطبع سطور CASES_TIMING لو موجودة، ومابيفشلش لو مش موجودة."""
    """Prints any CASES_TIMING lines, and never fails when there are none."""
    for result in sorted(RESULTS.glob("*.xml")):
        try:
            text = result.read_text(encoding="utf-8", errors="replace")
        except OSError:
            continue
        for line in TIMING.findall(text):
            print(line)


def main(argv):
    report = Path(argv[1] if len(argv) > 1 else DEFAULT_REPORT)
    if not report.is_file():
        print("::error::unit-test-report is missing: %s was not written" % report)
        return 1
    found = COUNTER.search(report.read_text(encoding="utf-8", errors="replace"))
    if found is None:
        print("::error::no test counter in %s, so the report proves nothing" % report)
        return 1
    tests = int(found.group(1))
    print("tests executed: %d" % tests)
    print_timings()
    if tests == 0:
        print("::error::the report says 0 tests ran, so a green run would prove nothing")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
