#!/usr/bin/env python3
"""الأرقام المكتوبة في التوثيق بتتحسب من الشجرة نفسها، والفحص بيفشل لو رقم مكتوب مش مطابق:
عدد ملفات الكوتلن وسطورها، وعدد القوانين والمواد والأقسام والتعريفات، وعدد أسئلة فهرس بنك
الأسئلة، ورقم النسخة في progress_tracker.md. و`--apk-dir` بيضيف أحجام الـAPK من ملفات الإصدار
المبنية (بيتشغّل في تشغيل الوسم، اللي هو المكان الوحيد اللي فيه ملفات APK).

Every number in the docs is computed from the tree itself, and the check fails on any number that
does not match: Kotlin files and lines, laws, articles, sections, definitions, the question-bank
index size, and the version in progress_tracker.md. `--apk-dir` adds the APK sizes from the built
release files (it runs in the tag job, the only place where APK files exist).

قواعد العدّ، عشان الرقم يبقى له معنى واحد:
- ملفات الكوتلن: كل `*.kt` تحت `app/src/main`، وسطورها مجموع `wc -l` لكل ملف (نفس أمر الـPR).
- القوانين: ملفات `app/src/main/assets/laws/*.json` اللي مش `intl_*` (المعاهدات مستندات دولية،
  ومش قوانين مصرية)، والمواد مجموع `articles` فيهم، والأقسام عدد قيم `section` المختلفة.
- التعريفات: عدد عناصر `definitions` في `assets/definitions/definitions.json`.
- أسئلة بنك الأسئلة: عدد `entries` في `assets/search/qbank_index.json` (الفهرس، مش الاختبارات).
- حجم الـAPK: بايت ÷ 1024²، برقم عشري واحد، بسماحية ٠٫١ ميجا.

Counting rules, so each number has one meaning:
- Kotlin files: every `*.kt` under `app/src/main`, and their lines are the sum of `wc -l` per file
  (the same command the PR quotes).
- Laws: `app/src/main/assets/laws/*.json` that are not `intl_*` (the treaties are international
  instruments, not Egyptian statutes), their articles summed, and sections are the distinct
  `section` values.
- Definitions: the length of `definitions` in `assets/definitions/definitions.json`.
- Question-bank questions: the length of `entries` in `assets/search/qbank_index.json`.
- APK size: bytes ÷ 1024², one decimal, with a 0.1 MB tolerance.
"""
import argparse
import json
import re
import sys
from pathlib import Path

README = Path("README.md")
TRACKER = Path("progress_tracker.md")
LAWS = Path("app/src/main/assets/laws")
DEFINITIONS = Path("app/src/main/assets/definitions/definitions.json")
QBANK = Path("app/src/main/assets/search/qbank_index.json")
GRADLE = Path("app/build.gradle.kts")
MAIN = Path("app/src/main")

ARABIC_DIGITS = str.maketrans("٠١٢٣٤٥٦٧٨٩", "0123456789")
TO_ARABIC = str.maketrans("0123456789", "٠١٢٣٤٥٦٧٨٩")
APK_TOLERANCE = 0.1


def arabic_int(text):
    return int(text.replace(",", "").translate(ARABIC_DIGITS))


def arabic_text(number, grouping=False):
    text = f"{number:,}" if grouping else str(number)
    return text.translate(TO_ARABIC)


def tree_numbers():
    """الأرقام من الشجرة. The numbers from the tree."""
    kotlin = sorted(MAIN.rglob("*.kt"))
    # نفس `wc -l`: عدد أسطر جديدة في كل ملف، مش عدد الأسطر المنطقية، فالسطر الأخير من غير
    # newline مايتعدش — وهو اللي `git ls-files ... | xargs cat | wc -l` بيطلعه بالحرف.
    # The same as `wc -l`: newlines per file, not logical lines, so a last line without a newline is
    # not counted — exactly what `git ls-files ... | xargs cat | wc -l` prints.
    lines = sum(p.read_bytes().count(b"\n") for p in kotlin)
    laws = 0
    articles = 0
    sections = set()
    for path in sorted(LAWS.glob("*.json")):
        if path.name.startswith("intl_"):
            continue
        data = json.loads(path.read_text(encoding="utf-8"))
        laws += 1
        articles += len(data.get("articles") or [])
        if data.get("section"):
            sections.add(data["section"])
    definitions = len(json.loads(DEFINITIONS.read_text(encoding="utf-8")).get("definitions") or [])
    questions = len(json.loads(QBANK.read_text(encoding="utf-8")).get("entries") or [])
    code = int(re.search(r"versionCode\s*=\s*(\d+)", GRADLE.read_text(encoding="utf-8")).group(1))
    return {
        "kotlin_files": len(kotlin),
        "kotlin_lines": lines,
        "laws": laws,
        "articles": articles,
        "sections": len(sections),
        "definitions": definitions,
        "questions": questions,
        "version_code": code,
    }


def apk_sizes(directory):
    """أحجام الـAPK بالميجا لكل معمارية. Each ABI's APK size in MB."""
    out = {}
    for path in sorted(Path(directory).glob("*.apk")):
        for abi in ("arm64-v8a", "armeabi-v7a", "universal"):
            if abi in path.name:
                out[abi] = round(path.stat().st_size / (1024 * 1024), 1)
    return out


