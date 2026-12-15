#!/usr/bin/env python3
"""يفحص ملفات القوانين في assets/laws: بنية سليمة، أعداد متسقة، تكرار، وآثار استخراج من الـPDF.

الفحص بنيوي بس: بيقرا الملفات ويطلع تقرير، ومابيعدّلش ولا حرف. أي عيب في النص القانوني نفسه
بيتسجل للبشري اللي يصلحه، والأداة مابتصلحش لوحدها.

Checks the law files in assets/laws: valid structure, consistent counts, duplicates, and artifacts
left behind by PDF extraction. It reads and reports; it never edits a file and never fixes anything
on its own.

الاستخدام / Usage:
    python3 tools/check-laws.py                      # تقرير للناس
    python3 tools/check-laws.py --json               # نفس التقرير للآلة
    python3 tools/check-laws.py --strict             # التحذيرات كمان بتفشّل
    python3 tools/check-laws.py --max-age-months 6   # عمر أقدم تاريخ تحقق مقبول
    python3 tools/check-laws.py --baseline tools/check-laws-baseline.json
                                                     # استثناءات مكتوبة ومرئية، كل واحد بسبب
    python3 tools/check-laws.py --self-test          # يتأكد إن الحارس بيفشل أي خطأ جديد

كود الخروج: 0 سليم أو تحذيرات بس، 1 فيه أخطاء (أو تحذيرات مع --strict)، 2 خطأ في الاستخدام.
Exit code: 0 clean or warnings only, 1 errors (or warnings under --strict), 2 usage error.

الاستثناءات (--baseline) مش قايمة سماح صامتة: كل استثناء بيطابق ملف ومادة وجزء من نص الرسالة،
وبيطبع في اللوج مع سببه، ولو بقى مش لاقي الخطأ بتاعه بيطلع تحذير عشان يتشال. أي خطأ جديد
مش مذكور بيرجّع 1 ويفشّل الرن.
A baseline is not a silent allowlist: every entry matches one file, one article and a fragment of the
message, it is printed with its reason, and it warns when it stops matching so it gets removed. Any
new error that is not listed returns 1 and fails the run.
"""
import argparse
import datetime
import json
import os
import re
import sys
import unicodedata

# الحقول اللي كل ملف قانون لازم تكون فيه، ونوعها. / The keys every law file must carry, and their type.
REQUIRED = {
    "law_id": str,
    "law_title": str,
    "instrument": str,
    "section": str,
    "section_order": int,
    "hierarchy_level": int,
    "hierarchy_label": str,
    "last_updated": str,
    "total_articles": int,
    "source_url": str,
    "source_official": int,
    "last_verified_at": str,
    "status_line": str,
    "status_warn": (int, bool),
    "notices": list,
    "verification": str,
    "articles": list,
}
OPTIONAL = {"source_note": str}
ARTICLE_REQUIRED = {"article_number": str, "chapter": str, "text": str}

# آثار الاستخراج اللي معناها إن النص اتنسخ من صفحة مطبوعة مش من نص قانوني.
# Extraction artifacts that mean the text came from a printed page, not from legal text.
PAGE_ARTIFACTS = [
    (re.compile(r"بالصفحة\s*[0-9٠-٩]+"), "إشارة لرقم صفحة مطبوعة / page reference"),
    (re.compile(r"صفحة\s*[0-9٠-٩]+\s*من"), "إشارة لصفحة داخل النص / page range inside the text"),
    (re.compile(r"منشور بالصفحة"), "إحالة لصفحة الطبعة / reference to the printed page"),
    (re.compile(r"https?://|www\."), "رابط جوه نص مادة / URL inside article text"),
    (re.compile("\ufffd"), "حرف بديل (نص مش مقروء) / replacement character"),
]
# علامات أضعف: بتتسجل تحذير مش خطأ، لأنها ممكن تبقى نص قانوني سليم.
# Weaker signs: warnings, not errors, because the same shape can be sound legal text.
WEAK_ARTIFACTS = [
    (re.compile(r"\.{3,}"), "نقط متكررة / repeated dots"),
]
ARABIC_LETTER = re.compile(r"[\u0621-\u064A]")
LATIN_LETTER = re.compile(r"[A-Za-z]")
ISO_DATE = re.compile(r"^\d{4}(-\d{2}(-\d{2})?)?$")

# نص المادة اللي بيتكرر عبر مواد كتير وده طبيعي: المواد الملغاة.
# Article text that repeats across many articles and is normal: repealed articles.
PLACEHOLDER = re.compile(r"^(ملغاة|ملغاه|ملغى|منسوخة|منسوخ|ساري|سارية|لا شيء)[\s.،]*$")


