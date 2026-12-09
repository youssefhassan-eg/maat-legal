#!/usr/bin/env python3
"""
تنظيف وفحص ملفات القوانين (assets/laws/*.json) من أخطاء استخراج PDF
ومراجعة التواريخ المنتهية في القرارات المصنفة كـ «ساري».

الافتراضي معاينة فقط. الحفظ لازم --write صريح، والتشغيل في الـCI بالـ--dry-run.

Cleans and checks the bundled law files (assets/laws/*.json) for PDF text-layer damage and reports
expired dates inside laws marked as in force. Preview only unless --write is passed.

الاستخدام / Usage:
  معاينة التعديلات فقط بدون حفظ / preview only:
    python clean_laws_json.py --dir app/src/main/assets/laws --dry-run

  تطبيق التعديلات وحفظ الملفات / apply and save:
    python clean_laws_json.py --dir app/src/main/assets/laws --write

ملاحظة / Note: أي تعديل في نص قانون لازم معاه رفع CONTENT_VERSION في ContentStore.kt، وإلا
الأجهزة اللي عندها المحتوى القديم مش هتعيد التحميل والتعديل مش هيوصلها.
Changing a law's text needs a CONTENT_VERSION bump in ContentStore.kt, or devices that already hold
the old content never re-seed and never see the fix.
"""

import argparse
import json
import re
import unicodedata
from collections import Counter
from datetime import date
from pathlib import Path

# اللام ألف المقلوبة: «األولى» أصلها «الأولى». القاعدة مابتلمسش اللي قبله حرف (و/ف/ب/ك) لأن هناك
# الحاجة الغلط حاجة تانية: «باالقانون» أصلها «بالقانون» (ألف زيادة)، ومش «بالاقانون».
# A flipped lam-alef: «األولى» should be «الأولى». The rule does not touch the form preceded by
# و/ف/ب/ك, because there the fault is different: «باالقانون» should be «بالقانون» (a doubled alef),
# not «بالاقانون».
RE_LAM_ALEF = re.compile(r"(?<![\u0621-\u064A])ا([أإآا])ل")
RE_LAM_ALEF_PREFIXED = re.compile(r"(?<![\u0621-\u064A])([وفبك])اا")
RE_EMPTY_PARENS_NUM = re.compile(r"\(\s+\)\s*(\d+)")
RE_SPACE_BEFORE_PAREN_NUM = re.compile(r"([\u0621-\u064A])(\(\d+\))")
RE_SPACE_AFTER_PAREN_NUM = re.compile(r"(\(\d+\))([\u0621-\u064A])")
RE_DIGIT_GLUED_ARABIC = re.compile(r"(\d)([\u0621-\u064A]{2,})")
RE_ARABIC_GLUED_DIGIT = re.compile(r"([\u0621-\u064A]{2,})(\d)")
RE_LEADING_DIACRITIC = re.compile(r"(^|[\s(«\"])([\u064B-\u0652])([\u0621-\u064A])")
RE_MISPLACED_TANWIN = re.compile(
    r"([\u0621-\u064A])\u064B([\u0621-\u064A])(ا)(?=$|[\s،.؛:؟!)\]}»\"])"
)
RE_SPACE_BEFORE_PUNCT = re.compile(r"[ \t]+([،.؛:؟!])")
RE_SPACE_AFTER_COMMA = re.compile(r"([،؛])([\u0621-\u064A\d])")
RE_INNER_PAREN_SPACES = re.compile(r"\([ \t]+([^)]+?)[ \t]+\)")
RE_SLASH_GLUED = re.compile(r"[ \t]+/([\u0621-\u064A])")
RE_MULTI_SPACE = re.compile(r"[ \t]{2,}")
RE_INVISIBLE = re.compile(r"[\u200b\u200e\u200f\ufeff\u00ad]")

# نمط فحص تواريخ الانتهاء داخل النصوص السارية
RE_EXPIRY_DATE = re.compile(
    r"(?:تنته[يى]\s+ف[يى]|حتى|لغاية)\s+(\d{4})[/-](\d{1,2})[/-](\d{1,2})"
    r"|(?:تنته[يى]\s+ف[يى]|حتى|لغاية)\s+(\d{1,2})[/-](\d{1,2})[/-](\d{4})"
)

RULES = [
    ("lam_alef_flipped", RE_LAM_ALEF, r"ال\1"),
    ("lam_alef_doubled_after_prefix", RE_LAM_ALEF_PREFIXED, r"\1ا"),
    ("empty_parens_num", RE_EMPTY_PARENS_NUM, r"(\1)"),
    ("space_before_paren_num", RE_SPACE_BEFORE_PAREN_NUM, r"\1 \2"),
    ("space_after_paren_num", RE_SPACE_AFTER_PAREN_NUM, r"\1 \2"),
    ("digit_glued_arabic", RE_DIGIT_GLUED_ARABIC, r"\1 \2"),
    ("arabic_glued_digit", RE_ARABIC_GLUED_DIGIT, r"\1 \2"),
    ("leading_diacritic", RE_LEADING_DIACRITIC, r"\1\3\2"),
    # علامة التنوين بتبقى حرف حقيقي في القالب: في قالب الاستبدال مفيش \u، وPython بترفضها كخطأ.
    # The tanwin mark is a real character in the template: a replacement template has no \u escape,
    # and Python refuses it as an error.
    ("misplaced_tanwin", RE_MISPLACED_TANWIN, "\\1\\2\u064B\\3"),
    ("space_before_punct", RE_SPACE_BEFORE_PUNCT, r"\1"),
    ("space_after_comma", RE_SPACE_AFTER_COMMA, r"\1 \2"),
    ("inner_paren_spaces", RE_INNER_PAREN_SPACES, r"(\1)"),
    ("slash_glued", RE_SLASH_GLUED, r" / \1"),
    ("invisible_chars", RE_INVISIBLE, ""),
    ("multi_space", RE_MULTI_SPACE, " "),
]


