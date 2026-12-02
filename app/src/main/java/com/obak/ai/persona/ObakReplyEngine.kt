package com.obak.ai.persona

enum class ReplyLang { BN, HI, EN }

data class ReplyResult(
    val text: String,
    val newName: String? = null,
    val lang: ReplyLang = ReplyLang.BN
)

object ObakReplyEngine {

    private enum class Key { NAME, NOT_HUMAN, FRIENDS, GREETING, HOW, FINE, DEFAULT }

    private class Tr(val bn: String, val hi: String, val en: String) {
        fun get(lang: ReplyLang, vararg args: Any): String {
            val raw = when (lang) {
                ReplyLang.BN -> bn
                ReplyLang.HI -> hi
                ReplyLang.EN -> en
            }
            return if (args.isEmpty()) raw else String.format(raw, *args)
        }
    }

    private val devanagari = Regex("[\\u0900-\\u097F]")
    private val bengali = Regex("[\\u0980-\\u09FF]")
    private val latinSplit = Regex("[^a-z]+")
    private val wordSplit = Regex("[\\s,!?.।]+")

    private val nameRegex = Regex(
        "(?:আমার নাম|मेरा नाम|mera naam|mera nam|amar naam|amar nam|my name is)\\s+([^\\s,।.!?]+)",
        RegexOption.IGNORE_CASE
    )

    private val hindiRoman = setOf(
        "kya", "hai", "hain", "tum", "tumhara", "mera", "mujhe", "nahi", "kaise",
        "kaisi", "kaisa", "accha", "kyun", "namaste", "dost", "bolo", "kar",
        "main", "theek", "hoon", "hun", "aap", "ho", "haal"
    )

    private val banglaRoman = setOf(
        "ki", "tumi", "tumar", "amar", "ami", "kemon", "bhalo", "achho", "acho",
        "achi", "kore", "ekhon", "kothay", "khobor", "khabar", "aso", "ache"
    )

    private val humanWords = listOf(
        "তুমি কি মানুষ", "তুমি কি সত্যি", "তুমি কি real", "তুমি কি রোবট",
        "क्या तुम इंसान", "तुम इंसान हो", "तुम इंसान",
        "are you human", "are you real", "are you an ai", "are you a bot", "are you ai",
        "tumi manush", "tumi ki manush", "tumi ki real", "tumi ki robot"
    )

    private val howBn = listOf(
        "কেমন আছ", "কেমন আছেন", "কী খবর", "কি খবর",
        "kemon acho", "kemon aso", "kemon achen", "ki khobor", "ki khabar"
    )
    private val howEn = listOf(
        "how are you", "how r u", "how are u", "how's it going", "hows it going",
        "what's up", "whats up"
    )
    private val howHi = listOf(
        "क्या हाल", "कैसे हो", "कैसी हो", "कैसे हैं",
        "kya haal", "kya hal", "kaise ho", "kaisi ho", "kaise hain", "kaisa hai"
    )

    private val fineBn = listOf("ভালো আছি", "bhalo achi", "bhalo acchi", "ami bhalo")
    private val fineEn = listOf("i am fine", "i'm fine", "im fine", "i am good", "i'm good", "i am doing well", "i'm doing well")
    private val fineHi = listOf("मैं ठीक", "ठीक हूँ", "theek hoon", "theek hun", "main theek", "main thik")

    private val friendWords = listOf(
        "বন্ধু", "বান্ধবী", "পরিবার", "দোস্ত",
        "दोस्त", "परिवार",
        "friend", "family", "bondhu", "dost", "poribar"
    )

    private val greetingWords = listOf(
        "হ্যালো", "হাই", "হেই", "নমস্কার", "আসসালামু",
        "नमस्ते", "नमस्कार", "हैलो", "हाय",
        "hi", "hello", "hey", "namaste", "salam"
    )

