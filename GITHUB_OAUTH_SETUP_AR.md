# إعداد تسجيل الدخول عبر GitHub — codex SAS

## مكان إعداد الربط في المشروع
افتح الملف:
`app/src/main/java/com/codex/ide/MainActivity.java`

ابحث عن:
`GITHUB_CLIENT_ID`

هذا هو المكان الذي تضع فيه **Client ID** الصادر من GitHub OAuth App.

## تفعيل تسجيل الدخول
1. افتح GitHub ثم Settings > Developer settings > OAuth Apps.
2. أنشئ OAuth App أو افتح التطبيق الذي تملكه.
3. فعّل خيار **Enable Device Flow** من إعدادات OAuth App.
4. انسخ Client ID وضعه مكان القيمة الموجودة في `GITHUB_CLIENT_ID`.
5. ابنِ التطبيق وشغّله، ثم اضغط «تسجيل الدخول عبر GitHub».
6. افتح صفحة GitHub Device Activation وأدخل الرمز الذي يعرضه التطبيق، ثم وافق.

## بخصوص Client Secret
هذا المشروع يستخدم **OAuth Device Flow** المخصص للأجهزة، ولذلك لا يحتاج Client Secret في تطبيق Android. لا تضع Client Secret أو كلمة مرور أو Access Token داخل ملف Java أو APK؛ يمكن استخراجها من التطبيق المنشور. النص التجريبي الذي أرسله المستخدم ليس مطلوباً لهذا التدفق ولا يتم تخزينه أو استخدامه.

## ملاحظة حول شاشة الموافقة
سيعرض GitHub اسم OAuth App الذي تضبطه في إعدادات GitHub، مثل `codex SAS`. هذه شاشة GitHub الرسمية ولا يمكن تغيير اسمها من واجهة Android وحدها.

## ما الذي يفعله الربط الحالي؟
- يفتح تسجيل GitHub الرسمي عبر متصفح النظام.
- يستقبل الموافقة باستعلام Device Flow.
- يقرأ اسم المستخدم من GitHub API.
- يحفظ جلسة الدخول محلياً، ويتيح فصل الحساب.
- لا يضيف بعد مزامنة المستودعات أو رفع الملفات وتنزيلها.