def norm(text):
    """تطبيع خفيف للمقارنة: من غير تشكيل ولا مسافات زيادة. / Light normalization for comparison."""
    text = unicodedata.normalize("NFKD", text)
    text = "".join(c for c in text if not unicodedata.combining(c))
    return re.sub(r"\s+", " ", text).strip()


def parse_date(value):
    """تاريخ ISO أو جزء منه، أو None لو مش مقروء. / An ISO date or its year, or None."""
    if not value or not ISO_DATE.match(value):
        return None
    try:
        if len(value) == 4:
            return datetime.date(int(value), 1, 1)
        if len(value) == 7:
            return datetime.date(int(value[:4]), int(value[5:7]), 1)
        return datetime.date.fromisoformat(value)
    except ValueError:
        return None


class Report:
    def __init__(self):
        self.issues = []
        # مواد بنص فاضي ومعاها سبب مكتوب: مش أخطاء، بس بتتعد عشان تبان في الملخص.
        # Articles with no text but a written reason: not errors, counted so they show in the summary.
        self.documented = []

    def add(self, level, where, message):
        self.issues.append({"level": level, "where": where, "message": message})

    def error(self, where, message):
        self.add("error", where, message)

    def warn(self, where, message):
        self.add("warning", where, message)

    def count(self, level):
        return sum(1 for i in self.issues if i["level"] == level)

    def apply_baseline(self, entries):
        """الأخطاء المذكورة في الاستثناءات بتتحول «معروفة» ومابتوقفش الرن، وكل واحدة بتتطبع بسببها.

        Known exceptions stop failing the run, and each one is printed with its written reason. A
        single entry covers a single issue: once it matches, it cannot match a second one.
        """
        used = [False] * len(entries)
        for issue in self.issues:
            if issue["level"] != "error":
                continue
            for index, entry in enumerate(entries):
                if used[index] or not baseline_matches(issue, entry):
                    continue
                used[index] = True
                issue["level"] = "known"
                issue["reason"] = entry.get("reason", "")
                break
        for index, entry in enumerate(entries):
            if not used[index]:
                self.warn("baseline",
                          "استثناء مكتوب ومش لاقي الخطأ بتاعه، فاشيله من الملف / baseline entry matches nothing: "
                          "%s مادة %s — «%s»" % (entry.get("file", "?"), entry.get("article", "?"),
                                                  entry.get("message", "")))
        return sum(used)


def baseline_matches(issue, entry):
    """الاستثناء بيطابق ملف ومادة وجزء من نص الرسالة، فمش بيغطي خطأ تاني في نفس المادة.

    An entry matches a file, an article and a fragment of the message, so it cannot quietly cover a
different error on the same article.
    """
    where = issue.get("where", "")
    file_name = entry.get("file") or ""
    if not file_name or not where.startswith(file_name):
        return False
    article = entry.get("article")
    if article:
        # «مادة 42» ما تطابقش «مادة 420»: الرقم بيتقفل على حدوده.
        # "article 42" must not match "article 420": the number is matched on its own boundary.
        if not re.search(r"مادة %s(?!\d)" % re.escape(str(article)), where):
            return False
    elif "مادة" in where:
        # استثناء على مستوى الملف ما يغطّيش خطأ جوه مادة معينة.
        # A file-level entry does not cover an error inside one article.
        return False
    fragment = entry.get("message") or ""
    return bool(fragment) and fragment in issue.get("message", "")