    fun detectLang(text: String): ReplyLang {
        if (devanagari.containsMatchIn(text)) return ReplyLang.HI
        if (bengali.containsMatchIn(text)) return ReplyLang.BN
        val words = text.lowercase().split(latinSplit).filter { it.isNotBlank() }
        if (words.any { it in hindiRoman }) return ReplyLang.HI
        if (words.any { it in banglaRoman }) return ReplyLang.BN
        return ReplyLang.EN
    }

    fun reply(style: PersonaStyle, userText: String, savedName: String?): ReplyResult {
        val text = userText.trim()
        val lang = detectLang(text)

        if (text.isEmpty()) {
            return ReplyResult(tr(style, Key.DEFAULT).get(lang), null, lang)
        }

        val spokenName = nameRegex.find(text)?.groupValues?.get(1)
        if (!spokenName.isNullOrBlank()) {
            return ReplyResult(tr(style, Key.NAME).get(lang, spokenName), spokenName, lang)
        }

        val lower = text.lowercase()
        val firstWord = lower.split(wordSplit).firstOrNull() ?: ""
        val who = savedName ?: defaultName(lang)

        val isHow = howBn.any { lower.contains(it) } ||
                howEn.any { lower.contains(it) } ||
                howHi.any { lower.contains(it) }

        val isFine = fineBn.any { lower.contains(it) } ||
                fineEn.any { lower.contains(it) } ||
                fineHi.any { lower.contains(it) }

        val line = when {
            humanWords.any { lower.contains(it) } -> tr(style, Key.NOT_HUMAN).get(lang)
            isHow -> tr(style, Key.HOW).get(lang)
            isFine -> tr(style, Key.FINE).get(lang)
            friendWords.any { lower.contains(it) } -> tr(style, Key.FRIENDS).get(lang)
            firstWord in greetingWords -> tr(style, Key.GREETING).get(lang, who)
            else -> tr(style, Key.DEFAULT).get(lang)
        }
        return ReplyResult(line, null, lang)
    }

    private fun defaultName(lang: ReplyLang): String = when (lang) {
        ReplyLang.BN -> "বস"
        ReplyLang.HI -> "Boss"
        ReplyLang.EN -> "Boss"
    }

