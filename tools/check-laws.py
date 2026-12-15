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

كود الخروج: 0 سليم أو تحذيرات بس، 1 فيه أخطاء (أو تحذيرات مع --strict)، 2 خطأ في الاستخدام.
Exit code: 0 clean or warnings only, 1 errors (or warnings under --strict), 2 usage error.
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
OPTIONAL = {"source_note": str, "language": str}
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
        if not ARABIC_LETTER.search(stripped) and law.get("language") != "en":
            # وثيقة أجنبية معلَّمة language=en نصها مش عربي بطبيعته، فغياب الحرف العربي مش عيب فيها.
            # A foreign document marked language=en is not Arabic by nature, so a missing Arabic
            # letter is not a defect in it.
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


def main():
    parser = argparse.ArgumentParser(add_help=True)
    parser.add_argument("--dir", default="app/src/main/assets/laws")
    parser.add_argument("--json", action="store_true")
    parser.add_argument("--strict", action="store_true")
    parser.add_argument("--max-age-months", type=int, default=12)
    parser.add_argument("--today", default="", help="تاريخ الفحص YYYY-MM-DD (للاختبار)")
    args = parser.parse_args()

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

    files = sorted(os.path.join(args.dir, n) for n in os.listdir(args.dir) if n.endswith(".json"))
    if not files:
        print("::error::مفيش ملفات json في %s / no json files" % args.dir)
        return 2

    report = Report()
    for path in files:
        try:
            check_file(path, report, today, args.max_age_months)
        except Exception as e:  # ملف بيفشل الفحص نفسه، مش بيفشّل الأداة
            report.error(os.path.basename(path), "الفحص نفسه وقع: %s / the check itself failed: %s"
                         % (type(e).__name__, e))

    errors = report.count("error")
    warnings = report.count("warning")

    if args.json:
        print(json.dumps({
            "files": len(files),
            "errors": errors,
            "warnings": warnings,
            "documented_empty": len(report.documented),
            "issues": report.issues,
        }, ensure_ascii=False, indent=2))
    else:
        for issue in report.issues:
            print("%s%s: %s" % ("::error::" if issue["level"] == "error" else "::warning::",
                                issue["where"], issue["message"]))
        print()
        print("اتفحص %d ملف. أخطاء: %d. تحذيرات: %d. مواد بنص فاضي ومعاها سبب: %d."
              % (len(files), errors, warnings, len(report.documented)))
        print("Checked %d files. Errors: %d. Warnings: %d. Empty articles with a written reason: %d."
              % (len(files), errors, warnings, len(report.documented)))

    if errors or (args.strict and warnings):
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
