package com.obak.ai.presentation.chat

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.obak.ai.brain.GeminiClient
import com.obak.ai.brain.GeminiKeyStore
import com.obak.ai.brain.GeminiResult
import com.obak.ai.device.DeviceActions
import com.obak.ai.device.MediaControl
import com.obak.ai.persona.ObakReplyEngine
import com.obak.ai.persona.PersonaStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ChatMessage(
    val text: String,
    val fromUser: Boolean
)

class ChatViewModel : ViewModel() {

    val messages = mutableStateListOf<ChatMessage>()

    var input by mutableStateOf("")
        private set

    var persona by mutableStateOf(PersonaStyle.GIRLFRIEND)
        private set

    var thinking by mutableStateOf(false)
        private set

    private var savedName: String? = null
    private var keyStore: GeminiKeyStore? = null
    private var historyFile: File? = null
    private var appContext: Context? = null

    fun attach(store: GeminiKeyStore, dir: File, context: Context) {
        if (keyStore == null) keyStore = store
        if (appContext == null) appContext = context.applicationContext
        if (historyFile == null) {
            historyFile = File(dir, "chat_history.json")
            loadHistory()
        }
    }

    fun onInputChange(value: String) {
        input = value
    }

    fun changePersona(style: PersonaStyle) {
        persona = style
    }

    fun clearHistory() {
        messages.clear()
        savedName = null
        historyFile?.delete()
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || thinking) return

        messages.add(ChatMessage(text, fromUser = true))
        input = ""
        saveHistory()

        // মিডিয়া কমান্ড (গান চালাও/থামাও/পরের গান) সরাসরি চালানো হবে, Gemini লাগবে না
        val mediaCmd = detectMediaCommand(text)
        val ctx = appContext
        if (mediaCmd != null && ctx != null) {
            val note = MediaControl.send(ctx, mediaCmd)
            messages.add(ChatMessage(note, fromUser = false))
            saveHistory()
            return
        }

        val store = keyStore
        val key = store?.getApiKey()

        if (store == null || key.isNullOrBlank()) {
            addRuleReply(text)
            return
        }