def check_readme(text, n, write=False):
    problems = []
    updated = text
    patterns = [
        (
            r"(\d+) laws and ([\d,]+) articles across (\d+) sections",
            f"{n['laws']} laws and {n['articles']:,} articles across {n['sections']} sections",
            lambda m: (int(m.group(1)), int(m.group(2).replace(",", "")), int(m.group(3))),
            (n["laws"], n["articles"], n["sections"]),
            "laws / articles / sections",
        ),
        (
            r"(\d+) (?:\*\*)?Kotlin files(?:\*\*)? and ([\d,]+) lines under `app/src/main`",
            f"{n['kotlin_files']} **Kotlin files** and {n['kotlin_lines']:,} lines under `app/src/main`",
            lambda m: (int(m.group(1)), int(m.group(2).replace(",", ""))),
            (n["kotlin_files"], n["kotlin_lines"]),
            "Kotlin files / lines",
        ),
    ]
    for pattern, replacement, parse, expected, label in patterns:
        found = re.findall(pattern, text)
        if len(found) != 1:
            problems.append(f"README.md should carry the {label} once as '{pattern}', found {len(found)}")
            continue
        if parse(re.match(pattern, re.search(pattern, text).group(0))) != expected:
            if write:
                updated = re.sub(pattern, replacement, updated, count=1)
            else:
                problems.append(
                    f"README.md says {label} = {found[0]}, the tree has {expected} "
                    f"(run: python3 tools/check-doc-numbers.py --write)"
                )
    return problems, updated


def check_tracker(text, n, write=False):
    problems = []
    updated = text
    # سطر المحتوى بالعربي: ٣٢ قانونًا، و٥٦٣٠ مادة، و١٢ قسمًا، و٤٢ تعريفًا.
    arabic = re.search(r"([٠-٩]+) قانونًا، و([٠-٩]+) مادة، و([٠-٩]+) قسمًا، و([٠-٩]+) تعريفًا", text)
    if not arabic:
        problems.append("progress_tracker.md has no Arabic content line with laws, articles, sections and definitions")
    elif (arabic_int(arabic.group(1)), arabic_int(arabic.group(2)), arabic_int(arabic.group(3)), arabic_int(arabic.group(4))) != (
        n["laws"], n["articles"], n["sections"], n["definitions"]
    ):
        if write:
            updated = re.sub(
                r"([٠-٩]+) قانونًا، و([٠-٩]+) مادة، و([٠-٩]+) قسمًا، و([٠-٩]+) تعريفًا",
                f"{arabic_text(n['laws'])} قانونًا، و{arabic_text(n['articles'])} مادة، و"
                f"{arabic_text(n['sections'])} قسمًا، و{arabic_text(n['definitions'])} تعريفًا",
                updated,
                count=1,
            )
        else:
            problems.append(
                "progress_tracker.md's Arabic content line says "
                f"{arabic.group(0)}, the tree has {n['laws']} laws, {n['articles']} articles, "
                f"{n['sections']} sections and {n['definitions']} definitions"
            )
    english = re.search(r"(\d+) laws, ([\d,]+) articles, (\d+) sections and (\d+) definitions", text)
    if not english:
        problems.append("progress_tracker.md has no English content line with laws, articles, sections and definitions")
    elif (int(english.group(1)), int(english.group(2).replace(",", "")), int(english.group(3)), int(english.group(4))) != (
        n["laws"], n["articles"], n["sections"], n["definitions"]
    ):
        if write:
            updated = re.sub(
                r"(\d+) laws, ([\d,]+) articles, (\d+) sections and (\d+) definitions",
                f"{n['laws']} laws, {n['articles']:,} articles, {n['sections']} sections and "
                f"{n['definitions']} definitions",
                updated,
                count=1,
            )
        else:
            problems.append(f"progress_tracker.md's English content line says {english.group(0)}, which is not the tree")
    # فهرس بنك الأسئلة.
    q_ar = re.search(r"فهرس بنك الأسئلة: ([٠-٩,]+) سؤالًا", text)
    if not q_ar:
        problems.append("progress_tracker.md has no Arabic question-index line")
    elif arabic_int(q_ar.group(1)) != n["questions"]:
        if write:
            updated = re.sub(
                r"فهرس بنك الأسئلة: [٠-٩,]+ سؤالًا",
                f"فهرس بنك الأسئلة: {arabic_text(n['questions'], grouping=True)} سؤالًا",
                updated,
                count=1,
            )
        else:
            problems.append(f"progress_tracker.md says {q_ar.group(0)}, the index has {n['questions']} entries")
    q_en = re.search(r"Question-bank index: ([\d,]+) questions", text)
    if not q_en:
        problems.append("progress_tracker.md has no English question-index line")
    elif int(q_en.group(1).replace(",", "")) != n["questions"]:
        if write:
            updated = re.sub(
                r"Question-bank index: [\d,]+ questions",
                f"Question-bank index: {n['questions']:,} questions",
                updated,
                count=1,
            )
        else:
            problems.append(f"progress_tracker.md says {q_en.group(0)}, the index has {n['questions']} entries")
    # رقم النسخة: كل ذكر لـvNN في الملف لازم يساوي versionCode، مش الأول بس.
    # The version: every vNN in the file must equal versionCode, not only the first one.
    versions = re.findall(r"\bv(\d+)\b", text)
    if not versions:
        problems.append("progress_tracker.md does not name a version")
    else:
        stale = sorted({v for v in versions if int(v) != n["version_code"]})
        if stale:
            if write:
                updated = re.sub(r"\bv(\d+)\b", f"v{n['version_code']}", updated)
            else:
                problems.append(
                    f"progress_tracker.md says v{', v'.join(stale)}, app/build.gradle.kts has versionCode {n['version_code']}"
                )
    return problems, updated


