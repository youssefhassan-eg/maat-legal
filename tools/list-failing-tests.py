#!/usr/bin/env python3
"""أسماء التستات اللي وقعت، من ملفات نتيجة JUnit نفسها.

The names of the tests that failed, read from the JUnit result files themselves.

    python3 tools/list-failing-tests.py [app/build/test-results/testDebugUnitTest]

gradle بيكتب ملف XML لكل كلاس فيه نتيجة كل تست. لما خطوة الاختبارات تفشل، السكربت ده بيطبع اسم
الكلاس والميثود ورسالة الفشل في اللوج، وسطر `::error` لكل واحدة فيهم عشان تبان كتعليق على
التشغيل وعلى الـPR من غير ما حد يفتح artifact أو تقرير. السكربت عمره ما يفشّل التشغيل: هو تقرير،
والبوابة هي خطوة الاختبارات نفسها.

gradle writes one XML file per class carrying each test's result. When the test step fails, this
script prints the class, the method and the failure message into the log, plus one `::error` line for
each so they show up as annotations on the run and the pull request without opening an artifact or a
report. The script never fails a run: it is a report, and the gate is the test step itself.
"""

import sys
import xml.etree.ElementTree as ET
from pathlib import Path

DEFAULT_DIR = "app/build/test-results/testDebugUnitTest"


def first_line(text):
    for line in (text or "").splitlines():
        line = line.strip()
        if line:
            return line[:400]
    return ""


def failing(path):
    """(class, method, message) لكل تست وقع في ملف واحد. / (class, method, message) for each failure."""
    try:
        root = ET.parse(path).getroot()
    except ET.ParseError as e:
        yield ("?", path.name, "result file is not readable XML: %s" % e)
        return
    for case in root.iter("testcase"):
        problem = case.find("failure")
        if problem is None:
            problem = case.find("error")
        if problem is None:
            continue
        cls = case.get("classname") or root.get("name") or "?"
        name = case.get("name") or "?"
        message = problem.get("message") or first_line(problem.text) or "failed"
        yield (cls, name, first_line(message))


def main(argv):
    folder = Path(argv[1] if len(argv) > 1 else DEFAULT_DIR)
    files = sorted(folder.glob("*.xml")) if folder.is_dir() else []
    if not files:
        print("no test result files in %s, so no failing test can be named" % folder)
        return 0
    total = 0
    for path in files:
        for cls, name, message in failing(path):
            total += 1
            print("FAILED %s.%s: %s" % (cls, name, message))
            print("::error file=app/src/test/java/%s.kt,title=%s.%s::%s"
                  % (cls.replace(".", "/"), cls.rsplit(".", 1)[-1], name, message))
    if total == 0:
        print("no failing test in %d result files" % len(files))
    else:
        print("failing tests: %d" % total)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
