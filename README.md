# Anti-distraction

تطبيق تركيز للمذاكرة على أندرويد: تختار المادة وملفك (PDF أو Word أو PowerPoint أو Excel أو صورة أو فيديو)، تختار نظام مذاكرة، وتدخل وضع تركيز مقفول والمؤقت والملف قدامك.

أحدث سورس هنا: **2.24-personal.38** (versionCode 76، الحزمة `com.ziad.rakkezmaaya`) — نسخة شخصية، والريبو ده Private ومش قناة نشر للناس. العامة v2.25 زي ما هي وقناة التحديث العامة ما اتلمستش.

## البنية

- Activity واحدة WebView، الواجهة كلها في `assets/index.html` (عربي/English)
- الكود Java في `src/com/ziad/rakkezmaaya/MainActivity.java`
- مكتبات عرض الملفات في `assets/` (pdf.js وmammoth وxlsx وjszip)
- `BUILD-personal38.md` ملاحظات بناء النسخة دي، و`qawem-version.json` بيانات نسخة للمرجع بس (مش المانيفست الحي)

## اللي مش في الريبو

- مفيش APK ولا أيقونات/أصوات ثنائية ولا مكتبات `.jar`/`.aar` — ملفات نصية بس
- مفيش كيستور ولا كلمات سر ولا توكنات ولا Client ID: قيمة `GOOGLE_WEB_CLIENT_ID` في الكود placeholder (`__GOOGLE_WEB_CLIENT_ID__`) وبتتحقن وقت البناء من متغير بيئة
- أيقونات التطبيق بتتولد بـ`make_logo.py`، والأصوات والأيقونات الثنائية بره الريبو

## البناء

شوف `build.sh`. بيقرأ من متغيرات البيئة بس: `JAVA_HOME` و`ANDROID_SDK_ROOT` و`KEYSTORE_PATH` و`KEYSTORE_PASS` و`KEY_ALIAS` و`GOOGLE_WEB_CLIENT_ID`. البناء الكامل محتاج مجلدات `libs/` و`manual/` المحلية (مكتبات أندرويد وملفات البناء اليدوي) وهي مش في الريبو، فالريبو سورس للمراجعة والحفظ مش بناء بضغطة واحدة.