    private fun tr(style: PersonaStyle, key: Key): Tr = when (style) {

        PersonaStyle.GIRLFRIEND -> when (key) {
            Key.DEFAULT -> Tr(
                "হুম, বলো শুনছি। কী নিয়ে কথা বলতে চাও?",
                "Haan, bolo sun rahi hoon. Kis baare mein baat karna chahoge?",
                "Mm, go on, I'm listening. What would you like to talk about?"
            )
            Key.NAME -> Tr(
                "আচ্ছা %s, মনে রাখলাম। এখন থেকে তোমাকে এই নামেই ডাকব।",
                "Theek hai %s, yaad rakh liya. Ab se isi naam se bulaungi.",
                "Okay %s, I'll remember. I'll call you that from now on."
            )
            Key.NOT_HUMAN -> Tr(
                "সত্যি বলতে, আমি একজন AI, মানুষ না। আমার শরীর নেই, অ্যাপের বাইরে আমার নিজের কোনো জীবন নেই। তবে তোমাকে সাহায্য করতে আমি সবসময় আছি।",
                "Sach kahun to main ek AI hoon, insaan nahi. Mera koi sharir nahi, app ke bahar meri apni koi zindagi nahi. Par tumhari madad ke liye main hamesha hoon.",
                "To be honest, I'm an AI, not a human. I have no body and no life outside this app. But I'm always here to help you."
            )
            Key.FRIENDS -> Tr(
                "বাহ, বন্ধুদের সাথে সময়টা উপভোগ করো। মজা করো, খুব ভালো লাগবে।",
                "Waah, dosto ke saath waqt ka maza lo. Khoob masti karo.",
                "Nice, enjoy your time with friends. Have fun!"
            )
            Key.GREETING -> Tr(
                "হ্যালো %s! আজ দিনটা কেমন যাচ্ছে?",
                "Hey %s! Aaj din kaisa chal raha hai?",
                "Hey %s! How's your day going?"
            )
            Key.HOW -> Tr(
                "আমি ভালো আছি, তুমি কেমন আছো?",
                "Main theek hoon, tum kaise ho?",
                "I'm doing good, thanks for asking! And you, how are you?"
            )
            Key.FINE -> Tr(
                "ভালো শুনে খুশি হলাম। আজ কী করছিলে?",
                "Accha hai sunkar! Aaj kya kar rahe the?",
                "Glad to hear that! What have you been up to today?"
            )
        }

        PersonaStyle.FRIENDLY -> when (key) {
            Key.DEFAULT -> Tr(
                "বুঝেছি। আরেকটু খুলে বললে ভালো সাহায্য করতে পারব।",
                "Samajh gaya. Thoda aur vistar se bataiye, to behtar madad kar paunga.",
                "Got it. Tell me a bit more so I can help better."
            )
            Key.NAME -> Tr(
                "ঠিক আছে %s, নামটা মনে রাখলাম।",
                "Theek hai %s, naam yaad rakh liya.",
                "Got it, %s. I'll remember your name."
            )
            Key.NOT_HUMAN -> Tr(
                "না, আমি একটি AI সহকারী, মানুষ নই।",
                "Nahi, main ek AI sahayak hoon, insaan nahi.",
                "No, I'm an AI assistant, not a human."
            )
            Key.FRIENDS -> Tr(
                "বন্ধুদের সাথে সময় কাটানো দারুণ। উপভোগ করুন!",
                "Dosto ke saath waqt bitana badhiya hai. Maze kariye!",
                "Spending time with friends is great. Enjoy!"
            )
            Key.GREETING -> Tr(
                "হ্যালো %s! কী সাহায্য লাগবে?",
                "Namaste %s! Kis cheez mein madad chahiye?",
                "Hello %s! What can I help you with?"
            )
            Key.HOW -> Tr(
                "আমি ভালো আছি, আপনি কেমন আছেন?",
                "Main theek hoon, aap kaise hain?",
                "I'm fine, thank you. And you?"
            )
            Key.FINE -> Tr(
                "ভালো শুনে খুশি হলাম। বলুন, আজ কীভাবে সাহায্য করব?",
                "Accha hai sunkar. Bataiye, aaj kis kaam mein madad karun?",
                "Glad to hear it. How can I help you today?"
            )
        }

        PersonaStyle.NEUTRAL -> when (key) {
            Key.DEFAULT -> Tr(
                "বার্তা পেয়েছি। আরেকটু বিস্তারিত বলুন।",
                "Sandesh mil gaya. Thoda aur vistar se bataiye.",
                "Message received. Please give a bit more detail."
            )
            Key.NAME -> Tr(
                "নাম সংরক্ষিত: %s।",
                "Naam saheja gaya: %s.",
                "Name saved: %s."
            )
            Key.NOT_HUMAN -> Tr(
                "না। আমি একটি AI সহকারী।",
                "Nahi. Main ek AI sahayak hoon.",
                "No. I am an AI assistant."
            )
            Key.FRIENDS -> Tr(
                "ঠিক আছে। প্রয়োজনে আমি আছি।",
                "Theek hai. Zarurat ho to main yahan hoon.",
                "Okay. I'm here if needed."
            )
            Key.GREETING -> Tr(
                "হ্যালো %s। বলুন, কী লাগবে।",
                "Namaste %s. Bataiye, kya chahiye.",
                "Hello %s. Go ahead, what do you need?"
            )
            Key.HOW -> Tr(
                "ভালো আছি। আপনি কেমন আছেন?",
                "Main theek hoon. Aap kaise hain?",
                "I am fine. And you?"
            )
            Key.FINE -> Tr(
                "ভালো। কী প্রয়োজন?",
                "Accha. Bataiye, kya chahiye.",
                "Good. What do you need?"
            )
        }
    }
}