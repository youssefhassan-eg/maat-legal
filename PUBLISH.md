# النشر على GitHub · Publishing

لا شيء في هذا الملف يُنفَّذ تلقائيًا. الخطوات لمَن يملك الكتابة على المستودع.

## 1. أول رفع للمستودع

```bash
cd maat-phase2
git init -b main
git add .
git commit -m "ماعت 17: الإعدادات والسمات والتصميم الجديد والشعار والقوانين الضريبية وإصلاح الإرسال"
git remote add origin https://github.com/<OWNER>/maat-legal.git
git push -u origin main
```

قبل الـ push تأكد أن `app/google-services.json` غير داخل في الملفات:

```bash
git status --short | grep google-services.json   # يجب ألا يطبع شيئًا
```

## 2. السر اللازم للبناء في CI

في المستودع: Settings ← Secrets and variables ← Actions ← New repository secret

- الاسم: `GOOGLE_SERVICES_JSON_BASE64`
- القيمة: ناتج الأمر `base64 -w0 app/google-services.json`

بدون هذا السر يبقى البناء في Actions فاشلًا عند قسم Firebase، والتطبيق يبني محليًا فقط عند مَن عنده الملف.

## 3. نشر الإصدار الذي يقرأه التطبيق

الاسم والوسم مهمّان: التطبيق يقرأ `releases/latest`، ويقارن رقم الوسم بإصدار التطبيق، وينزّل أول ملف ينتهي بـ `.apk`.

```bash
git tag v17
git push origin v17
gh release create v17 app/build/outputs/apk/debug/app-debug.apk \
  --title "ماعت 17 (0.1.16)" \
  --notes-file releases/v17.md
```

ثم أعد تسمية الملف المرفوع إلى `maat-v17.apk` من صفحة الإصدار إن أردت الاسم الموحّد. أو ارفعه بالاسم الصحيح من البداية:

```bash
cp app/build/outputs/apk/debug/app-debug.apk /tmp/maat-v17.apk
gh release create v17 /tmp/maat-v17.apk --title "ماعت 17 (0.1.16)" --notes-file releases/v17.md
```

## 4. بعد النشر

- ضع اسم المالك في `update/UpdateChecker.kt` عند `OWNER` (و`REPO` إن اختلف الاسم). حتى يُملأ، زر فحص التحديثات يقول «أنت على أحدث نسخة» ولا يطلب شيئًا من الشبكة.
- الإصدار القادم: ارفع رقم `versionCode`، ثم كرّر الخطوة 3 بوسم `v18` وملف `maat-v18.apk`.

## ما لا يجب أن يدخل المستودع

- `app/google-services.json` (مستثنى في `.gitignore`)
- أي مفتاح توقيع أو ملف `.jks`
- `local.properties`
