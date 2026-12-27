قاوم التشتت v2.9 — نظام التحديث من جوه التطبيق
- ملف النسخة على Drive (qawem-version.json) id=1BZyBWZfDnH8YWhkAjqsUkD1E4aRTQXfV، مشترك أي حد معاه اللينك يقرأ.
- التطبيق بيقراه من: https://drive.google.com/uc?export=download&id=1BZyBWZfDnH8YWhkAjqsUkD1E4aRTQXfV
- APK v2.9 على Drive id=1QjfAj0IbZc_5UAKINIfsscKoe92I4jwA، لينك التنزيل المباشر:
  https://drive.usercontent.google.com/download?id=1QjfAj0IbZc_5UAKINIfsscKoe92I4jwA&export=download&confirm=t
- ملف النسخة فيه apkUrl (الأساسي على Drive) وapkUrlFallback (احتياطي مؤقت)
  وsha256 (بصمة الـAPK). التطبيق بيجرّب الأساسي وبعده الاحتياطي، وبيعيد
  المحاولة لحد 3 مرات، ولو Drive رجّع صفحة تحذير الفيروسات بيطلع لينك
  التأكيد (uuid) منها ويعيد التنزيل بيه. وبيحسب بصمة اللي نزّل ويقارنها
  قبل التثبيت، ولو مش مطابقة أو مش موجودة بيرفض وما يثبّتش حاجة، وبيتأكد
  إن الـAPK بتاع com.ziad.rakkezmaaya نفسه. رسايل الخطأ منفصلة: تنزيل ولا
  تثبيت، ومعاها سبب الخطأ.
- زرار «تحديث التطبيق»: التطبيق بيبص صامت أول ما يفتح؛ لو فيه نسخة أحدث
  الزرار بينوّر لبني مضيء ومكتوب عليه «فيه نسخة جديدة»، ولو مفيش يفضل باهت.
- مع كل إصدار جديد: ارفع الـAPK الجديد على Drive وشاركه أي حد معاه اللينك،
  واتأكد بتنزيل مجهول حقيقي (User-Agent التطبيق) إن اللينك بيجيب APK سليم
  وبصمته مطابقة، وبعدين بس بدّل محتوى qawem-version.json (files update
  بنفس الـid) برقم versionCode أعلى ولينك الـAPK الجديد وبصمته وملاحظات
  الإصدار. ما تبدّلش المانيفست قبل ما المشاركة تشتغل فعليًا.
- GitHub Releases لسه ما اتعملش (محتاج حساب زياد)؛ SHA-256 هو الحماية الحالية.
- التثبيت فوق القديم محتاج نفس مفتاح التوقيع الثابت وversionCode أعلى.

v2.10 (versionCode 21): APK على Drive id=1QjK7gw92lnSf7jMyodi5XfEGXBxrjSxX
لينك مباشر: https://drive.usercontent.google.com/download?id=1QjK7gw92lnSf7jMyodi5XfEGXBxrjSxX&export=download&confirm=t
sha256: ac26f77256c4ede92b9ad4423a438201b56c72b5a4de8c7f490f8c37438e75d3
شاشة احتفال بعد الجلسة الكاملة: علامة صح، سلسلة أيام (اليوم الأول يظهر)، دقائق الجلسة والهدف، جمل تشجيعية متبدلة، ثم سؤال الاسترجاع.

v2.12 (versionCode 23): APK على Drive id=1v4OI7cDOf6qHQNHk6dQa9yCBhJPtTheV
لينك مباشر: https://drive.usercontent.google.com/download?id=1v4OI7cDOf6qHQNHk6dQa9yCBhJPtTheV&export=download&confirm=t
sha256: 3fef898ad7bfa616c1b84575cfcff1dcdce41669fb5e110e5fe3683ea0203a63
شيل بلوك الإرشادات المكتوب من الشاشة الرئيسية بس؛ الشرح كله في زرار «شرح الاستخدام» (بيظهر مرة واحدة أول فتح). زراري تصدير/استيراد النسخة الاحتياطية موجودين زي ما هما.

v2.13 (versionCode 24): APK على Drive id=1p2HkNdpOJg3KjyZ-Th01NJrjeeIlkXYv
لينك مباشر: https://drive.usercontent.google.com/download?id=1p2HkNdpOJg3KjyZ-Th01NJrjeeIlkXYv&export=download&confirm=t
sha256: 72e3bffbdc879b5dd96053b37ea2bc0f82380b1a82ef86f7183efa23ca73abc1
شيل زراري تصدير/استيراد النسخة الاحتياطية من الواجهة وذكرهم من شرح الاستخدام؛ الكود (JS exportBackupData/importBackupFile + AndroidBackup bridge) باقي في الباك إند من غير واجهة.

v2.14 (versionCode 25): غير منشورة بقرار زياد 2026-12-26 — ما تترفعش على Drive
للناس وما يتبدلش qawem-version.json الحي (لسه v2.13) إلا لما زياد يقول نزّله.
الملف المحلي: workspace/your_files/rakkez-maaya-apk/qawem-eltashattot-v2.14.apk
sha256: 3cd81f19a0bfd57511169476830542129056a86d9f31bf91ebd6017d585b9241
APK v2.14 لزياد بس على Drive id=1k0gvyiWEMV3zmeQKQphL32Cs3uPiiwMP (نفس اللينك، الملف بيتبدل)
لينك مباشر: https://drive.usercontent.google.com/download?id=1k0gvyiWEMV3zmeQKQphL32Cs3uPiiwMP&export=download&confirm=t
خطة مذاكرة كل PDF بالوقت جوه جزء إضافة الـPDF: عدد الصفحات، سرعة الصفحة،
ساعات اليوم، موعد الانتهاء باليوم والشهر والساعة والدقيقة، جولات 25/5 بصفحاتها.
قبل الخطة رسالة تحذيرية موافق/مش موافق أول ما يضيف PDF أو يدوس على الخطة؛
الرفض = مفيش خطة ويذاكر عادي، والموافقة بتتحفظ لكل PDF (pdfPlanConsent).
ملحوظة: نسخة تجريبية أولى (خطة مواد) اترفعت على Drive قبل قرار عدم النشر
واتمسحت (trashed) وما اتشاركتش، والمانيفست الحي ما اتبدلش أصلًا.