def check_file(path, report, today, max_age_months):
    name = os.path.basename(path)
    raw = open(path, "rb").read()
    if raw.startswith(b"\xef\xbb\xbf"):
        report.error(name, "الملف بيبدأ بـBOM / file starts with a BOM")
    try:
        text = raw.decode("utf-8")
    except UnicodeDecodeError as e:
        report.error(name, "مش UTF-8 / not valid UTF-8: %s" % e)
        return
    try:
        law = json.loads(text)
    except json.JSONDecodeError as e:
        report.error(name, "JSON مكسور / broken JSON: %s" % e)
        return
    if not isinstance(law, dict):
        report.error(name, "الجذر مش كائن JSON / the root is not a JSON object")
        return

    for key, kind in REQUIRED.items():
        if key not in law:
            report.error(name, "حقل ناقص / missing key: %s" % key)
        elif not isinstance(law[key], kind):
            report.error(name, "نوع غلط للحقل %s: متوقع %s / wrong type for %s" %
                         (key, kind.__name__, key))
    for key in law:
        if key not in REQUIRED and key not in OPTIONAL:
            report.warn(name, "حقل مش معروف / unknown key: %s" % key)

    stem = os.path.splitext(name)[0]
    if isinstance(law.get("law_id"), str) and law["law_id"] != stem:
        report.warn(name, "law_id مختلف عن اسم الملف: %s / law_id differs from the file name"
                    % law["law_id"])

    url = law.get("source_url")
    if isinstance(url, str) and url and not url.startswith("https://"):
        report.error(name, "source_url مش https / source_url is not https: %s" % url)
    if "source_note" not in law:
        report.warn(name, "مفيش source_note / no source_note")

    verified_raw = law.get("last_verified_at")
    verified = parse_date(verified_raw) if isinstance(verified_raw, str) else None
    if isinstance(verified_raw, str):
        if not verified_raw.strip():
            pass  # التحذير بيتكتب تحت لو النص «ساري»، عشان ما يتكررش مرتين.
        elif verified is None:
            report.error(name, "تاريخ التحقق مش مقروء: %s / unreadable last_verified_at" % verified_raw)
    updated_raw = law.get("last_updated")
    if isinstance(updated_raw, str) and updated_raw.strip() and parse_date(updated_raw) is None:
        report.warn(name, "last_updated مش مقروء: %s / unreadable last_updated" % updated_raw)

    # «ساري» في status_line معناها النص نافذ دلوقتي؛ لو تاريخ التحقق قديم أو مفيش، ده تحذير.
    # "ساري" in status_line means the text is in force; an old or missing verification date is a warning.
    status_line = law.get("status_line") if isinstance(law.get("status_line"), str) else ""
    in_force = "ساري" in status_line or "سارية" in status_line
    if in_force:
        if verified is None:
            report.warn(name, "مكتوب عليها «ساري» ومفيش تاريخ تحقق / marked in force with no verification date")
        else:
            months = (today.year - verified.year) * 12 + (today.month - verified.month)
            if months > max_age_months:
                report.warn(name, "«ساري» وآخر تحقق من %d شهر / in force, last verified %d months ago"
                            % (months, months))

    notices = law.get("notices")
    if isinstance(notices, list) and any(not isinstance(n, str) for n in notices):
        report.error(name, "notices فيها عنصر مش نص / notices has a non-string entry")
    status_warn = law.get("status_warn")
    if isinstance(status_warn, bool):
        pass
    elif isinstance(status_warn, int) and status_warn in (0, 1):
        pass
    else:
        report.warn(name, "status_warn بقيمة غير متوقعة: %r / unexpected status_warn" % (status_warn,))

    articles = law.get("articles")
    if not isinstance(articles, list):
        return
    declared = law.get("total_articles")
    if isinstance(declared, int) and declared != len(articles):
        report.error(name, "total_articles بيقول %d والموجود %d / declared %d, found %d"
                     % (declared, len(articles), declared, len(articles)))
    if not articles:
        report.error(name, "مفيش مواد خالص / no articles at all")

    numbers = {}
    seen_text = {}
    for position, article in enumerate(articles):
        where = "%s [%d]" % (name, position)
        if not isinstance(article, dict):
            report.error(where, "المادة مش كائن JSON / article is not an object")
            continue
        for key, kind in ARTICLE_REQUIRED.items():
            if key not in article:
                report.error(where, "حقل ناقص في المادة / missing key: %s" % key)
            elif not isinstance(article[key], kind):
                report.error(where, "نوع غلط في المادة للحقل %s / wrong type for %s" % (key, key))
        number = article.get("article_number")
        body = article.get("text")
        if not isinstance(number, str) or not number.strip():
            report.error(where, "رقم مادة فاضي / empty article number")
            number = "<بلا رقم>"
        else:
            number = number.strip()
            if number in numbers:
                report.error(where, "رقم مادة مكرر: %s (كمان في [%d]) / duplicate article number"
                             % (number, numbers[number]))
            else:
                numbers[number] = position
        if not isinstance(body, str):
            continue
        stripped = body.strip()
        if not stripped:
            # مادة بنص فاضي ومعاها سبب مكتوب (marker أو note) مش عيب: ده قرار موثّق في الملف.
            # An article with no text but a written reason (marker or note) is not a defect: it is a documented decision.
            reason = ""
            for key in ("marker", "note"):
                value = article.get(key)
                if isinstance(value, str) and value.strip():
                    reason = value.strip()
                    break
            if reason:
                report.documented.append("%s مادة %s" % (name, number))
            else:
                report.error("%s مادة %s" % (name, number), "نص فاضي من غير سبب مكتوب / empty text with no written reason")
            continue
        if not ARABIC_LETTER.search(stripped) and not LATIN_LETTER.search(stripped):
            # نص من غير أي حرف عربي أو لاتيني مش نص قانوني، أيًّا كانت لغته.
            # Text with no Arabic or Latin letter at all is not legal text in any language.
            report.error("%s مادة %s" % (name, number), "مفيش حرف عربي في النص / no Arabic letter in the text")
        artifacts = []
        for pattern, message in PAGE_ARTIFACTS:
            hit = pattern.search(stripped)
            if hit:
                artifacts.append("%s: «%s»" % (message, hit.group(0)))
        if artifacts:
            # سطر واحد للمادة، مش سطر لكل نمط، عشان الجملة الواحدة ما تتكررش تلات مرات.
            # One line per article, not one per pattern, so a single sentence is not reported three times.
            report.error("%s مادة %s" % (name, number), " | ".join(artifacts))
        for pattern, message in WEAK_ARTIFACTS:
            hit = pattern.search(stripped)
            if hit:
                report.warn("%s مادة %s" % (name, number), "%s: «%s»" % (message, hit.group(0)))
        # النص الطويل اللي بيتكرر حرف بحرف جوه نفس القانون مش طبيعي؛ القصير زي «ملغاة» طبيعي.
        # Long text repeated verbatim inside one law is not normal; short text like «ملغاة» is.
        key = norm(stripped)
        if len(key) > 120 and not PLACEHOLDER.match(key):
            if key in seen_text:
                report.warn("%s مادة %s" % (name, number),
                            "نفس نص المادة %s حرف بحرف / same text as article %s"
                            % (seen_text[key], seen_text[key]))
            else:
                seen_text[key] = number


