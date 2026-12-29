# OTG pro

الإصدار الحالي: **1.2.0** — تطبيق تشخيص Android أصلي بلغة Kotlin وJetpack Compose.

## الأجهزة المستهدفة

- الهاتف المضيف: Redmi A3x مع Android وUSB Host/OTG.
- الهاتف المتصل: Xiaomi Redmi Go، الاسم الرمزي المتوقع `tiare`، ويجب أن يكون في وضع Fastboot.

## الوظائف الحالية

- اكتشاف أجهزة USB وعرض VID/PID والاسم الذي يقدمه الجهاز.
- طلب إذن USB من Android باستخدام `UsbManager`.
- تحديد واجهة Fastboot ذات bulk IN/OUT endpoints.
- قراءة `product` و`version` و`version-bootloader` و`is-userspace` و`unlocked` و`secure`.
- محاولة قراءة حالة Xiaomi عبر `oem device-info` للقراءة فقط عندما لا يعرض المتغير `unlocked` قيمة واضحة، وبعد التحقق من أن المنتج هو `tiare`.
- قراءة `partition-size:boot` و`max-download-size` و`has-slot:boot` و`current-slot` عندما يدعمها محمّل الإقلاع.
- تحليل صورة boot محلياً: ترويسة `ANDROID!`، وإصدار الترويسة، وحجم الصفحة، وأحجام kernel وramdisk وsecond stage، واسم المنتج إن توفر، وحساب SHA-256.
- يضع فحص الجاهزية علامات تحفظية؛ يستهدف Redmi Go بنمط boot header v0 الخاص بأجهزة Android 8.1. لا يثبت الفحص أن الصورة من نفس بناء النظام.
- أوامر إعادة التشغيل غير المدمّرة إلى النظام أو إلى Fastboot، بعد ضغط المستخدم على الزر.
- معلومات الجهاز والملف تبقى محلياً؛ لا يطلب التطبيق إنترنت ولا يرفع صور الإقلاع.

## ما لا ينفذه

- لا يفتح Bootloader ولا يتجاوز آلية Xiaomi الرسمية.
- لا يمسح البيانات ولا يكتب أو يفلّش أي قسم.
- لا يثبت Magisk ولا يدّعي أن الروت قد تفعّل.
- لا يستطيع إثبات تطابق صورة boot مع بناء النظام الدقيق من Fastboot وحده.
- لا يستطيع أخذ نسخة من قسم boot مباشرة على كل إصدارات Fastboot القديمة؛ يجب عدم اعتبار اختيار ملف محلي نسخة احتياطية مأخوذة من الهاتف.

هذه الحدود مقصودة: تفعيل خيار OEM unlocking داخل Android ليس دليلاً على أن Bootloader مفتوح فعلاً، كما أن اسم المنتج وترويسة صورة الإقلاع لا يكفيان لضمان التوافق.

## بناء APK مجاناً

1. افتح تبويب **Actions** في مستودع AppManager.
2. اختر **Build OTG Pro APK**.
3. بعد نجاح البناء افتح التشغيل ونزّل artifact باسم **OTG-Pro-debug-apk**.
4. استخرج APK وثبّته على Redmi A3x.

ملف APK:
`OTG-Pro/app/build/outputs/apk/debug/app-debug.apk`

## البناء المحلي

المتطلبات: JDK 17 وAndroid SDK Platform 35 وGradle 8.7.

```bash
gradle assembleDebug
```

## استكشاف الأخطاء

- لا يظهر USB: تحقق من أن Redmi A3x هو المضيف وأن الوصلة تنقل البيانات.
- يظهر USB ولا تظهر واجهة Fastboot: تحقق من شاشة Fastboot وأعد توصيل الكابل.
- الإذن مرفوض: افصل الجهاز وأعد وصله ثم امنح الإذن.
- قيمة المتغير غير متاحة: بعض إصدارات محمّل الإقلاع لا تدعم كل متغيرات Fastboot؛ يعرض التطبيق "غير معروف" بدلاً من التخمين.

## المراجع التقنية

- [Android USB Host APIs](https://developer.android.com/develop/connectivity/usb/host)
- [AOSP Fastboot protocol](https://android.googlesource.com/platform/system/core/+/master/fastboot/README.md)
- [Android boot image header](https://source.android.com/docs/core/architecture/bootloader/boot-image-header)
- [Redmi Go device tree](https://github.com/Redmi-Go/android_device_xiaomi_tiare)
