#!/usr/bin/env python3
"""يقرا عدد اختبارات الـWorker من تشغيل `node --test` نفسه، ويقارنه بالرقم المكتوب في
worker/README.md بالعربي وبالإنجليزي. الافتراضي بيفشل لو الرقم مش مطابق، و`--write` بيصلّحه،
و`--self-test` بيتأكد إن المطابقة بتفشل على رقم قديم فعلاً.

Reads the Worker's test count from a `node --test` run itself and compares it with the number written
in worker/README.md, in Arabic and in English. The default fails on a mismatch, `--write` fixes it,
and `--self-test` proves the comparison does fail on a stale number.

العدّ: السطر `# tests N` في مخرجات node هو العدد اللي عدّاه الـrunner نفسه، مش عدّ من الشجرة، فمافيش
طريقة يبقى الرقم صح في التوثيق وغلط في التشغيل.
Counting rule: the `# tests N` line in node's own output is the count the runner reported, not a count
over the tree, so the documented number cannot disagree with what actually ran.
"""
import argparse
import glob
import re
import subprocess
import sys
import tempfile
from pathlib import Path

README = Path("worker/README.md")
TEST_GLOB = "worker/test/*.test.mjs"
ARABIC = re.compile(r"([٠-٩]+)\s*اختبار")
ENGLISH = re.compile(r"(\d+)\s+tests\b")
DIGITS = {ord(a): ord(b) for a, b in zip("٠١٢٣٤٥٦٧٨٩", "0123456789")}
# node بيطبع السطر بصيغة TAP ("# tests 114") في نسخة و"ℹ tests 114" في التانية حسب الـreporter
# الافتراضي، والاتنين عدد الـrunner نفسه.
# node prints the line as TAP ("# tests 114") on one version and as "ℹ tests 114" on another
# depending on the default reporter, and both are the runner's own count.
TESTS_LINE = re.compile(r"^[#\u2139]\s*tests\s+(\d+)\s*$", re.MULTILINE)


def run_tests():
    """بيشغّل الاختبارات وبيرجّع (العدد، المخرجات). (count, output) from a real run."""
    files = sorted(glob.glob(TEST_GLOB))
    if not files:
        raise SystemExit(f"no test files match {TEST_GLOB}")
    proc = subprocess.run(["node", "--test", *files], capture_output=True, text=True)
    out = proc.stdout + proc.stderr
    match = TESTS_LINE.search(out)
    if not match:
        raise SystemExit("node --test printed no '# tests' line:\n" + out[-2000:])
    if proc.returncode != 0:
        raise SystemExit("node --test failed:\n" + out[-3000:])
    return int(match.group(1)), out


def count_from_log(path):
    """العدد من ملف تشغيل محفوظ. / The count from a saved run's log."""
    out = Path(path).read_text(encoding="utf-8", errors="replace")
    match = TESTS_LINE.search(out)
    if not match:
        raise SystemExit(f"{path} has no '# tests' line")
    return int(match.group(1))


def arabic_to_int(text):
    return int(text.translate(DIGITS))


def check(text, count, write=False):
    """(المشاكل، النص بعد التصليح). (problems, updated text)."""
    problems = []
    updated = text
    arabic = ARABIC.findall(text)
    english = ENGLISH.findall(text)
    if len(arabic) != 1:
        problems.append(f"worker/README.md should say the count once in Arabic, found {len(arabic)}")
    elif arabic_to_int(arabic[0]) != count:
        if write:
            updated = ARABIC.sub(lambda m: f"{str(count).translate(str.maketrans('0123456789', '٠١٢٣٤٥٦٧٨٩'))} اختبار", updated, count=1)
        else:
            problems.append(f"worker/README.md says {arabic[0]} tests in Arabic, the run reported {count}")
    if len(english) != 1:
        problems.append(f"worker/README.md should say the count once in English, found {len(english)}")
    elif int(english[0]) != count:
        if write:
            updated = ENGLISH.sub(f"{count} tests", updated, count=1)
        else:
            problems.append(f"worker/README.md says {english[0]} tests in English, the run reported {count}")
    return problems, updated


def self_test():
    """نص فيه الرقم الصح لازم يعدّي، والقديم لازم يفشل. A right number passes, a stale one fails."""
    good_ar = "١١٤ اختبارًا: ٦٢ لمسارات المكالمات"
    good_en = "114 tests: 62 for the call routes"
    text = good_ar + "\n" + good_en + "\n"
    problems, _ = check(text, 114)
    if problems:
        raise SystemExit("self-test: the right numbers were rejected: " + "; ".join(problems))
    for stale, count in ((text.replace("١١٤", "٤٨"), 114), (text.replace("114", "81"), 114)):
        problems, _ = check(stale, count)
        if not problems:
            raise SystemExit("self-test: a stale number passed, so the check proves nothing")
    # و`--write` بيرجّع الرقم الصح. / And --write puts the right number back.
    problems, fixed = check(text.replace("١١٤", "٤٨").replace("114", "81"), 114, write=True)
    if problems or "١١٤ اختبار" not in fixed or "114 tests" not in fixed:
        raise SystemExit("self-test: --write did not fix the numbers: " + fixed)
    print("self-test: stale numbers fail, right numbers pass, --write fixes them")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--write", action="store_true", help="صلّح الرقم في README / fix the README")
    parser.add_argument("--self-test", action="store_true", help="اتأكد إن الفحص بيفشل على رقم قديم")
    parser.add_argument("--log", help="مخرجات تشغيل محفوظة بدل تشغيل جديد / a saved run's output")
    args = parser.parse_args()
    if args.self_test:
        self_test()
        return 0
    count = count_from_log(args.log) if args.log else run_tests()[0]
    text = README.read_text(encoding="utf-8")
    problems, updated = check(text, count, write=args.write)
    if args.write and updated != text:
        README.write_text(updated, encoding="utf-8")
        print(f"worker/README.md: the count is now {count}")
        return 0
    if problems:
        for problem in problems:
            print("::error::" + problem)
        return 1
    print(f"worker/README.md matches the run: {count} tests")
    return 0


if __name__ == "__main__":
    sys.exit(main())