def load_baseline(path):
    """بيقرا ملف الاستثناءات المكتوبة. الملف مفيهوش قايمة known = خطأ في الاستخدام، مش سماح.

    Reads the written exceptions file. A file without a `known` list is a usage error, not a pass.
    """
    with open(path, encoding="utf-8") as handle:
        data = json.load(handle)
    known = data.get("known")
    if not isinstance(known, list):
        raise ValueError("baseline: مفيش قايمة known / no known list")
    return known


def run_check(directory, baseline_entries, strict, max_age_months, today, as_json=False):
    """بيفحص مجلد ويرجّع (كود الخروج، التقرير، عدد الملفات). / Checks a directory, returns (code, report, files)."""
    files = sorted(os.path.join(directory, n) for n in os.listdir(directory) if n.endswith(".json"))
    if not files:
        print("::error::مفيش ملفات json في %s / no json files" % directory)
        return 2, None, 0

    report = Report()
    for path in files:
        try:
            check_file(path, report, today, max_age_months)
        except Exception as e:  # ملف بيفشل الفحص نفسه، مش بيفشّل الأداة
            report.error(os.path.basename(path), "الفحص نفسه وقع: %s / the check itself failed: %s"
                         % (type(e).__name__, e))

    known = report.apply_baseline(baseline_entries) if baseline_entries else 0
    errors = report.count("error")
    warnings = report.count("warning")

    if as_json:
        print(json.dumps({
            "files": len(files),
            "errors": errors,
            "warnings": warnings,
            "known_exceptions": known,
            "documented_empty": len(report.documented),
            "issues": report.issues,
        }, ensure_ascii=False, indent=2))
    else:
        for issue in report.issues:
            if issue["level"] == "known":
                # الاستثناء بيتطبع في اللوج بسبب مكتوب، مش بيتشال من التقرير.
                # A known exception is printed with its written reason; it is never dropped from the report.
                print("::notice::%s: %s — استثناء معروف: %s"
                      % (issue["where"], issue["message"], issue.get("reason", "")))
            else:
                print("%s%s: %s" % ("::error::" if issue["level"] == "error" else "::warning::",
                                    issue["where"], issue["message"]))
        print()
        print("اتفحص %d ملف. أخطاء: %d. تحذيرات: %d. استثناءات معروفة: %d. مواد بنص فاضي ومعاها سبب: %d."
              % (len(files), errors, warnings, known, len(report.documented)))
        print("Checked %d files. Errors: %d. Warnings: %d. Known exceptions: %d. "
              "Empty articles with a written reason: %d."
              % (len(files), errors, warnings, known, len(report.documented)))

    if errors or (strict and warnings):
        return 1, report, len(files)
    return 0, report, len(files)


