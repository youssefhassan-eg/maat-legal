# تجربة الدليل على جهاز حقيقي · The guide's device check

الفحص الآلي (`GuideGateTest`) يثبت التغطية والأسماء: أن كل شاشة ووظيفة لها شرح، وأن كل اسم في الشرح
موجود في موارد النصوص. ولا يثبت أن المسار قابل للتنفيذ، ولا أن قارئ الشاشة ينطق الشاشة بالترتيب
المذكور. الإثبات ده يجي من تجربة على تليفون حقيقي على نفس البناء المنشور.

The automated check (`GuideGateTest`) proves coverage and names: every screen and function has an
explanation, and every name in an explanation exists in the string resources. It does not prove that a
path can be walked, nor that a screen reader speaks a screen in the order written. That proof comes
from a run on a real phone against the same published build.

## متى · When

مرة مع كل إصدار يغيّر شاشة مغطاة، وقبل الوسم. والاستثناء الوحيد: إصدار يغيّر نصوص الدليل وحده بلا
تغيير في التنقل، فتكفي فيه مراجعة النص.

Once per release that changes a covered screen, before the tag. The only exception is a release that
changes the guide's text alone with no navigation change, where reading the text is enough.

## على أي بناء · On which build

نفس ملف الـAPK الذي سيُنشر: نفس `versionCode` ونفس بصمة SHA-256. لا تُقبل تجربة على نسخة debug ولا
على بناء مختلف.

The same APK that will be published: the same `versionCode` and the same SHA-256. A debug build or a
different build does not count.

## الخطوات · Steps

1. افتح الجولة من أولها إلى آخرها، ثم أعدها من «الإعدادات»، ثم «المساعدة والدعم»، ثم «جولة التعريف».
   Run the tour from its first screen to its last, then replay it from Settings, Help and support,
   then Replay the tour.
2. لكل شاشة في الجولة: هل بدأ التركيز عند العنوان؟ هل قيل رقم الخطوة؟ هل «تخطي الدليل» موجود؟
   For every tour screen: did focus start at the heading? Was the step number said? Was "skip" there?
3. لكل موضوع في الدليل: افتحه، ثم نفّذ الخطوة الأولى على الشاشة الحقيقية.
   For every topic in the guide: open it, then perform its first step on the real screen.
4. سجّل الفرق إن وُجد: اسم زر اتغيّر، أو خطوة لم تعد موجودة، أو رسالة تُعلن بغير نصها.
   Record any difference: a renamed button, a step that no longer exists, a message announced with
   other words.

## الجدول · The table

| التاريخ | versionCode | الموضوع | النتيجة | الفرق | من |
|---|---|---|---|---|---|
|  |  |  |  |  |  |
