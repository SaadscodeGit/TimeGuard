# TIME GUARD — Take Control of Your Time.

## APK বানানোর উপায়
**Android Studio:** File > Open > `TimeGuard` ফোল্ডার → Gradle Sync শেষ হলে
`Build > Build Bundle(s) / APK(s) > Build APK(s)` (debug) অথবা
`Build > Generate Signed App Bundle / APK` (release)।
APK পাথ: `app/build/outputs/apk/release/app-release.apk` (debug: `.../debug/app-debug.apk`)

**Terminal:** `gradle assembleRelease` (Gradle 8.9, JDK 17, Android SDK 34)

**Android Studio ছাড়া (ক্লাউডে):** প্রজেক্টটি GitHub-এ আপলোড করুন → Actions ট্যাব → "Build APK" → Run workflow →
শেষে Artifacts থেকে `TimeGuard-APK` ডাউনলোড করুন।

## ব্যবহার
1. অ্যাপ খুলে Settings থেকে interval, alert mode, sound, vibration বেছে Save করুন।
2. START চাপুন (Android 13+ এ নোটিফিকেশন পারমিশন দিন)।
3. ফোন আনলক করলে নতুন সেশন শুরু হয়, লক করলে সেশন শেষ হয়।
4. Battery Settings থেকে TIME GUARD-কে "Unrestricted" করুন (Xiaomi/Oppo/Vivo/Samsung এ Autostart-ও চালু করুন)।