def self_test():
    """بيتأكد إن الحارس بيفشّل أي خطأ جديد، وإن الاستثناء بيغطي المذكور بس.

    Proves the gate fails on any new error: a clean file passes, a new page artifact fails, a written
    exception covers only the error it names, and an unrelated exception does not hide anything.
    """
    import tempfile

    def fixture(article_text):
        return {
            "law_id": "fixture", "law_title": "قانون اختبار", "instrument": "قانون",
            "section": "قانون عام", "section_order": 1, "hierarchy_level": 1,
            "hierarchy_label": "قانون", "last_updated": "2026", "total_articles": 1,
            "source_url": "https://example.invalid/law", "source_official": 1,
            "source_note": "ملف اختبار", "last_verified_at": "2026-12-15",
            "status_line": "ساري", "status_warn": False, "notices": [],
            "verification": "نص اختبار",
            "articles": [{"article_number": "1", "chapter": "", "text": article_text}],
        }

    clean = fixture("تنص المادة على أن المحكمة تفصل في الدعوى بعد سماع الطرفين.")
    dirty = fixture("لسنة 1962 ومنشور بالصفحة 124 من هذا الكتاب.")
    matching = {"file": "fixture.json", "article": "1", "message": "إشارة لرقم صفحة مطبوعة",
                "reason": "استثناء الاختبار"}
    unrelated = {"file": "fixture.json", "article": "1", "message": "مفيش حرف عربي",
                 "reason": "استثناء الاختبار"}
    other_article = {"file": "fixture.json", "article": "42", "message": "إشارة لرقم صفحة مطبوعة",
                     "reason": "استثناء الاختبار"}

    failures = []

    def run_case(name, body, baseline, expected):
        with tempfile.TemporaryDirectory() as root:
            laws = os.path.join(root, "laws")
            os.makedirs(laws)
            with open(os.path.join(laws, "fixture.json"), "w", encoding="utf-8") as handle:
                json.dump(body, handle, ensure_ascii=False)
            code, _, _ = run_check(laws, baseline or [], False, 12, datetime.date(2026, 12, 15))
            if code != expected:
                failures.append("%s: exit %d، متوقع %d / exit %d, expected %d"
                                % (name, code, expected, code, expected))

    run_case("ملف سليم / clean file", clean, None, 0)
    run_case("أثر صفحة جديد / new page artifact", dirty, None, 1)
    run_case("استثناء مطابق / matching exception", dirty, [matching], 0)
    run_case("استثناء على رسالة تانية / exception for another message", dirty, [unrelated], 1)
    run_case("استثناء على مادة تانية / exception for another article", dirty, [other_article], 1)

    if failures:
        for line in failures:
            print("::error::self-test: " + line)
        return 1
    print("self-test: ٥ حالات وكلها صح / 5 cases, all correct")
    return 0


def main():
    parser = argparse.ArgumentParser(add_help=True)
    parser.add_argument("--dir", default="app/src/main/assets/laws")
    parser.add_argument("--json", action="store_true")
    parser.add_argument("--strict", action="store_true")
    parser.add_argument("--max-age-months", type=int, default=12)
    parser.add_argument("--today", default="", help="تاريخ الفحص YYYY-MM-DD (للاختبار)")
    parser.add_argument("--baseline", default="",
                        help="ملف الاستثناءات المكتوبة / the written exceptions file")
    parser.add_argument("--self-test", action="store_true",
                        help="يتأكد إن أي خطأ جديد بيفشّل / prove a new error fails the run")
    args = parser.parse_args()

    if args.self_test:
        return self_test()

    if not os.path.isdir(args.dir):
        print("::error::مفيش مجلد %s / no such directory" % args.dir)
        return 2
    if args.today:
        try:
            today = datetime.date.fromisoformat(args.today)
        except ValueError:
            print("::error::--today مش تاريخ صالح / not a valid date")
            return 2
    else:
        today = datetime.date.today()

    entries = []
    if args.baseline:
        if not os.path.isfile(args.baseline):
            print("::error::مفيش ملف استثناءات %s / no such baseline file" % args.baseline)
            return 2
        try:
            entries = load_baseline(args.baseline)
        except (ValueError, json.JSONDecodeError) as e:
            print("::error::ملف الاستثناءات مش مقروء: %s / unreadable baseline: %s" % (args.baseline, e))
            return 2

    code, _, _ = run_check(args.dir, entries, args.strict, args.max_age_months, today, args.json)
    return code


if __name__ == "__main__":
    sys.exit(main())
