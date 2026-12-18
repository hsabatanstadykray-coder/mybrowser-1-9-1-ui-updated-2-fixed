# ملاحظات ميزة ترجمة الصفحات

تم اختيار فتح صفحة ترجمة Google الرسمية بتمرير رابط الصفحة الحالية واللغة المطلوبة، بدلاً من تضمين مفتاح Cloud Translation داخل التطبيق. طلبات Cloud Translation API تتطلب مصادقة بمفتاح API أو OAuth، ولذلك فإن تضمين مفتاح ثابت في تطبيق موزع ليس مناسباً.

الصيغة العملية المستخدمة:

```text
https://translate.google.com/translate?sl=auto&tl=ar&u=<URL-ENCODED-PAGE-URL>
```

توضح مساعدة Google الرسمية ترجمة المواقع عبر واجهة Google Translate، مع التنبيه إلى أن الميزة ليست متاحة في جميع المناطق.

## المصادر

- [1]: https://support.google.com/translate/answer/2534559?hl=en&co=GENIE.Platform%3DDesktop "Google Translate help for translating websites"
- [2]: https://docs.cloud.google.com/translate/docs/reference/rest/v2/translate "Google Cloud Translation API reference"
- [3]: https://translate.google.com/ "Google Translate"
- [4]: https://support.google.com/chrome/answer/173424?hl=en&co=GENIE.Platform%3DAndroid "Chrome Help for translating pages on Android"
- [5]: https://developers.google.com/ml-kit/language/translation/android "ML Kit translation for Android"
- [6]: https://developer.android.com/reference/android/webkit/WebView "Android WebView API reference"
