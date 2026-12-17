# How commit messages are written in this repo

Every rule below comes from commits already in this history. Nothing here is invented.

## Shape

`Area: sentence`

The area is the module or screen the commit touches, in English, one or two words:
`Rules`, `Tests`, `Release`, `Build`, `Theme`, `Auth`, `Lists`, `Parts`, `Admin`,
`Code screen`, `TalkBack gate`, `كود الطالب`, `الترجمة`, `الخريج`, `الأدمن`.

Not `feat:`, not `fix:`, not `chore:`.

## The sentence

It says what was broken and what the code does now, in that order, in Egyptian
colloquial. It does not say why it matters, who asked, or what it felt like.

Real ones:

    الامتحان بيتفتح بكود الطالب
    كود الطالب: ١٤ رقم أرقام بس
    كود الطالب: أول ٣ أرقام كود الجامعة
    الخريج: حسابه بيتقرا خريج مش طالب، وملفه مالوش دروس
    الأدمن: سطر نوع الحساب والمنهج بيقولوا خريج
    Code screen: سطر الحالة بقى حالة مراقبة، والشاشة بترسمه بعد التحقق
    Parts: عنوان القسم بيتقرا عنوان فعلًا
    TalkBack gate: فحص العنوان مبقاش بيعدّي بعنوان الشريط
    Admin: تعليق نافذة اختيار الطلاب بقى بيوصف اللي الكود بيعمله
    Rules: الرسالة بتحمل بريد صاحبها وصفته من الحساب، مش من اللي بيكتبها
    Rules: تقرير الخطأ بحقول محدودة وطول محدود ووقت من السيرفر
    Tests: كل لقطة بتتأكد إن الشاشة رسمت حاجة، مش بتتحفظ وبس
    Tests: كل تست بينتظر بـsettle مش بـThread.sleep

## The words

- Verbs in the Egyptian present: بيقرا، بيتقرا، بيوصف، بيتبعت، بيتفتح، بتتحفظ، بترسمه، بيعمله.
- `بقى` / `مبقاش` marks the change: بقى بيوصف، بقى حالة مراقبة، مبقاش بيعدّي.
- `مش` carries the contrast, usually at the end: مش بتتحفظ وبس، مش من اللي بيكتبها، مش طالب.
- Numbers written in Arabic-Indic digits when counting in Arabic: ١٤، ٣، ١٧.
- English only where it is the real identifier: `TalkBack`، `settle`، `Thread.sleep`، `BrowseList`، `APK`، `versionCode`.
- No full stop at the end. No exclamation mark. No emoji.
- Never `I`, never `we`, never `thanks`, never `as requested`.
- The subject says what changed. It does not name the tools, the editor, or the conversation
  behind the commit. That is just what a commit message is, in any repo.

## Subject, then the body when it needs one

The subject is one line and names the one thing. A batch that fixes many things still names the one
thing in the subject.

The body carries the list of what changed, and why when the reason is not obvious from the subject.
Most real changes need it: a subject cannot say which files moved and what each one now does, and a
reviewer reading the log a month later needs that. The last thirty commits on `main` all carry one.

The body is a list of the changes, not a repeat of the subject and not a place for what the change
felt like. A release note keeps its own shape, as v32 and v34 did:

    v32: الدفعة الكاملة — ١٧ باتش
    v34: versionCode 34

## الفحص الآلي · The automated check

`tools/check-commit-style.py` بيقرا كوميتات الـPR الجديدة بس (`origin/main..HEAD`) وبيفشل لو:

- الـauthor مش «يوسف حسن · Yousef Hassan» <yousefjooa70@gmail.com>، أو الـcommitter مش هو نفسه (أو
  GitHub <noreply@github.com> في دمجات جيت هاب).
- فيه اسم أداة أو وكيل كتابة برمجية في الـauthor أو الـcommitter أو الرسالة، أو `Co-authored-by`، أو
  «Generated with».
- الموضوع مش بالشكل «المجال: الجملة»، أو بيبدأ بنوع conventional-commit (`feat:`، `fix:`، …)، أو
  بينتهي بنقطة أو علامة تعجب، أو فيه إيموجي.
- الجسم موجود وأقصر من إنه يقول حاجة، أو بيكرر الموضوع.

بيشتغل في `.github/workflows/commit-style.yml` على كل pull request، ومعاه `--self-test` بيتأكد إن كل
شكل مكسور بيتقفل فعلاً. الفحص **مابيغيّرش التاريخ ولا النسب**: بيقرا ويقول، ومفيش rebase ولا rewrite.

`tools/check-commit-style.py` reads only the pull request's new commits (`origin/main..HEAD`) and
fails when:

- The author is not «يوسف حسن · Yousef Hassan» <yousefjooa70@gmail.com>, or the committer is not the
  same (or GitHub <noreply@github.com> on a GitHub merge).
- A coding tool or agent name appears in the author, the committer or the message, or there is a
  `Co-authored-by` trailer or a "Generated with" line.
- The subject is not "Area: sentence", starts with a conventional-commit type (`feat:`, `fix:`, …),
  ends with a full stop or an exclamation mark, or carries an emoji.
- A body is present and is too short to say anything, or repeats the subject.

It runs in `.github/workflows/commit-style.yml` on every pull request, and its `--self-test` proves
every broken shape is really caught. The check **never rewrites history or ancestry**: it reads and
reports, with no rebase and no rewrite.

## مراجعة ١٧ ديسمبر ٢٠٢٦ · The 17 December 2026 review

آخر ٣٠ كوميت على `main` اتراجعوا بالفحص ده: الهوية واحدة في كلهم (يوسف حسن · Yousef Hassan
<yousefjooa70@gmail.com>، مؤلف وكوميتر)، ومفيش اسم أداة في أي واحد منهم، وكل موضوع بالشكل
«المجال: الجملة» من غير نقطة في الآخر.

The last thirty commits on `main` were reviewed with this check: one identity throughout (يوسف حسن ·
Yousef Hassan <yousefjooa70@gmail.com> as author and committer), no tool name in any of them, and
every subject in the "Area: sentence" shape with no full stop at the end.
