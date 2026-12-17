#!/usr/bin/env python3
"""يقرا عدد اختبارات الوحدة وعدد ملفاتها من الشجرة، ويقارنهم بالأرقام المكتوبة في README.
`--write` بيصلّح الأرقام في README، والافتراضي بيفشل لو مش مطابقة، فالسطر ما يقدمش لوحده.
`--self-test` بيتأكد إن المطابقة بتفشل على أرقام قديمة، عشان الحماية نفسها ما تبقاش مكسورة في صمت.

Reads the unit-test count and the test-file count from the tree and compares them with the numbers
written in the README. `--write` fixes the README, the default fails on a mismatch, so the sentence
cannot drift on its own. `--self-test` proves the comparison does fail on stale numbers, so the
guard itself cannot break quietly.

العدّ: كل سطر في app/src/test بينتهي بكلمة @Test في أول السطر (بعد المسافات) هو اختبار، والملف
اللي فيه اختبار واحد على الأقل هو ملف اختبار. ده نفس اللي JUnit بجمعه من الشجرة، والرقم النهائي
اللي بيفضل هو عدّاد تقرير التشغيل نفسه.

Counting rule: every line under app/src/test whose first token is @Test (leading spaces allowed) is
one test, and a file with at least one of them is a test file. That matches what JUnit collects from
the tree; the run's own report counter stays the authority for how many actually executed.
"""
import re
import sys
import tempfile
from pathlib import Path

TEST_DIR = Path("app/src/test")
README = Path("README.md")
TEST_LINE = re.compile(r"^\s*@Test\b")
# السطرين اللي في README بذكروا الرقمين؛ كل واحد لازم يظهر مرة واحدة.
# The two README sentences that carry the numbers; each has to appear exactly once.
PATTERNS = (
    (re.compile(r"(\d+) tests across (\d+) test files"), "{t} tests across {f} test files"),
    (re.compile(r"(\d+) tests in (\d+) test files"), "{t} tests in {f} test files"),
)


def count(test_dir):
    """(عدد الاختبارات، عدد ملفات الاختبار) في الشجرة. (tests, test files) in the tree."""
    tests = 0
    files = 0
    for path in sorted(test_dir.rglob("*.kt")):
        hits = sum(1 for line in path.read_text(encoding="utf-8").splitlines() if TEST_LINE.match(line))
        if hits:
            files += 1
            tests += hits
    return tests, files


def check(text, tests, files, write=False):
    """بيلاقي الأرقام القديمة في نص README، وبيرجّع (المشاكل، النص بعد التصليح)."""
    problems = []
    updated = text
    for pattern, template in PATTERNS:
        found = pattern.findall(text)
        if len(found) != 1:
            problems.append(f"README.md should mention the counts once as '{pattern.pattern}', found {len(found)}")
            continue
        said_tests, said_files = (int(v) for v in found[0])
        if (said_tests, said_files) == (tests, files):
            continue
        if write:
            updated = pattern.sub(template.format(t=tests, f=files), updated)
        else:
            problems.append(
                f"README.md says {said_tests} tests in {said_files} files, the tree has {tests} tests in {files} files "
                f"(run: python3 tools/check-test-counts.py --write)"
            )
    return problems, updated


def self_test():
    """شجرة مصطنعة بأرقام معروفة: لازم تفشل على أرقام قديمة وتعدّي على الصح."""
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        test_dir = root / "app/src/test"
        (test_dir / "deep").mkdir(parents=True)
        (test_dir / "OneTest.kt").write_text("class A {\n    @Test\n    fun a() {}\n    @Test\n    fun b() {}\n}\n", encoding="utf-8")
        (test_dir / "deep" / "TwoTest.kt").write_text("class B {\n\t@Test\n\tfun c() {}\n}\n", encoding="utf-8")
        # ملف مش اختبار: من غير @Test خالص، فمايتعدش.
        (test_dir / "Helper.kt").write_text("object Helper {}\n", encoding="utf-8")

        tests, files = count(test_dir)
        if (tests, files) != (3, 2):
            print(f"::error::self-test counted {tests} tests in {files} files, expected 3 in 2")
            return 1

        stale = "The build runs 726 tests across 97 test files.\nTests run: 726 tests in 97 test files.\n"
        problems, _ = check(stale, tests, files)
        if len(problems) != 2:
            print(f"::error::self-test: stale numbers raised {len(problems)} problems, expected 2")
            return 1

        _, fixed = check(stale, tests, files, write=True)
        problems, _ = check(fixed, tests, files)
        if problems:
            print(f"::error::self-test: the rewritten README still fails: {problems}")
            return 1

        # سطر ناقص: لازم يبان كمان، مش يتعدي في صمت.
        # A missing sentence must be reported too, not silently skipped.
        problems, _ = check("The build runs 3 tests across 2 test files.\n", tests, files)
        if len(problems) != 1:
            print(f"::error::self-test: a missing sentence raised {len(problems)} problems, expected 1")
            return 1

    print("self-test ok: stale numbers fail, corrected numbers pass, a missing sentence is reported")
    return 0


def main():
    args = sys.argv[1:]
    if "--self-test" in args:
        return self_test()

    write = "--write" in args
    tests, files = count(TEST_DIR)
    if not tests:
        print(f"::error::no tests found under {TEST_DIR}")
        return 2

    text = README.read_text(encoding="utf-8")
    problems, updated = check(text, tests, files, write=write)
    if write and updated != text:
        README.write_text(updated, encoding="utf-8")
        print(f"README.md updated: {tests} tests in {files} files")
        return 0
    for problem in problems:
        print("::error::" + problem)
    if not problems:
        print(f"README.md matches the tree: {tests} tests in {files} files")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
