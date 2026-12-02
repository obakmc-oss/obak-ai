# OBAK AI

NUSU AI-এর ডিজাইনে তৈরি একটি Android অ্যাপ। Kotlin + Jetpack Compose দিয়ে লেখা।

## Termux-এ build
1. Termux-এ `pkg install openjdk-17 gradle` চালান।
2. Android SDK সেটআপ করুন (ANDROID_HOME সেট করুন)।
3. প্রজেক্ট ফোল্ডারে গিয়ে `gradle assembleDebug` চালান।
4. APK পাবেন `app/build/outputs/apk/debug/` ফোল্ডারে।

## GitHub Actions দিয়ে build
1. প্রজেক্ট GitHub-এ push করুন।
2. Actions ট্যাব থেকে "Android CI" চালু হবে।
3. শেষ হলে Artifacts থেকে `obak-debug-apk` ডাউনলোড করুন।

## Phase
- [x] Phase 1: UI শেল
- [ ] Phase 2: OBAK পার্সোনা (girlfriend mode)
- [ ] Phase 3: Gemini ব্রেন
- [ ] Phase 4: ডিভাইস কন্ট্রোল
- [ ] Phase 5: কোডিং অ্যাসিস্ট্যান্ট