# Google Cloud Text-to-Speech Setup গাইড

## বৈশিষ্ট্য ✨
- 🎙️ খুবই natural sounding বাংলা নারী কণ্ঠ
- 🎭 আবেগ ও টোন নিয়ন্ত্রণ (খুশি, দুঃখ, স্বাভাবিক)
- 💰 **সম্পূর্ণ ফ্রি**: মাসে ১ মিলিয়ন ক্যারেক্টার (প্রায় ৫০,০০০ বাক্য)
- 🤖 রোবটের মতো শোনায় না
- 💕 কোমল, মিষ্টি, বন্ধুসুলভ কণ্ঠ

---

## Setup করার ধাপ 🚀

### ১. Google Cloud Console এ যান
👉 https://console.cloud.google.com

### ২. নতুন প্রজেক্ট তৈরি করুন
- উপরে "Select a project" এ ক্লিক করুন
- "NEW PROJECT" এ ক্লিক করুন
- Project name: `OBAK-TTS` (যেকোনো নাম দিতে পারেন)
- "Create" বাটনে ক্লিক করুন

### ৩. Text-to-Speech API enable করুন
- Search box এ লিখুন: `Text-to-Speech API`
- প্রথম result এ ক্লিক করুন
- "ENABLE" বাটনে ক্লিক করুন
- 1-2 মিনিট অপেক্ষা করুন

### ৪. API Key তৈরি করুন
- বাম পাশের menu তে "Credentials" এ যান
- উপরে "+ CREATE CREDENTIALS" এ ক্লিক করুন
- "API key" সিলেক্ট করুন
- আপনার API key দেখাবে (যেমন: `AIzaSyD...`)
- 📋 এই key টা copy করে রাখুন

### ৫. API Key সীমাবদ্ধ করুন (নিরাপত্তার জন্য)
- "RESTRICT KEY" বাটনে ক্লিক করুন
- API restrictions > "Restrict key"
- Dropdown থেকে "Cloud Text-to-Speech API" সিলেক্ট করুন
- "Save" করুন

---

## আপনার কোডে ব্যবহার করুন 💻

### build.gradle (Module: app) তে যোগ করুন:

```gradle
dependencies {
    // ... অন্যান্য dependencies

    // OkHttp (network requests এর জন্য)
    implementation 'com.squareup.okhttp3:okhttp:4.12.0'
    
    // Kotlin Coroutines (async কাজের জন্য)
    implementation 'org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3'
}
```

### AndroidManifest.xml এ permission যোগ করুন:

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

---

## কীভাবে ব্যবহার করবেন 🎯

### ১. সহজ উদাহরণ:

```kotlin
val tts = GoogleTTS("আপনার_API_KEY", context)

CoroutineScope(Dispatchers.Main).launch {
    tts.speak(
        text = "হ্যালো জানু, কেমন আছো?",
        onStart = { println("শুরু হয়েছে") },
        onComplete = { println("শেষ হয়েছে") },
        onError = { error -> println("ত্রুটি: $error") }
    )
}
```

### ২. আবেগ নিয়ে কথা বলা:

```kotlin
// খুশি/উত্তেজিত (উঁচু গলা, দ্রুত)
tts.speak(
    text = "ওয়াও! এটা তো দারুণ!",
    pitch = 4.0,
    speed = 1.2
)

// দুঃখ/সহানুভূতি (নিচু গলা, ধীর)
tts.speak(
    text = "আমার খুব খারাপ লাগছে।",
    pitch = -2.0,
    speed = 0.9
)

// স্বাভাবিক/বন্ধুসুলভ (default)
tts.speak(
    text = "ঠিক আছে, আমি সাহায্য করছি।",
    pitch = 2.0,
    speed = 1.05
)
```

### ৩. আপনার LiveSession এ integrate করা:

`LiveSession.kt` এর মধ্যে GoogleTTS যোগ করুন:

```kotlin
class LiveSession(
    private val apiKey: String,
    private val model: String,
    private val persona: PersonaStyle,
    private val context: Context,
    private val listener: LiveSessionListener,
    private val ttsApiKey: String? = null  // নতুন parameter
) {
    
    private var googleTTS: GoogleTTS? = null
    
    init {
        // TTS initialize করো (যদি API key দেওয়া থাকে)
        if (!ttsApiKey.isNullOrEmpty()) {
            googleTTS = GoogleTTS(ttsApiKey, context)
        }
    }
    
    // Audio play করার সময় Google TTS ব্যবহার করো
    private fun playText(text: String) {
        googleTTS?.let { tts ->
            CoroutineScope(Dispatchers.Main).launch {
                tts.speak(
                    text = text,
                    pitch = when (persona) {
                        PersonaStyle.GIRLFRIEND -> 3.0  // মিষ্টি গলা
                        PersonaStyle.FRIENDLY -> 2.0    // স্বাভাবিক
                        PersonaStyle.NEUTRAL -> 0.0     // নিরপেক্ষ
                    },
                    speed = 1.05,
                    onStart = {
                        speaking = true
                        listener.onSpeaking(true)
                    },
                    onComplete = {
                        speaking = false
                        listener.onSpeaking(false)
                        onReplyFinished()
                    },
                    onError = { error ->
                        listener.onLog("[TTS ত্রুটি] $error")
                    }
                )
            }
        }
    }
}
```

---

## Pitch এবং Speed গাইড 🎚️

### Pitch (গলার উচ্চতা):
- `-20.0 থেকে +20.0`
- `-5 থেকে -2`: গভীর, দুঃখের সুর
- `0`: স্বাভাবিক
- `2 থেকে 4`: মেয়েলি, মিষ্টি, আন্তরিক
- `5 থেকে 10`: খুশি, উত্তেজিত

### Speed (কথা বলার গতি):
- `0.25 থেকে 4.0`
- `0.8 থেকে 0.9`: ধীর, গুরুত্বপূর্ণ কথা
- `1.0`: স্বাভাবিক
- `1.05 থেকে 1.1`: সামান্য দ্রুত, প্রাণবন্ত
- `1.2+`: খুব দ্রুত, উত্তেজিত

---

## Available বাংলা ভয়েস 🗣️

### WaveNet (সবচেয়ে ভালো quality, একটু বেশি দাম):
- `bn-IN-Wavenet-A` ✅ **নারী কণ্ঠ (সুপারিশকৃত)**
- `bn-IN-Wavenet-B` - পুরুষ কণ্ঠ

### Standard (ভালো quality, সস্তা):
- `bn-IN-Standard-A` - নারী কণ্ঠ
- `bn-IN-Standard-B` - পুরুষ কণ্ঠ

---

## দাম 💰

### Free Tier (প্রতি মাসে):
- ✅ **WaveNet**: ১ মিলিয়ন ক্যারেক্টার ফ্রি
- ✅ **Standard**: ৪ মিলিয়ন ক্যারেক্টার ফ্রি

### Free tier এর পর (যদি শেষ হয়):
- WaveNet: $16 per 1 million characters
- Standard: $4 per 1 million characters

**উদাহরণ**: 
- প্রতিদিন ১০০০টা বাক্য = মাসে প্রায় ১০০,০০০ ক্যারেক্টার
- এটা সম্পূর্ণ ফ্রিতেই থাকবে! 🎉

---

## Troubleshooting 🔧

### সমস্যা: "API key not valid"
✅ API key ঠিকমতো copy করেছেন কিনা চেক করুন
✅ Cloud Text-to-Speech API enable করেছেন কিনা দেখুন

### সমস্যা: "Quota exceeded"
✅ আপনার মাসিক free limit শেষ হয়ে গেছে
✅ পরের মাসে আবার ফ্রি হবে

### সমস্যা: "Network error"
✅ ইন্টারনেট সংযোগ চেক করুন
✅ INTERNET permission দেওয়া আছে কিনা দেখুন

---

## পরবর্তী ধাপ 🎯

1. ✅ Bug fix হয়েছে (greeting এর পর mic চালু হবে)
2. ✅ Google TTS integration কোড তৈরি হয়েছে
3. 🔄 এখন আপনাকে:
   - Google Cloud Console এ গিয়ে API key নিতে হবে
   - build.gradle এ dependencies যোগ করতে হবে
   - আপনার Activity/Fragment এ GoogleTTS ব্যবহার করতে হবে

---

## সাহায্য দরকার? 💬
যেকোনো সমস্যা হলে আমাকে জানান! 🚀