def normalize_presentation_forms(text: str) -> tuple[str, int]:
    changed = 0
    out = []
    for ch in text:
        if "\uFB50" <= ch <= "\uFDFF" or "\uFE70" <= ch <= "\uFEFF":
            norm = unicodedata.normalize("NFKC", ch)
            if norm != ch:
                changed += 1
            out.append(norm)
        else:
            out.append(ch)
    return "".join(out), changed


def clean_text(text: str, stats: Counter) -> str:
    if not isinstance(text, str) or not text:
        return text

    text, pf_count = normalize_presentation_forms(text)
    if pf_count:
        stats["presentation_forms"] += pf_count

    for name, pattern, repl in RULES:
        text, n = pattern.subn(repl, text)
        if n:
            stats[name] += n

    return text.strip()


def find_expired_dates(text: str, today: date) -> list[str]:
    warnings = []
    for m in RE_EXPIRY_DATE.finditer(text):
        try:
            if m.group(1):
                y, mo, d = int(m.group(1)), int(m.group(2)), int(m.group(3))
            else:
                d, mo, y = int(m.group(4)), int(m.group(5)), int(m.group(6))
            exp = date(y, mo, d)
            if exp < today:
                warnings.append(f"{exp.isoformat()} (مقتطف: «{m.group(0)}»)")
        except ValueError:
            continue
    return warnings


def process_file(path: Path, write: bool, today: date) -> dict:
    raw = path.read_text(encoding="utf-8")
    data = json.loads(raw)

    stats = Counter()
    expiry_warnings = []

    for top_key in ("law_title",):
        if top_key in data and isinstance(data[top_key], str):
            data[top_key] = clean_text(data[top_key], stats)

    is_active = str(data.get("status_line", "")).strip() == "ساري"

    for art in data.get("articles", []):
        for key in ("chapter", "text", "note", "amendment_text"):
            if key in art and isinstance(art[key], str):
                art[key] = clean_text(art[key], stats)
                if key == "text" and is_active:
                    expiry_warnings.extend(find_expired_dates(art[key], today))

    modified = sum(stats.values()) > 0
    if modified and write:
        path.write_text(
            json.dumps(data, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
        )

    return {
        "file": path.name,
        "modified": modified,
        "stats": stats,
        "expiry_warnings": expiry_warnings,
    }


def main() -> None:
    parser = argparse.ArgumentParser(description="تنظيف وفحص ملفات القوانين JSON")
    parser.add_argument(
        "--dir",
        type=Path,
        default=Path("app/src/main/assets/laws"),
        help="مسار مجلد ملفات القوانين",
    )
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--dry-run", action="store_true", help="معاينة فقط دون تعديل (افتراضي)")
    mode.add_argument("--write", action="store_true", help="حفظ التعديلات في الملفات")
    args = parser.parse_args()

    if not args.dir.is_dir():
        raise SystemExit(f"المجلد غير موجود: {args.dir}")

    files = sorted(args.dir.glob("*.json"))
    today = date.today()
    total_stats = Counter()
    modified_files = []
    all_warnings = []

    for f in files:
        res = process_file(f, write=args.write, today=today)
        total_stats.update(res["stats"])
        if res["modified"]:
            modified_files.append((res["file"], dict(res["stats"])))
        if res["expiry_warnings"]:
            all_warnings.append((res["file"], res["expiry_warnings"]))

    mode_label = "حفظ فعلي (WRITE)" if args.write else "معاينة فقط (DRY-RUN)"
    print(f"=== تقرير تنظيف القوانين [{mode_label}] ===")
    print(f"إجمالي الملفات المفحوصة: {len(files)}")
    print(f"الملفات التي بها تعديلات: {len(modified_files)}")

    if total_stats:
        print("\nتفصيل التعديلات حسب النوع:")
        for k, v in total_stats.most_common():
            print(f"  - {k}: {v}")

    if modified_files:
        print("\nالملفات المتأثرة:")
        for fname, st in modified_files:
            summary = ", ".join(f"{k}={v}" for k, v in st.items())
            print(f"  * {fname}: {summary}")

    if all_warnings:
        print("\n[تنبيه قانوني] ملفات مصنفة «ساري» لكنها تحتوي تواريخ انتهاء سابقة لليوم:")
        for fname, warns in all_warnings:
            for w in warns:
                print(f"  ! {fname}: {w}")


if __name__ == "__main__":
    main()