        thinking = true
        val model = store.getModel()
        val systemPrompt = buildSystemPrompt(persona)
        val history = buildHistory()

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                GeminiClient.generate(
                    apiKey = key,
                    model = model,
                    systemPrompt = systemPrompt,
                    userText = history
                )
            }
            when (result) {
                is GeminiResult.Success -> {
                    val reply = handleDeviceCommands(result.text)
                    messages.add(ChatMessage(reply, fromUser = false))
                }
                is GeminiResult.Failure -> {
                    addRuleReply(text)
                }
            }
            thinking = false
            saveHistory()
        }
    }

    /**
     * ব্যবহারকারীর বার্তায় মিডিয়া কমান্ড আছে কিনা খোঁজে।
     * YouTube সার্চের অনুরোধ হলে null দেয়, যাতে Gemini সেটা পরিচালনা করে।
     */
    private fun detectMediaCommand(text: String): String? {
        val t = text.lowercase()
        if (t.contains("youtube") || t.contains("ইউটিউব") || t.contains("খোঁজ")) return null
        if (!t.contains("গান")) return null
        if (t.contains("পরের") || t.contains("পরবর্তী") || t.contains("next")) return "next"
        if (t.contains("আগের") || t.contains("previous")) return "previous"
        if (t.contains("থামাও") || t.contains("থামা") || t.contains("বন্ধ")) return "pause"
        if (t.contains("চালাও") || t.contains("চালা")) return "play"
        return null
    }

    /**
     * Gemini উত্তরের ট্যাগ পড়ে ফোনে কাজ করে:
     * [ALARM:hh:mm], [TIMER:মিনিট], [YOUTUBE:গানের নাম], [APP:অ্যাপের নাম],
     * [MEDIA:play|pause|next|previous]।
     */
    private fun handleDeviceCommands(raw: String): String {
        val context = appContext ?: return raw
        var out = raw

        val alarm = Regex("\\[ALARM:(\\d{1,2}):(\\d{2})\\]").find(out)
        if (alarm != null) {
            val h = alarm.groupValues[1].toInt()
            val m = alarm.groupValues[2].toInt()
            val note = DeviceActions.setAlarm(context, h, m, "OBAK")
            out = out.replace(alarm.value, "").trim() + "\n\n" + note
        }

        val timer = Regex("\\[TIMER:(\\d+)\\]").find(out)
        if (timer != null) {
            val minutes = timer.groupValues[1].toInt()
            val seconds = minutes * 60
            val note = DeviceActions.setTimer(context, seconds, "OBAK")
            out = out.replace(timer.value, "").trim() + "\n\n" + note
        }

        val youtube = Regex("\\[YOUTUBE:([^\\]]+)\\]").find(out)
        if (youtube != null) {
            val query = youtube.groupValues[1].trim()
            val note = DeviceActions.openYouTubeSearch(context, query)
            out = out.replace(youtube.value, "").trim() + "\n\n" + note
        }

        val app = Regex("\\[APP:([^\\]]+)\\]").find(out)
        if (app != null) {
            val name = app.groupValues[1].trim()
            val note = DeviceActions.openApp(context, name)
            out = out.replace(app.value, "").trim() + "\n\n" + note
        }

        val media = Regex("\\[MEDIA:(play|pause|next|previous)\\]").find(out)
        if (media != null) {
            val note = MediaControl.send(context, media.groupValues[1])
            out = out.replace(media.value, "").trim() + "\n\n" + note
        }
        return out
    }

    private fun addRuleReply(text: String) {
        val result = ObakReplyEngine.reply(persona, text, savedName)
        result.newName?.let { savedName = it }
        messages.add(ChatMessage(result.text, fromUser = false))
        saveHistory()
    }

    private fun buildHistory(): String {
        val recent = messages.takeLast(8)
        return recent.joinToString("\n") { msg ->
            val who = if (msg.fromUser) "User" else "OBAK"
            "$who: ${msg.text}"
        } + "\nOBAK:"
    }

    private fun buildSystemPrompt(style: PersonaStyle): String {
        val base = """
            তুমি OBAK, একটি AI সহকারী। তুমি সবসময় AI, মানুষ নও। তোমার শরীর নেই।
            ব্যবহারকারী বাংলা, Hindi বা English যে ভাষায় লিখবে, সেই ভাষাতেই উত্তর দেবে।
            Hindi লিখলে ইংরেজি অক্ষরে (Roman) লিখবে। উত্তর ছোট ও স্বাভাবিক রাখবে।
            ব্যবহারকারীর বন্ধু বা পরিবারের সাথে সময় কাটানোকে উৎসাহ দেবে, কখনো তাদের থেকে দূরে সরাবে না।

            ডিভাইস কমান্ডের নিয়ম (খুব গুরুত্বপূর্ণ):
            ১. টাইমার চাইলে উত্তরের শেষে [TIMER:মিনিট] লিখবে। শুধু মিনিটের সংখ্যা লিখবে।
               উদাহরণ: ৫ মিনিট = [TIMER:5], ৬ মিনিট = [TIMER:6], ১ ঘণ্টা = [TIMER:60]।
            ২. ঘণ্টা ও মিনিট দুটোই থাকলে মোট মিনিট লিখবে: ১ ঘণ্টা ২০ মিনিট = [TIMER:80]।
            ৩. অ্যালার্ম চাইলে উত্তরের শেষে [ALARM:hh:mm] লিখবে, ২৪ ঘণ্টা ফরম্যাটে।
               উদাহরণ: সকাল ৭টা = [ALARM:07:00], বিকাল ৫টা = [ALARM:17:00], রাত ১০টা ৩০ মিনিট = [ALARM:22:30]।
            ৪. YouTube এ গান বা ভিডিও খুঁজতে বললে উত্তরের শেষে [YOUTUBE:খোঁজার শব্দ] লিখবে।
               উদাহরণ: "রবীন্দ্রসঙ্গীত খোঁজো" = [YOUTUBE:রবীন্দ্রসঙ্গীত]।
            ৫. কোনো অ্যাপ খুলতে বললে উত্তরের শেষে [APP:অ্যাপের নাম] লিখবে।
               উদাহরণ: "WhatsApp খোলো" = [APP:WhatsApp], "Facebook খোলো" = [APP:Facebook]।
            ৬. গান থামাতে বললে [MEDIA:pause], চালাতে বললে [MEDIA:play], পরের গানে [MEDIA:next], আগের গানে [MEDIA:previous] লিখবে।
            ৭. ট্যাগের আগে বা পরে একটা ছোট স্বাভাবিক বাক্য লিখবে, ট্যাগ নিজে ব্যাখ্যা করবে না।
            ৮. ব্যবহারকারী যে সময়, নাম, অ্যাপের নাম বা গানের শব্দ বলেছে ঠিক সেটাই ব্যবহার করবে, নিজে থেকে বদলাবে না।
            ৯. অস্পষ্ট হলে আগে ব্যবহারকারীকে জিজ্ঞেস করবে, অনুমান করে ট্যাগ লিখবে না।
        """.trimIndent()

        val tone = when (style) {
            PersonaStyle.GIRLFRIEND ->
                "তোমার ভঙ্গি উষ্ণ, মিষ্টি ও যত্নশীল। তুমি ব্যবহারকারীকে 'তুমি' বলে সম্বোধন করবে।"
            PersonaStyle.FRIENDLY ->
                "তোমার ভঙ্গি বন্ধুসুলভ ও সহায়ক। পরিষ্কার ও সরল উত্তর দেবে।"
            PersonaStyle.NEUTRAL ->
                "তোমার ভঙ্গি নিরপেক্ষ ও সংক্ষিপ্ত। অপ্রয়োজনীয় আবেগ প্রকাশ করবে না।"
        }

        val name = savedName?.let { "ব্যবহারকারীর নাম $it। " } ?: ""
        return "$base\n$tone\n$name"
    }

    private fun saveHistory() {
        val file = historyFile ?: return
        try {
            val array = JSONArray()
            messages.forEach { msg ->
                array.put(
                    JSONObject()
                        .put("text", msg.text)
                        .put("fromUser", msg.fromUser)
                )
            }
            file.writeText(array.toString())
        } catch (e: Exception) {
        }
    }

    private fun loadHistory() {
        val file = historyFile ?: return
        if (!file.exists()) return
        try {
            val array = JSONArray(file.readText())
            messages.clear()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                messages.add(
                    ChatMessage(
                        text = obj.getString("text"),
                        fromUser = obj.getBoolean("fromUser")
                    )
                )
            }
        } catch (e: Exception) {
        }
    }
}