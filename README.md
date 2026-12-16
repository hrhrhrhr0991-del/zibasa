# شهر کندو (Shahr-e Kandoo) — وضعیت پیش‌انتشار (`v1.0.0`)

بازی سه‌بعدی بومی اندروید (Kotlin + Jetpack Compose + OpenGL ES 2.0)

## وضعیت فعلی
- **انتشار عمومی انجام نشده است** (هیچ Release منتشرشده‌ای وجود ندارد).
- تغییرات اخیر صحنهٔ شروع افقی، دوربین عریض، اهرم حرکت لمسی و اصلاح هندسهٔ مدل‌ها فقط با بیلد و تست‌های خودکار JVM/Robolectric بررسی شده‌اند و **تست زنده روی گوشی واقعی هنوز انجام نشده است (`not visually verified`)**.

## روند ساخت و انتشار (CI + تست گوشی + Draft Release)
1. **ساخت خودکار در GitHub Actions (`.github/workflows/build-apk.yml`):**
   - تست‌های واحد (`:app:testDebugUnitTest`) و بیلد آزمایشی (`:app:assembleDebug`) اجرا می‌شوند و خروجی **`shahr-e-kandoo-debug-test-apk`** فقط به‌عنوان **Artifact** در تب **Actions** ذخیره می‌شود (فایل Debug هرگز در Releases قرار نمی‌گیرد).
2. **تست اجباری روی گوشی واقعی (پیش از امضا و انتشار):**
   - نصب بیلد آزمایشی روی گوشی، بررسی صحنهٔ شروع در حالت **افقی (Landscape)**، دور زدن میز چوبی اتاق شروع، عبور از در به سمت حیاط، نرمی حرکت آواتار و نبود لرزش کاشی‌ها.
3. **ساخت نسخهٔ امضاشده و Draft Release:**
   - پس از تنظیم کلید امضا در GitHub Secrets (`RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`)، ورک‌فلو فایل امضاشدهٔ **`Shahr-e-Kandoo-v1.0.0-release.apk`** همراه با `SHA256SUMS.txt` را در یک **Draft Release** می‌گذارد تا تنها پس از تأیید نهایی به‌صورت دستی Publish شود.
   - راهنمای کامل امضا و چک‌لیست تست گوشی در [`docs/RELEASE_v1.0.0.md`](docs/RELEASE_v1.0.0.md) آمده است.