def check_apks(text, sizes):
    """حجم كل ملف APK مذكور في README لازم يطابق الملف المبني، والملف اللي الريلز بتنزّله لازم يكون مذكور.

    Every APK size the README states must match the built file, and the file the release actually
    carries must be one of them. الريلز بقت تنزّل ملف واحد (universal) بدل ملف لكل معمارية، فالفحص
    ما بقاش بيفترض تلاتة.
    """
    problems = []
    found = dict(re.findall(r"`app-([a-z0-9-]+)-release\.apk` \((\d+\.\d) MB\)", text))
    if not found:
        problems.append("README.md states no APK size as `app-<abi>-release.apk` (N.N MB)")
        return problems
    for abi, said in found.items():
        actual = sizes.get(abi)
        if actual is None:
            problems.append(f"no built APK for {abi} in the release directory")
        elif abs(float(said) - actual) > APK_TOLERANCE:
            problems.append(f"README.md says {abi} is {said} MB, the built file is {actual} MB")
    if "universal" in sizes and "universal" not in found:
        problems.append("README.md does not state the size of the universal APK the release carries")
    return problems


def self_test():
    """رقم قديم لازم يفشل، والصح لازم يعدّي. A stale number must fail and the right one must pass."""
    n = {
        "kotlin_files": 281,
        "kotlin_lines": 42739,
        "laws": 32,
        "articles": 5630,
        "sections": 12,
        "definitions": 42,
        "questions": 8309,
        "version_code": 44,
    }
    good_readme = "32 laws and 5,630 articles across 12 sections, 281 Kotlin files and 42,739 lines under `app/src/main`"
    problems, _ = check_readme(good_readme, n)
    if problems:
        raise SystemExit("self-test: the right README numbers were rejected: " + "; ".join(problems))
    stale_readme = "32 laws and 5,630 articles across 12 sections, 196 files and 34,288 lines under `app/src/main`"
    problems, _ = check_readme(stale_readme, n)
    if not problems:
        raise SystemExit("self-test: a stale README number passed, so the check proves nothing")
    good_tracker = (
        "v44: ٣٢ قانونًا، و٥٦٣٠ مادة، و١٢ قسمًا، و٤٢ تعريفًا.\n"
        "32 laws, 5,630 articles, 12 sections and 42 definitions.\n"
        "فهرس بنك الأسئلة: ٨٣٠٩ سؤالًا\n"
        "Question-bank index: 8,309 questions\n"
    )
    problems, _ = check_tracker(good_tracker, n)
    if problems:
        raise SystemExit("self-test: the right tracker numbers were rejected: " + "; ".join(problems))
    stale_tracker = good_tracker.replace("v44", "v29").replace("٥٦٣٠", "٤٠٠٠")
    problems, _ = check_tracker(stale_tracker, n)
    if len(problems) < 2:
        raise SystemExit("self-test: stale tracker numbers passed, so the check proves nothing")
    print("self-test: stale numbers fail, right numbers pass")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--write", action="store_true", help="صلّح الأرقام في الملفين / fix both files")
    parser.add_argument("--self-test", action="store_true")
    parser.add_argument("--apk-dir", help="مجلد الـAPK المبني / the built APK directory")
    args = parser.parse_args()
    if args.self_test:
        self_test()
        return 0
    n = tree_numbers()
    problems = []
    for path, checker in ((README, check_readme), (TRACKER, check_tracker)):
        text = path.read_text(encoding="utf-8")
        found, updated = checker(text, n, write=args.write)
        problems += found
        if args.write and updated != text:
            path.write_text(updated, encoding="utf-8")
            print(f"{path}: numbers updated from the tree")
    if args.apk_dir:
        sizes = apk_sizes(args.apk_dir)
        if not sizes:
            problems.append(f"no APK files in {args.apk_dir}")
        else:
            problems += check_apks(README.read_text(encoding="utf-8"), sizes)
    if problems:
        for problem in problems:
            print("::error::" + problem)
        return 1
    print(
        "docs match the tree: "
        f"{n['kotlin_files']} Kotlin files / {n['kotlin_lines']} lines, "
        f"{n['laws']} laws / {n['articles']} articles / {n['sections']} sections / "
        f"{n['definitions']} definitions, {n['questions']} indexed questions, v{n['version_code']}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
