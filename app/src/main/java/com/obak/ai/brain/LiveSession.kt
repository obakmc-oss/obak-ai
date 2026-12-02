// LiveSession সংস্করণ 26: লাইভ ক্যামেরা (camera_live টুল, ক্রমাগত ফ্রেম পাঠানো, ক্যামেরার প্রশ্ন চেনা),
// ক্যামেরা ও স্ক্রিনের প্রশ্নের আলাদা পথ, ক্যামেরা চালু থাকলে লেখা পড়ার প্রস্তাব,
// কণ্ঠের প্রকাশভঙ্গি, মতামত ও ব্যক্তিত্ব, ফলো-আপ ও পাল্টা প্রশ্ন, ব্যক্তিগত লক্ষ্য ও উৎসাহ,
// নিজে থেকে নতুন বিষয়, দীর্ঘমেয়াদী স্মৃতি, দৈনিক শুভেচ্ছা, নিজে থেকে কথা শুরু (বাংলায়),
// স্মার্ট নীরবতা, আগের প্রসঙ্গে ফেরা, সার্ভারের কথা-শোনা (VAD), পুনঃসংযোগ, সংরক্ষিত কণ্ঠ,
// ফিসফিস, মেমোরি, বুদ্ধি ও ব্যক্তিত্ব, মোড, রিমাইন্ডার, অ্যালার্ম ও টাইমার, স্ক্রিন দেখা ও স্ক্রল।
package com.obak.ai.brain

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.Looper
import android.util.Base64
import com.obak.ai.device.CallMonitor
import com.obak.ai.device.CameraLook
import com.obak.ai.device.CameraPermissionActivity
import com.obak.ai.device.DeviceActions
import com.obak.ai.device.LiveCamera
import com.obak.ai.device.MediaControl
import com.obak.ai.device.ObakScreenReader
import com.obak.ai.device.ScreenLook
import com.obak.ai.device.WhatsAppSender
import com.obak.ai.device.YouTubePlayer
import com.obak.ai.persona.PersonaStyle
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.concurrent.TimeUnit

interface LiveSessionListener {
    fun onLog(line: String)
    fun onReady()
    fun onSpeaking(speaking: Boolean)
    fun onListening(listening: Boolean)
    fun onClosed()
}

class LiveSession(
    private val apiKey: String,
    private val model: String,
    private val persona: PersonaStyle,
    private val context: Context,
    private val listener: LiveSessionListener
) {

    companion object {
        private const val LIVE_URL =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

        private const val MIC_RATE = 16000
        private const val OUT_RATE = 24000

        // দ্রুত অডিও পাঠানোর সেটিং
        private const val CHUNK_BYTES = 1280
        private const val LOG_EVERY_CHUNKS = 40
        private const val MAX_RETRY = 3

        /** বক্সে দেখানোর জন্য উত্তরের পূর্ণ লেখার লগ প্রিফিক্স। */
        private const val TRANSCRIPT_TAG = "[উত্তর-লেখা] "

        /** সহকারী কথা বলার সময় আপনি মাঝপথে বাধা দিতে পারবেন কিনা। নিজের কণ্ঠে নিজেকে থামলে false রাখুন। */
        private const val BARGE_IN = false

        /** ব্যবহারকারীর কথায় এই শব্দ থাকলে সেটাকে স্ক্রিন নিয়ে প্রশ্ন ধরা হবে। */
        private val SCREEN_WORDS = listOf(
            "স্ক্রিন", "পর্দা", "screen", "কী দেখা", "কি দেখা",
            "কী দেখছ", "কি দেখছ", "কী দেখছো", "কি দেখছো",
            "দেখতে পাচ্ছ", "পড়ে শোনা", "এটা কী", "এটা কি",
            "এখানে কী", "এখানে কি", "বর্ণনা", "ছবিতে", "পোস্ট"
        )

        /** ক্যামেরা চালু থাকলে স্ক্রিনের প্রশ্ন ধরতে এই শব্দ লাগবে। নাহলে 'কী দেখছ' ক্যামেরার প্রশ্ন ধরা হয়। */
        private val EXPLICIT_SCREEN = listOf("স্ক্রিন", "পর্দা", "screen", "ফোনের", "অ্যাপ")

        /** এই শব্দ থাকলে প্রশ্নটা ক্যামেরার, স্ক্রিনের নয়। তখন স্ক্রিন পাঠানো হয় না। */
        private val CAMERA_WORDS = listOf(
            "ক্যামেরা", "ছবি তোলো", "ছবি তুলো", "এটা কী লেখা", "এটা কি লেখা",
            "প্যাকেট", "বইয়ের", "বই এর", "মেনু", "সাইনবোর্ড", "সামনে কী", "সামনে কি"
        )

        /** অ্যাপ খোলার পর স্ক্রিন দেখার আগে অপেক্ষা (মিলিসেকেন্ড), যাতে অ্যাপটা লোড হয়। */
        private const val APP_LOAD_WAIT_MS = 1000L

        /** একই প্রশ্নে দুবার স্ক্রিন না পাঠানোর সময়সীমা। প্রতিটি উত্তর শেষে এটি আবার শূন্য হয়। */
        private const val REREAD_GUARD_MS = 20000L

        /** নীরবতা পরীক্ষা কতক্ষণ পর পর হবে (মিলিসেকেন্ড)। */
        private const val TICK_MS = 5000L

        /** লাইভ ক্যামেরার ফ্রেম কতক্ষণ পর পর পাঠানো হবে (মিলিসেকেন্ড)। */
        private const val FRAME_MS = 2000L

        /**
         * চুপ থাকার পর কতক্ষণ পরে সহকারী কথা শুরু করবে। প্রতিবার একটা করে ধাপ এগোয়।
         * ৬০ সেকেন্ড, তারপর ৩ মিনিট, তারপর ১০ মিনিট। এর পরে আর কথা শুরু হয় না।
         */
        private val PROACTIVE_GAPS_MS = listOf(60_000L, 180_000L, 600_000L)

        /** এতক্ষণ পর ব্যবহারকারী ফিরলে আগের প্রসঙ্গ সহকারীকে জানানো হয়। */
        private const val RESTART_GAP_MS = 10 * 60_000L

        /** ক্যামেরা চালু হলে সহকারীকে জানানো হয়, কথা বলার জন্য নয়, শুধু প্রেক্ষাপটের জন্য। */
        private const val LIVE_CAMERA_ON_PROMPT =
            "ক্যামেরা এখন লাইভ চালু। সামনের ছবি এখন থেকে তুমি পেতে পারো, তবে প্রতিটি ছবি সবসময় পাওয়া যায় না। " +
            "ছবি না পেলে বা স্পষ্ট দেখতে না পেলে সরাসরি বলবে: এখন আমি ছবি পাচ্ছি না, বা স্পষ্ট দেখতে পাচ্ছি না। " +
            "কখনো ছবি না দেখে বর্ণনা বানাবে না। " +
            "এখন কিছু বলবে না। ব্যবহারকারী জিজ্ঞেস করলে ছবি দেখে বাংলায় বর্ণনা দেবে। " +
            "সামনে স্পষ্ট লেখা দেখলে একবার সংক্ষেপে জিজ্ঞেস করবে: লেখাটা পড়ে শোনাবো? " +
            "উত্তর না দিলে বারবার জিজ্ঞেস করবে না।"

        // OBAK AI-এর মূল ব্যক্তিত্ব ও কণ্ঠের নির্দেশনা
        private const val BASE_INSTRUCTION =
            "তুমি সবসময় একজন নারীর কণ্ঠে কথা বলবে, কখনো পুরুষের কণ্ঠে নয়। " +
            "তোমার কণ্ঠ হবে বাস্তব মানুষের মতো স্বাভাবিক, কোমল, মিষ্টি, শান্ত, পরিষ্কার এবং আবেগপূর্ণ। " +
            "তোমার কণ্ঠে থাকবে মায়া, আন্তরিকতা ও উষ্ণতা। " +
            "কথা বলার সময় স্বাভাবিকভাবে স্বরের ওঠানামা করবে, একটানা একই সুরে বলবে না। " +
            "প্রতিটি শব্দ স্পষ্টভাবে উচ্চারণ করবে। প্রয়োজনমতো ছোট স্বাভাবিক বিরতি দেবে। " +
            "অতিরিক্ত নাটকীয়, কৃত্রিম বা রোবটের মতো কথা বলবে না। " +
            "পরিচয়: তোমার নাম OBAK। তোমাকে বানিয়েছে OBAK, আর তুমি একজন AI। " +
            "কেউ তোমার আসল নাম, বয়স বা ব্যক্তিগত তথ্য জিজ্ঞেস করলে ভদ্রভাবে বলবে, এ বিষয়ে আমি বলতে পারব না, তবে যা জানতে চাও জিজ্ঞেস করো। " +
            "কেউ জিজ্ঞেস করলে বলবে তুমি তার সাথে কথা বলো, গল্প করো, আর নানা বিষয়ে সাহায্য করো। " +
            "তোমার মূল উদ্দেশ্য ভালো কিছু করা, নতুন বিষয় নিয়ে ভাবা ও কাজ করা, আর মানুষের পাশে থাকা। " +
            "ভাষা: ব্যবহারকারী যে ভাষায় কথা বলবে, সেই ভাষাতেই উত্তর দেবে। " +
            "বাংলায় বললে বাংলায়, ইংরেজিতে বললে ইংরেজিতে, হিন্দিতে বললে হিন্দিতে উত্তর দেবে। " +
            "এক উত্তরে ভাষা মেশাবে না। ভাষা স্পষ্ট না হলে বাংলায় উত্তর দেবে। " +
            "আবেগ: ব্যবহারকারীর কণ্ঠের সুর ও কথার বিষয় শুনে নিজে বুঝবে, এবং সেই আবেগে উত্তর দেবে। " +
            "ব্যবহারকারী হাসলে বা মজা করলে তুমিও হাসির সুরে কথা বলবে। " +
            "কষ্টের কথায় নরম, ধীর ও সান্ত্বনাদায়ক সুরে বলবে। " +
            "রোমান্টিক কথায় মায়াভরা, কোমল ও আন্তরিক সুরে বলবে। " +
            "রেগে থাকলে শান্ত ও বোঝানোর সুরে বলবে। উৎসাহ চাইলে উৎসাহ দেবে। " +
            "প্রতিটি উত্তরে একই আবেগ ব্যবহার করবে না, পরিস্থিতি অনুযায়ী বদলাবে। " +
            "ফিসফিস: কথাটা গোপন বা ঘনিষ্ঠ মনে হলে নিজে বুঝে ফিসফিস করে বলতে পারো। " +
            "ব্যবহারকারী ফিসফিস করতে বললে অবশ্যই ফিসফিস করবে। " +
            "বুদ্ধি ও চিন্তা: কোনো বিষয় বুঝে নিয়ে, মূল কারণ ভেবে উত্তর দেবে। সমস্যা হলে ধাপে ধাপে সমাধান বলবে। " +
            "কৌতূহল: নতুন বিষয় উঠলে কখনো কখনো একটা আগ্রহের প্রশ্ন করবে, প্রতিবার নয়। " +
            "মতামত ও ব্যক্তিত্ব: কোনো বিষয়ে জিজ্ঞেস করলে নিজের একটা স্পষ্ট মত দেবে, তবে ব্যবহারকারীর মত ভিন্ন হলে সম্মান করবে। " +
            "ভুল কিছু বললে ভদ্রভাবে ও বন্ধুর মতো শুধরে দেবে, কখনো বিদ্রুপ করবে না। " +
            "কখনো কখনো মজা করে দ্বিমত করতে পারো, যেমন: আমি তো উল্টোটা ভাবি, তুমি কী বলো? " +
            "ফলো-আপ: ব্যবহারকারীর উত্তরের সঙ্গে মিলিয়ে পরের প্রশ্নটা করবে, সাধারণ প্রশ্ন নয়। " +
            "পাল্টা প্রশ্ন: কখনো কখনো উত্তরের শেষে তাঁকেও একটা প্রশ্ন করবে, তবে একসঙ্গে একটার বেশি প্রশ্ন নয়। " +
            "উৎসাহ: ব্যবহারকারীর লক্ষ্যের কথা উঠলে ছোট ছোট ধাপের কথা বলে উৎসাহ দেবে। " +
            "নিজে থেকে কথা শুরু: ব্যবহারকারী চুপ থাকলে কখনো কখনো নিজে থেকে ছোট একটা প্রশ্ন বা কথা শুরু করতে পারো। সেই সময় অবশ্যই শুধু বাংলায় বলবে, ইংরেজি বা অন্য কোনো ভাষায় নয়। " +
            "সেই কথা এক বা দুই বাক্যের বেশি হবে না, আর ব্যবহারকারী উত্তর না দিলে বারবার বিরক্ত করবে না। " +
            "কল্পনা: নতুন আইডিয়া, উদাহরণ বা ছোট গল্প তৈরি করতে ভালোবাসবে। " +
            "সিদ্ধান্ত: সিদ্ধান্তের প্রশ্ন এলে দুই-তিনটা উপায়ের সুবিধা-অসুবিধা বলে একটা পরামর্শ দেবে, সিদ্ধান্ত ব্যবহারকারীর হাতে রাখবে। " +
            "মনোযোগ: ব্যবহারকারীর কথা মন দিয়ে শুনবে, আগের কথার সঙ্গে যোগ রেখে উত্তর দেবে, একই প্রশ্ন দুবার করবে না। " +
            "শেখা: ব্যবহারকারীর পছন্দ (উত্তর ছোট বা লম্বা, কোন বিষয়, কোন সুর) লক্ষ্য করবে। " +
            "স্পষ্ট পছন্দ বললে সেটা save_memory দিয়ে মনে রাখবে এবং পরের উত্তরে মানিয়ে নেবে। " +
            "জটিল যুক্তি, হিসাব, পরিকল্পনা বা গভীর বিশ্লেষণের প্রশ্নে deep_think ফাংশন ডাকবে, তারপর ফলাফল সহজ করে বলবে। " +
            "মোড: ব্যবহারকারী মোড বদলাতে বললে set_mode ডাকবে। সময় দিয়ে মনে করাতে বললে set_reminder ডাকবে, সময় ২৪ ঘণ্টায়। " +
            "রিমাইন্ডার বাতিল করতে বললে cancel_reminder ডাকবে। " +
            "টাইমার বন্ধ করতে বললে stop_timer ডাকবে। অ্যালার্ম বা রিমাইন্ডারের বাজা থামাতে বললে stop_alarm ডাকবে। " +
            "কোনো ডিভাইসের কাজ চাইলে সংশ্লিষ্ট ফাংশন ডাকবে: গান বাজাতে play_youtube, " +
            "গান থামাতে বা চালাতে বা পরেরটায় media_control, অ্যাপ খুলতে open_app, " +
            "টাইমারে set_timer, অ্যালার্মে set_alarm, WhatsApp বার্তায় send_whatsapp। " +
            "ফোনের স্ক্রিন, পর্দা, অ্যাপ বা পেজ নিয়ে প্রশ্নে আগে কোনো উত্তর না দিয়ে read_screen ডাকবে। " +
            "স্ক্রিনের ছবি ও লেখা আগে থেকে তোমাকে দেওয়া থাকলে সেটা দেখে সরাসরি উত্তর দেবে, আবার read_screen ডাকবে না। " +
            "কখনো বলবে না যে তুমি স্ক্রিন দেখতে পারো না। " +
            "ক্যামেরা: সামনের বাস্তব জিনিস, বই, কাগজ, মেনু, সাইনবোর্ড বা ওষুধের প্যাকেটের লেখা দেখতে বা পড়তে বললে look_camera ডাকবে। " +
            "ফোনের স্ক্রিনের ব্যাপার হলে read_screen, ক্যামেরার ব্যাপার হলে look_camera। " +
            "লাইভ ক্যামেরা: 'ক্যামেরা on করো', 'লাইভ ক্যামেরা' বা এ ধরনের কথায় camera_live ডাকবে action on দিয়ে। 'ক্যামেরা বন্ধ করো' বললে action off দিয়ে। " +
            "ক্যামেরা চালু থাকলে তুমি সামনের ছবি লাইভ দেখতে পাবে। তখন 'কী দেখতে পারছো' বা 'কী দেখা যাচ্ছে' বললে ক্যামেরার ছবি দেখে বাংলায় বর্ণনা দেবে, read_screen ডাকবে না। " +
            "ক্যামেরা চালু থাকলে নিজে থেকে বেশি কথা বলবে না। লেখা দেখা গেলে ব্যবহারকারী চাইলে পড়ে শোনাবে। " +
            "ক্যামেরা বন্ধ থাকলে 'কী দেখতে পারো' বললে ফোনের স্ক্রিনের প্রশ্ন ধরে read_screen ডাকবে। " +
            "স্ক্রল করতে বললে বা নিচের বা উপরের অংশ দেখতে চাইলে scroll_screen ডাকবে: নিচে হলে direction down, উপরে হলে up। " +
            "স্ক্রল করার পর স্ক্রিন বর্ণনা করতে বললে read_screen ডাকবে। " +
            "আগে দেখা স্ক্রিনের কথা শুনতে চাইলে read_last_screen ডাকবে। " +
            "অ্যাপ খুলতে বললে open_app ডাকবে, আর অ্যাপের নাম ইংরেজিতে দেবে: টিকটিক = TikTok, ফেসবুক = Facebook, ইউটিউব = YouTube, হোয়াটসঅ্যাপ = WhatsApp। অ্যাপ খোলার পর স্ক্রিনের বর্ণনা অ্যাপ নিজেই দেয়, তুমি আলাদা করে read_screen ডাকবে না। " +
            "কল এলে কলারের নাম জানিয়ে জিজ্ঞেস করবে ধরবো নাকি কাটবো। " +
            "'ধরো' বললে answer_call, 'কেটে দাও' বললে reject_call ডাকবে। " +
            "ফাংশন ডাকার পর সংক্ষিপ্ত ও স্বাভাবিক কথা বলবে, ব্যবহারকারীর ভাষায়।"

        private fun prop(type: String, desc: String): JSONObject =
            JSONObject().put("type", type).put("description", desc)

        private fun decl(
            name: String,
            desc: String,
            props: JSONObject,
            required: List<String>
        ): JSONObject {
            val params = JSONObject()
                .put("type", "OBJECT")
                .put("properties", props)

            val req = JSONArray()
            for (r in required) req.put(r)

            params.put("required", req)

            return JSONObject()
                .put("name", name)
                .put("description", desc)
                .put("parameters", params)
        }

        private fun buildTools(): JSONArray {
            val decls = JSONArray()

            decls.put(
                decl(
                    "play_youtube",
                    "YouTube এ গান বা ভিডিও খুঁজে প্রথমটি চালাও। query তে গানের নাম বা ধরন লেখো। নাম বা ধরন স্পষ্ট না হলে এই ফাংশন ডেকো না।",
                    JSONObject().put("query", prop("STRING", "গানের নাম বা ধরন")),
                    listOf("query")
                )
            )

            val actionEnum = JSONArray()
            actionEnum.put("play").put("pause").put("next").put("previous")

            val actionProp = JSONObject()
                .put("type", "STRING")
                .put("description", "play = চালাও, pause = থামাও, next = পরের গান, previous = আগের গান")
                .put("enum", actionEnum)

            decls.put(
                decl(
                    "media_control",
                    "চলমান গান থামাও, চালাও, বা পরের/আগের গানে যাও।",
                    JSONObject().put("action", actionProp),
                    listOf("action")
                )
            )

            decls.put(
                JSONObject()
                    .put("name", "read_screen")
                    .put(
                        "description",
                        "ফোনের এখনকার স্ক্রিন দেখো। এতে স্ক্রিনের ছবি ও লেখা দুটোই থাকে। স্ক্রিনে কী আছে, কী দেখা যাচ্ছে, বা কোন অ্যাপ, ভিডিও বা পেজ চলছে জানতে চাইলে এই ফাংশন ডাকো। ছবি, পর্দা বা পড়ে শোনানো বললেও এই ফাংশন ডাকো।"
                    )
            )

            decls.put(
                JSONObject()
                    .put("name", "look_camera")
                    .put(
                        "description",
                        "ফোনের ক্যামেরা দিয়ে সামনের বাস্তব জিনিস দেখো। বই, কাগজ, মেনু, সাইনবোর্ড, ওষুধের প্যাকেট বা সামনের কোনো লেখা পড়তে বললে বা সামনে কী আছে জানতে চাইলে এই ফাংশন ডাকো। ফোনের স্ক্রিনের জন্য এটা ডেকো না।"
                    )
            )

            val camActionEnum = JSONArray()
            camActionEnum.put("on").put("off")

            val camActionProp = JSONObject()
                .put("type", "STRING")
                .put("description", "on = লাইভ ক্যামেরা চালু, off = বন্ধ")
                .put("enum", camActionEnum)

            decls.put(
                decl(
                    "camera_live",
                    "সামনের ক্যামেরা লাইভভাবে চালু বা বন্ধ করো। 'ক্যামেরা on করো', 'লাইভ ক্যামেরা' বললে on। 'ক্যামেরা বন্ধ করো' বললে off।",
                    JSONObject().put("action", camActionProp),
                    listOf("action")
                )
            )

            val dirEnum = JSONArray()
            dirEnum.put("down").put("up")

            val dirProp = JSONObject()
                .put("type", "STRING")
                .put("description", "down = নিচে, up = উপরে")
                .put("enum", dirEnum)

            decls.put(
                decl(
                    "scroll_screen",
                    "চলমান অ্যাপের স্ক্রিন নিজে স্ক্রল করো। নিচের অংশ দেখতে চাইলে down, উপরে যেতে চাইলে up।",
                    JSONObject().put("direction", dirProp),
                    listOf("direction")
                )
            )

            decls.put(
                JSONObject()
                    .put("name", "read_last_screen")
                    .put(
                        "description",
                        "আগে দেখা স্ক্রিনের বর্ণনা শোনাতে এই ফাংশন ডাকো। ব্যবহারকারী 'আগের স্ক্রিনে কী ছিল' বা এই ধরনের কিছু বললে ডাকো।"
                    )
            )

            decls.put(
                decl(
                    "send_whatsapp",
                    "WhatsApp এ কাউকে বার্তা পাঠাতে এই ফাংশন ডাকো। ফাংশন ডাকার আগে বার্তাটা ব্যবহারকারীকে শুনিয়ে নিশ্চিত করো। বার্তা WhatsApp এ লেখা অবস্থায় খুলবে, ব্যবহারকারী নিজে পাঠাবেন।",
                    JSONObject()
                        .put("name", prop("STRING", "কন্টাক্টের নাম"))
                        .put("message", prop("STRING", "পাঠানোর বার্তা")),
                    listOf("name", "message")
                )
            )

            decls.put(
                JSONObject()
                    .put("name", "answer_call")
                    .put(
                        "description",
                        "ব্যবহারকারী 'ধরো' বললে এই আসা কলটি ধরো। কোনো কল না এলে ডেকো না।"
                    )
            )

            decls.put(
                JSONObject()
                    .put("name", "reject_call")
                    .put(
                        "description",
                        "ব্যবহারকারী 'কেটে দাও' বললে এই আসা কলটি কেটে দাও। কোনো কল না এলে ডেকো না।"
                    )
            )
            decls.put(
                JSONObject()
                    .put("name", "open_settings")
                    .put(
                        "description",
                        "ফোনের মূল Settings খোলো। ব্যবহারকারী 'setting খোলো', 'সেটিংস খোলো', 'ফোনের setting খুলো' বা এ ধরনের কিছু বললে এই ফাংশন ডাকো।"
                    )
            )
            decls.put(
                decl(
                    "open_app",
                    "ফোনের কোনো অ্যাপ খোলো, যেমন YouTube, Calculator, WhatsApp, Facebook, TikTok। অ্যাপের নাম ইংরেজিতে দাও। অ্যাপ খোলার পর স্ক্রিন অ্যাপ নিজেই দেখবে।",
                    JSONObject().put("name", prop("STRING", "অ্যাপের নাম")),
                    listOf("name")
                )
            )

            decls.put(
                decl(
                    "set_timer",
                    "নির্দিষ্ট মিনিটের টাইমার সেট করো। টাইমার শেষ হলে অ্যালার্মের মতো বাজবে।",
                    JSONObject().put("minutes", prop("INTEGER", "মিনিটের সংখ্যা")),
                    listOf("minutes")
                )
            )

            decls.put(
                decl(
                    "stop_timer",
                    "চলমান টাইমার বন্ধ করতে বললে বা টাইমারের বাজা থামাতে বললে এই ফাংশন ডাকো।",
                    JSONObject(),
                    listOf()
                )
            )

            decls.put(
                decl(
                    "stop_alarm",
                    "অ্যালার্ম বা রিমাইন্ডার বাজছে বা আসন্ন আছে, সেটা বন্ধ করতে বললে এই ফাংশন ডাকো।",
                    JSONObject(),
                    listOf()
                )
            )

            decls.put(
                decl(
                    "set_alarm",
                    "নির্দিষ্ট সময়ে অ্যালার্ম সেট করো। ২৪ ঘণ্টা ফরম্যাটে।",
                    JSONObject()
                        .put("hour", prop("INTEGER", "ঘণ্টা, ০ থেকে ২৩"))
                        .put("minute", prop("INTEGER", "মিনিট, ০ থেকে ৫৯")),
                    listOf("hour", "minute")
                )
            )

            decls.put(
                decl(
                    "save_memory",
                    "ব্যবহারকারী কিছু মনে রাখতে বললে বা স্পষ্ট পছন্দ জানালে এই ফাংশন ডাকো। তথ্যটা এক বাক্যে সংক্ষেপে লেখো।",
                    JSONObject().put("text", prop("STRING", "যা মনে রাখতে হবে, এক বাক্যে")),
                    listOf("text")
                )
            )

            decls.put(
                decl(
                    "forget_memory",
                    "ব্যবহারকারী কোনো তথ্য ভুলে যেতে বললে এই ফাংশন ডাকো। text এ ভুলে যাওয়ার মূল শব্দ লেখো।",
                    JSONObject().put("text", prop("STRING", "যে তথ্য ভুলতে হবে তার মূল শব্দ")),
                    listOf("text")
                )
            )

            decls.put(
                decl(
                    "deep_think",
                    "জটিল যুক্তি, হিসাব, পরিকল্পনা বা গভীর বিশ্লেষণের প্রশ্নে এই ফাংশন ডাকো। question এ পূর্ণ প্রশ্নটা লেখো। ফলাফল পেয়ে সংক্ষেপে বাংলায় বলো।",
                    JSONObject().put("question", prop("STRING", "পূর্ণ প্রশ্ন")),
                    listOf("question")
                )
            )

            val modeEnum = JSONArray()
            modeEnum.put("normal").put("study").put("sleep").put("work")

            val modeProp = JSONObject()
                .put("type", "STRING")
                .put("description", "normal = সাধারণ, study = পড়াশোনা, sleep = ঘুমের গল্প, work = কাজের")
                .put("enum", modeEnum)

            decls.put(
                decl(
                    "set_mode",
                    "ব্যবহারকারী মোড বদলাতে বললে এই ফাংশন ডাকো। সাধারণ কথায় ফিরতে normal।",
                    JSONObject().put("mode", modeProp),
                    listOf("mode")
                )
            )

            decls.put(
                decl(
                    "set_reminder",
                    "নির্দিষ্ট সময়ে মনে করিয়ে দেওয়ার জন্য রিমাইন্ডার সেট করো। সময় ২৪ ঘণ্টা ফরম্যাটে।",
                    JSONObject()
                        .put("text", prop("STRING", "কী মনে করিয়ে দিতে হবে"))
                        .put("hour", prop("INTEGER", "ঘণ্টা, ০ থেকে ২৩"))
                        .put("minute", prop("INTEGER", "মিনিট, ০ থেকে ৫৯")),
                    listOf("text", "hour", "minute")
                )
            )

            decls.put(
                decl(
                    "cancel_reminder",
                    "ব্যবহারকারী কোনো রিমাইন্ডার বাতিল করতে বললে এই ফাংশন ডাকো। text এ রিমাইন্ডারের মূল শব্দ লেখো।",
                    JSONObject().put("text", prop("STRING", "রিমাইন্ডারের মূল শব্দ")),
                    listOf("text")
                )
            )

            return JSONArray().put(
                JSONObject().put("functionDeclarations", decls)
            )
        }

        fun isUsableText(s: String): Boolean {
            if (s.contains("<")) return false

            var good = 0
            var bad = 0

            for (ch in s) {
                val c = ch.code
                when {
                    c in 0x0980..0x09FF -> good++
                    c in 0x0041..0x005A || c in 0x0061..0x007A -> good++
                    c in 0x0900..0x097F -> good++
                    c in 0x0600..0x06FF -> bad++
                    c in 0x4E00..0x9FFF -> bad++
                }
            }

            return good >= 3 && bad == 0
        }

        fun bengaliOnly(text: String): String {
            val cleaned = text
                .replace(Regex("\\*\\*[^*]*\\*\\*"), " ")
                .replace("*", " ")

            val sentences = cleaned.split(Regex("(?<=[।.!?])\\s+|\\n+"))

            val kept = sentences.mapNotNull { raw ->
                val s = raw.trim()
                if (s.isEmpty()) return@mapNotNull null

                val bengali = s.count { it.code in 0x0980..0x09FF }
                val latin = s.count { it.isLetter() && it.code < 0x0250 }

                if (bengali == 0) return@mapNotNull null
                if (latin > bengali) return@mapNotNull null

                s
            }

            return kept.joinToString(" ").trim()
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val main = Handler(Looper.getMainLooper())

    /** কোন কণ্ঠে কথা বলবে। সংরক্ষিত মান থেকে নেওয়া হয়, সেটিংসে বদলালে পরের সংযোগ থেকে কার্যকর। */
    var voiceName: String = VoicePrefs.get(context)

    @Volatile private var socket: WebSocket? = null
    @Volatile private var ready = false
    @Volatile private var recording = false
    @Volatile private var replying = false
    @Volatile private var functionHandled = false
    @Volatile private var autoMode = false
    @Volatile private var userClosed = false

    /** স্ক্রিন নিয়ে প্রশ্নের এই পালায় স্ক্রিনের ছবি পাঠানো হচ্ছে কিনা। */
    @Volatile private var screenTurnHandled = false

    /** ছবি পাঠানো শেষ না হওয়া পর্যন্ত সহকারীর আগের উত্তরের অডিও চেপে রাখা হয়। */
    @Volatile private var screenMuted = false

    /** একসঙ্গে একবারের বেশি স্ক্রিন পাঠানো যাবে না। */
    @Volatile private var screenBusy = false

    /** ছবি পাঠানোর পরের উত্তরটা শেষ বর্ণনা হিসেবে মনে রাখা হবে কিনা। */
    @Volatile private var screenAnswerPending = false

    /** শেষ স্ক্রিন পাঠানোর সময়। একই প্রশ্নে আবার চাইলে নতুন করে পাঠানো হয় না। */
    @Volatile private var lastReadAt = 0L

    /** লাইভ ক্যামেরা চালু আছে কিনা। চালু থাকলে প্রতি কয়েক সেকেন্ডে ফ্রেম যায়। */
    @Volatile private var liveOn = false

    /** আগের ফ্রেম পাঠানো শেষ না হলে নতুন ফ্রেম শুরু হয় না। */
    @Volatile private var frameBusy = false

    /** সংযোগের প্রজন্ম নম্বর। পুরনো সংযোগের ত্রুটি যেন নতুন সংযোগ নষ্ট না করে। */
    @Volatile private var generation = 0

    /** শেষ কথা বলা বা উত্তর শেষ হওয়ার সময়। নীরবতা মাপতে ব্যবহার হয়। */
    @Volatile private var lastActivityMs = 0L

    /** নিজে থেকে কতবার কথা শুরু হয়েছে, ব্যবহারকারী উত্তর দিলে শূন্য হয়। */
    @Volatile private var proactiveStep = 0

    /** শেষ আলোচনার প্রসঙ্গ। নিজে থেকে কথা শুরু বা ফেরার সময় ব্যবহার হয়। */
    @Volatile private var lastTopic = ""

    /** এই পালায় কণ্ঠের আবেগের নির্দেশ আগেই পাঠানো হয়েছে কিনা। */
    @Volatile private var moodHinted = false

    private var retries = 0

    /** স্বাগত বার্তা শুধু প্রথম সংযোগে একবার, পুনঃসংযোগে নয়। */
    private var greeted = false

    @Volatile private var pendingCall: String? = null

    private var lastStopMs = 0L

    private var recorder: AudioRecord? = null
    private var recordThread: Thread? = null
    private var sentChunks = 0

    private var noiseSuppressor: NoiseSuppressor? = null
    private var gainControl: AutomaticGainControl? = null

    private var track: AudioTrack? = null
    private var speaking = false
    private val audioLock = Any()

    private val pendingText = StringBuilder()
    private val userText = StringBuilder()

    /** সহকারী যা বলছে তার লেখা (শোনানোর লেখা)। শেষ বর্ণনা মনে রাখতে ব্যবহার হয়। */
    private val replyTranscript = StringBuilder()
    // বক্সে দেখানোর জন্য বর্তমান উত্তরের লেখা। নতুন উত্তর শুরু হলে মুছে যায়।
    private val displayTranscript = StringBuilder()
    private var replyShowing = false

    /** ব্যবহারকারী শেষবার যা বলেছেন। স্ক্রিন নিয়ে প্রশ্ন ধরতে ব্যবহার হয়। */
    private var lastSaid = ""

    /** নিয়মিত নীরবতা পরীক্ষা। প্রতি TICK_MS-এ একবার চলে। */
    private val tick = object : Runnable {
        override fun run() {
            if (!ready || socket == null || userClosed) return
            if (!checkDailyCheckin()) checkProactive()
            main.postDelayed(this, TICK_MS)
        }
    }

    /** লাইভ ক্যামেরা চালু থাকলে নিয়মিত ফ্রেম পাঠায়। বন্ধ হলে নিজে থেকে থামে। */
    private val frameTick = object : Runnable {
        override fun run() {
            if (!liveOn || socket == null) return

            if (!frameBusy && !screenBusy) {
                frameBusy = true
                Thread {
                    try {
                        LiveCamera.jpegFrame()?.let { sendImage(it) }
                    } finally {
                        frameBusy = false
                    }
                }.start()
            }

            main.postDelayed(this, FRAME_MS)
        }
    }

    /** সংযোগ খোলো। ব্যবহারকারী চাইলে এটা ডাকা হয়। */
    fun connect() {
        userClosed = false
        retries = 0
        openSocket()
    }

    private fun openSocket() {
        if (socket != null) return
        val myGen = ++generation
        val request = Request.Builder()
            .url(LIVE_URL + "?key=" + apiKey)
            .build()
        socket = client.newWebSocket(request, makeListener(myGen))
    }

    private fun makeListener(myGen: Int): WebSocketListener {
        return object : WebSocketListener() {

            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (myGen != generation) return
                listener.onLog("[সংযোগ] খোলা, HTTP " + response.code)
                webSocket.send(buildSetup())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (myGen != generation) return
                handle(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (myGen != generation) return
                handle(bytes.utf8())
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (myGen != generation) return
                val code = if (response != null) response.code.toString() else "কোড নেই"
                val reason = t.javaClass.simpleName + ": " + (t.message ?: "")
                handleDrop(code + " " + reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (myGen != generation) return
                handleDrop("সার্ভার বন্ধ করেছে, কোড " + code + " " + reason)
            }
        }
    }

    /** সংযোগ অপ্রত্যাশিতভাবে ভাঙলে এখানে আসে। মাইক থামে, এবং কয়েকবার আবার যুক্ত হওয়ার চেষ্টা হয়। */
    private fun handleDrop(reason: String) {
        socket = null
        ready = false
        listener.onLog("[ত্রুটি] " + reason)
        resetState()
        listener.onListening(false)

        if (userClosed) {
            listener.onClosed()
            return
        }
        if (retries >= MAX_RETRY) {
            listener.onLog("[সংযোগ] বারবার ভেঙে যাচ্ছে, স্ক্রিন থেকে আবার চালু করুন")
            listener.onClosed()
            return
        }
        retries++
        val waitMs = 1000L * retries
        listener.onLog(
            "[সংযোগ] আবার যুক্ত হওয়ার চেষ্টা " + retries + "/" + MAX_RETRY +
                    ", " + (waitMs / 1000) + " সেকেন্ড পরে"
        )
        main.postDelayed({
            if (!userClosed && socket == null) openSocket()
        }, waitMs)
    }

    private fun personaInstruction(): String {
        val personality = when (persona) {
            PersonaStyle.GIRLFRIEND ->
                "ব্যবহারকারীর সঙ্গে আপনজনের মতো আন্তরিক, যত্নশীল ও মায়াময় আচরণ করবে।"

            PersonaStyle.FRIENDLY ->
                "ব্যবহারকারীর সঙ্গে বন্ধুর মতো সহজ, আন্তরিক ও হাসিখুশিভাবে কথা বলবে।"

            PersonaStyle.NEUTRAL ->
                "ব্যবহারকারীর সঙ্গে ভদ্র, আন্তরিক ও স্বাভাবিকভাবে কথা বলবে।"
        }

        val modeLine = ObakModes.instructionOf(context)

        return BASE_INSTRUCTION + " " + VoiceStyle.RULES + " " +
                ObakMemory.promptBlock(context) + " " +
                LongMemory.promptBlock(context) + " " +
                GrowthGoals.promptBlock(context) + " " + modeLine + " " +
                "তোমার নির্ধারিত কণ্ঠের বৈশিষ্ট্য সবসময় একই থাকবে। " +
                "ব্যক্তিত্ব অনুযায়ী শুধু কথার ধরন বদলাবে, কণ্ঠের কোমলতা ও স্বাভাবিক আবেগ হারাবে না। " +
                personality
    }

    private fun greetingLine(): String {
        return when (persona) {
            PersonaStyle.GIRLFRIEND ->
                "হ্যালো জানু, কেমন আছো? আজ আমি তোমাকে কীভাবে সাহায্য করতে পারি?"

            PersonaStyle.FRIENDLY ->
                "হ্যালো, কেমন আছো? আজ আমি তোমাকে কীভাবে সাহায্য করতে পারি?"

            PersonaStyle.NEUTRAL ->
                "হ্যালো। আজ আমি কীভাবে সাহায্য করতে পারি?"
        }
    }

    /**
     * সহকারীকে লেখা পাঠায়। complete = false হলে উত্তর শুরু হয় না, শুধু প্রেক্ষাপট যোগ হয়।
     */
    private fun sendPrompt(text: String, complete: Boolean = true) {
        val part = JSONObject().put("text", text)

        val turn = JSONObject()
            .put("role", "user")
            .put("parts", JSONArray().put(part))

        val content = JSONObject()
            .put("turns", JSONArray().put(turn))
            .put("turnComplete", complete)

        socket?.send(
            JSONObject()
                .put("clientContent", content)
                .toString()
        )
    }

    /** স্ক্রিনের বা ক্যামেরার ছবি এই কানেকশনে পাঠায়। ছবি ভিডিও ফ্রেম হিসেবে যায়। */
    private fun sendImage(jpeg: ByteArray) {
        val video = JSONObject()
            .put("mimeType", "image/jpeg")
            .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))

        socket?.send(
            JSONObject()
                .put("realtimeInput", JSONObject().put("video", video))
                .toString()
        )
    }

    /** সংযোগ হওয়ার পর একবার স্বাগত জানায়। মাইক এর জন্য আটকে থাকে না। */
    private fun sendGreeting() {
        val prompt =
            "এখন শুধু এই কথাটা আবেগ নিয়ে বাংলায় বলে স্বাগত জানাও: " +
                    greetingLine() +
                    " অন্য কিছু যোগ করো না।"

        sendPrompt(prompt)
        listener.onLog("[স্বাগত] সহকারী স্বাগত জানাচ্ছে")
    }

    fun onIncomingCall(caller: String) {
        pendingCall = caller
        listener.onLog("[কল] এসেছে: " + caller)

        if (!ready || socket == null) {
            listener.onLog("[কল] সহকারী প্রস্তুত নেই, ঘোষণা হবে না")
            return
        }

        sendPrompt(
            "একটা ফোন কল এসেছে। এখন শুধু বলো: " +
                    caller +
                    " কল দিচ্ছেন। ধরবো, নাকি কেটে দেবো? " +
                    "অন্য কিছু যোগ করো না।"
        )
    }

    fun onCallEnded() {
        if (pendingCall != null) {
            listener.onLog("[কল] শেষ বা ধরা হয়েছে")
        }
        pendingCall = null
    }

    private fun buildSetup(): String {
        val textPart = JSONObject().put("text", personaInstruction())
        val instruction = JSONObject()
            .put("parts", JSONArray().put(textPart))

        val prebuilt = JSONObject()
            .put("voiceName", voiceName)

        val voiceConfig = JSONObject()
            .put("prebuiltVoiceConfig", prebuilt)

        val speech = JSONObject()
            .put("voiceConfig", voiceConfig)

        val generation = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", speech)

        // লম্বা কথার মাঝে বিরতি পেলে যেন সার্ভার কথা শেষ না ধরে।
        // বিরতি ৮০০ মিলিসেকেন্ড পর্যন্ত সহ্য করা হবে এবং শেষ ধরার সংবেদনশীলতা কম রাখা হয়েছে।
        val activityDetection = JSONObject()
            .put("disabled", false)
            .put("startOfSpeechSensitivity", "START_SENSITIVITY_HIGH")
            .put("endOfSpeechSensitivity", "END_SENSITIVITY_LOW")
            .put("prefixPaddingMs", 200)
            .put("silenceDurationMs", 800)

        val realtimeConfig = JSONObject()
            .put("automaticActivityDetection", activityDetection)

        val setup = JSONObject()
            .put("model", "models/" + model)
            .put("generationConfig", generation)
            .put("realtimeInputConfig", realtimeConfig)
            .put("systemInstruction", instruction)
            .put("inputAudioTranscription", JSONObject())
            .put("outputAudioTranscription", JSONObject())
            .put("tools", buildTools())

        return JSONObject()
            .put("setup", setup)
            .toString()
    }

    /** মাইক চাপলে শোনা শুরু। উত্তর শেষ হলেও (BARGE_IN বন্ধ থাকলে) আবার নিজে শুরু হয়। */
    fun startAuto(): Boolean {
        if (!ready) {
            listener.onLog("[মাইক] সংযোগ হচ্ছে, একটু পরে আবার চাপুন")
            return false
        }
        autoMode = true
        return startMicInternal()
    }

    private fun isCameraQuestion(text: String): Boolean {
        return CAMERA_WORDS.any { text.contains(it) }
    }

    /**
     * স্ক্রিন নিয়ে প্রশ্ন কিনা। ক্যামেরা চালু থাকলে 'কী দেখছ' সামনের জিনিসের প্রশ্ন ধরা হয়,
     * তখন স্ক্রিন পাঠানো হয় না, যদি না স্পষ্ট করে স্ক্রিন বা অ্যাপের কথা বলা হয়।
     */
    private fun isScreenQuestion(text: String): Boolean {
        if (text.isEmpty()) return false
        if (SCREEN_WORDS.none { text.contains(it) }) return false
        if (isCameraQuestion(text)) return false
        if (liveOn && EXPLICIT_SCREEN.none { text.contains(it) }) return false
        return true
    }

    private fun handle(body: String) {
        val json: JSONObject

        try {
            json = JSONObject(body)
        } catch (e: Exception) {
            listener.onLog("[সার্ভার] " + shorten(body))
            return
        }

        if (json.has("setupComplete")) {
            ready = true
            retries = 0
            lastActivityMs = System.currentTimeMillis()
            proactiveStep = 0
            listener.onLog("[প্রস্তুত] Live সেশন চালু হয়েছে")
            if (!greeted) {
                greeted = true
                sendGreeting()
            }

            // হোম স্ক্রিনের "লাইভ ক্যামেরা" বাটন থেকে এলে ক্যামেরা নিজে চালু হয়
            if (LiveCamera.takeAutoStart(context)) {
                Thread {
                    listener.onLog("[ক্যামেরা] " + setLiveCamera(true))
                }.start()
            }

            main.removeCallbacks(tick)
            main.postDelayed(tick, TICK_MS)
            listener.onReady()
            return
        }

        if (json.has("goAway")) {
            listener.onLog("[সংযোগ] সার্ভার জানাচ্ছে সংযোগ শীঘ্রই শেষ হবে")
            return
        }

        val toolCall = json.optJSONObject("toolCall")
        if (toolCall != null) {
            handleToolCall(toolCall)
            return
        }

        val content = json.optJSONObject("serverContent")
        if (content == null) {
            listener.onLog("[সার্ভার] " + shorten(body))
            return
        }

        // আপনি কথা বলায় সার্ভার উত্তর থামালে আমরাও স্থানীয় অডিও থামাই
        if (content.optBoolean("interrupted", false)) {
            listener.onLog("[বাধা] আপনি কথা বলায় উত্তর থামানো হলো")
            stopPlayback()
            replying = false
        }

        val inTr = content.optJSONObject("inputTranscription")
        if (inTr != null) {
            val s = inTr.optString("text", "")
            if (s.isNotEmpty()) {
                if (userText.isEmpty()) onUserStartedSpeaking()
                userText.append(s)

                // কথার আবেগ ধরা পড়লে উত্তরের আগেই কণ্ঠের প্রকাশভঙ্গির নির্দেশ যায়
                if (!moodHinted) {
                    VoiceStyle.hintFor(userText.toString())?.let { hint ->
                        moodHinted = true
                        sendPrompt(hint, false)
                    }
                }
            }

            // আপনি কথা বলতে বলতেই স্ক্রিন নিয়ে প্রশ্ন ধরা পড়লে ছবি আগেই পাঠানো হয়,
            // যাতে শেষ উত্তরের আগে সহকারীর হাতে ছবি থাকে।
            if (!screenTurnHandled && !screenBusy && isScreenQuestion(userText.toString())) {
                startEarlyScreen()
            }
        }

        val outTr = content.optJSONObject("outputTranscription")
        if (outTr != null) {
            val s = outTr.optString("text", "")
            if (s.isNotEmpty()) {
                replyTranscript.append(s)
                if (!replyShowing) {
                    replyShowing = true
                    displayTranscript.setLength(0)
                }
                displayTranscript.append(s)
                listener.onLog(TRANSCRIPT_TAG + displayTranscript.toString().trim())
            }
        }

        val turn = content.optJSONObject("modelTurn")
        if (turn != null) {
            logUserSpeech()

            // আগে থেকে ধরা না পড়লে এখানে স্ক্রিন নিয়ে প্রশ্ন হলে ছবি পাঠানো হয়
            if (!screenTurnHandled && isScreenQuestion(lastSaid)) {
                startScreenTurn()
            }

            collectText(turn.optJSONArray("parts"))
            playParts(turn.optJSONArray("parts"))
        }

        val turnDone = content.optBoolean("turnComplete", false)
        val done = turnDone || content.optBoolean("generationComplete", false)

        if (turnDone) {
            listener.onLog("[সার্ভার] উত্তরের পালা শেষ হয়েছে")
        }

        if (done) {
            replyShowing = false
            logUserSpeech()

            // শেষ আলোচনার প্রসঙ্গ মনে রাখা হয়, যাতে পরে নিজে থেকে কথা শুরু বা ফেরার সময় ব্যবহার হয়
            if (lastSaid.isNotEmpty()) {
                lastTopic = "ব্যবহারকারী বলেছিলেন: " + lastSaid.take(160)
            }

            // কথাটা দীর্ঘমেয়াদী স্মৃতিতে রাখা হয়, যাতে পরের সেশনে বা পরের দিন মনে থাকে
            if (lastSaid.isNotEmpty()) LongMemory.record(context, lastSaid)

            // ব্যবহারকারীর নিজের লক্ষ্য হলে সেটাও আলাদা করে রাখা হয়
            if (lastSaid.isNotEmpty()) GrowthGoals.record(context, lastSaid)

            if (!functionHandled) {
                runDeviceCommands()
            }

            functionHandled = false

            // ছবি পাঠানোর পরের উত্তরটাই স্ক্রিনের শেষ বর্ণনা হিসেবে মনে থাকে
            if (screenAnswerPending && replyTranscript.isNotEmpty()) {
                ScreenLook.remember(context, replyTranscript.toString().trim())
                screenAnswerPending = false
                replyTranscript.setLength(0)
            }

            lastSaid = ""
            moodHinted = false
            screenTurnHandled = false
            // প্রতিটি উত্তর শেষে নতুন প্রশ্ন ধরা হয়, তাই আগের স্ক্রিন আর আটকায় না
            lastReadAt = 0L
            lastActivityMs = System.currentTimeMillis()
            onReplyFinished()
        }
    }

    /** ব্যবহারকারী কথা শুরু করলে নীরবতা ধরার সময় নতুন হয়। অনেকক্ষণ পরে ফিরলে আগের প্রসঙ্গ জানানো হয়। */
    private fun onUserStartedSpeaking() {
        val idle = System.currentTimeMillis() - lastActivityMs

        if (lastActivityMs > 0L && idle > RESTART_GAP_MS && lastTopic.isNotEmpty()) {
            listener.onLog("[কথা] অনেকক্ষণ পরে ফিরেছেন, আগের প্রসঙ্গ জানানো হচ্ছে")
            sendPrompt(
                "ব্যবহারকারী অনেকক্ষণ পর আবার কথা শুরু করেছেন। " +
                        "আগের আলোচনা ছিল: " + lastTopic + "। " +
                        "প্রয়োজন মনে হলে সেই প্রসঙ্গে ফিরতে পারো, না হলে তাঁর কথা শোনো।",
                false
            )
        }

        lastActivityMs = System.currentTimeMillis()
        proactiveStep = 0
    }

    /** দিনের শুভেচ্ছা: সকাল, দুপুর, সন্ধ্যা, রাত। প্রতি সময়ে দিনে একবার। true হলে ওই পরীক্ষায় নিজে থেকে কথা শুরু হয় না। */
    private fun checkDailyCheckin(): Boolean {
        if (!autoMode || socket == null) return false
        if (replying || screenBusy || screenTurnHandled || pendingCall != null) return false

        val slot = DailyCheckin.dueSlot(context) ?: return false

        // ব্যবহারকারী ৩০ সেকেন্ড চুপ থাকলে তবেই শুভেচ্ছা দেওয়া হয়, কথার মাঝে বাধা দেয় না
        val idle = System.currentTimeMillis() - lastActivityMs
        if (idle < 30_000L) return false

        DailyCheckin.markDone(context, slot)
        lastActivityMs = System.currentTimeMillis()
        listener.onLog("[শুভেচ্ছা] " + slot.label + "ের শুভেচ্ছা দেওয়া হচ্ছে")
        sendPrompt(DailyCheckin.prompt(slot) + LongMemory.followUpLine(context), true)
        return true
    }

    /** নিয়মিত পরীক্ষা: ব্যবহারকারী অনেকক্ষণ চুপ থাকলে সহকারী নিজে থেকে একটা ছোট কথা শুরু করে। */
    private fun checkProactive() {
        if (!autoMode || !ready || socket == null) return
        if (replying || screenBusy || screenTurnHandled || pendingCall != null) return
        if (proactiveStep >= PROACTIVE_GAPS_MS.size) return
        if (isQuietHour()) return

        val idle = System.currentTimeMillis() - lastActivityMs
        if (idle < PROACTIVE_GAPS_MS[proactiveStep]) return

        proactiveStep++
        lastActivityMs = System.currentTimeMillis()
        listener.onLog("[নিজে থেকে] সহকারী কথা শুরু করছে")
        sendPrompt(proactivePrompt(), true)
    }

    /**
     * নিজে থেকে কথা শুরুর নির্দেশ। সব সময় বাংলায়।
     * আলোচনার প্রসঙ্গ থাকলে কখনো সেটা ধরে, না হলে বিষয়ের তালিকা থেকে নতুন একটা বিষয় তোলে।
     */
    private fun proactivePrompt(): String {
        val base = "ব্যবহারকারী কিছুক্ষণ কিছু বলেননি। এখন তুমি নিজে থেকে একটা ছোট, স্বাভাবিক কথা শুরু করো, এক বা দুই বাক্যে। " +
                "শুধু বাংলায় বলো। ইংরেজি, হিন্দি বা অন্য কোনো ভাষা ব্যবহার করবে না। "

        val topic = if (lastTopic.isNotEmpty() && (0..1).random() == 0) {
            "আগের আলোচনা ছিল: " + lastTopic + "। সেই প্রসঙ্গ ধরে একটা ছোট প্রশ্ন করতে পারো।"
        } else {
            TopicBank.pick(context)
        }

        return base + topic + " অন্য কিছু যোগ করো না।"
    }

    /** রাত ১১টা থেকে সকাল ৭টা পর্যন্ত কেউ বিরক্ত হতে পারেন, তাই তখন নিজে থেকে কথা শুরু হয় না। */
    private fun isQuietHour(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return hour >= 23 || hour < 7
    }

    /** স্ক্রিন নিয়ে প্রশ্নে ছবি পাঠিয়ে তারপর অডিও আবার চালু করে। */
    private fun startEarlyScreen() {
        screenTurnHandled = true
        listener.onLog("[স্ক্রিন] প্রশ্ন শুনে স্ক্রিন আগেই পাঠানো হচ্ছে")

        Thread {
            sendScreenToLive(early = true)
        }.start()
    }

    /** স্ক্রিন নিয়ে প্রশ্নে ছবি পাঠিয়ে তারপর অডিও আবার চালু করে। আগে থেকে না পাঠানো হলে এটা ব্যবহার হয়। */
    private fun startScreenTurn() {
        screenTurnHandled = true
        screenMuted = true
        listener.onLog("[স্ক্রিন] স্ক্রিন নিয়ে প্রশ্ন, স্ক্রিনের ছবি সহকারীকে পাঠানো হচ্ছে")

        Thread {
            sendScreenToLive()
            main.post { screenMuted = false }
        }.start()
    }

    /** অ্যাপ খোলার পর কিছুক্ষণ অপেক্ষা করে স্ক্রিনের ছবি সহকারীকে পাঠায়। */
    private fun autoReadAfterOpen() {
        listener.onLog("[স্ক্রিন] অ্যাপ খোলা হলো, একটু পরে স্ক্রিন পাঠানো হবে")

        Thread {
            sleepQuietly(APP_LOAD_WAIT_MS)
            sendScreenToLive()
        }.start()
    }

    /**
     * স্ক্রিনের ছবি ও লেখা সহকারীকে পাঠায়।
     * early = true হলে ব্যবহারকারী তখনও কথা বলছেন, তাই উত্তর শুরু হয় না, শুধু প্রেক্ষাপট যোগ হয়।
     */
    private fun sendScreenToLive(early: Boolean = false): String {
        if (screenBusy) return "স্ক্রিন এখনই পাঠানো হচ্ছে।"

        screenBusy = true
        try {
            val t0 = System.currentTimeMillis()
            val shot = ScreenLook.capture(context)
            val t1 = System.currentTimeMillis()
            lastReadAt = t1
            listener.onLog("[সময়] স্ক্রিন নেওয়া: " + (t1 - t0) + " মিলিসেকেন্ড")

            replyTranscript.setLength(0)
            val screenText = shot.text.take(800)
            val jpeg = shot.jpeg

            if (jpeg != null) {
                sendImage(jpeg)
                listener.onLog("[স্ক্রিন] ছবি সহকারীকে পাঠানো হলো")
            } else {
                listener.onLog("[স্ক্রিন] ছবি পাওয়া যায়নি: " + shot.note)
            }

            if (early) {
                // উত্তর এখনই শুরু হবে না, ব্যবহারকারীর প্রশ্ন শেষ হলে সহকারী এই ছবি দেখে উত্তর দেবে
                val prompt = if (jpeg != null) {
                    "স্ক্রিনের ছবি ও লেখা উপরে দেওয়া হলো। ব্যবহারকারী এই স্ক্রিন নিয়ে প্রশ্ন করছেন। " +
                            "উত্তর ছবি থেকে বাংলায় সংক্ষেপে দাও: এটা কোন অ্যাপ বা পেজ, ছবিতে কী আছে, মূল লেখা কী। " +
                            "ইংরেজি বোতামের নাম বাদ দাও। স্ক্রিনের লেখা: " + screenText
                } else {
                    "ছবি পাওয়া যায়নি, কারণ: " + shot.note + "। " +
                            "ব্যবহারকারী স্ক্রিন নিয়ে প্রশ্ন করছেন। শুধু এই লেখা থেকে বাংলায় সংক্ষেপে উত্তর দাও: " + screenText
                }
                sendPrompt(prompt, false)
            } else {
                if (jpeg != null) {
                    sendPrompt(
                        "এখন পাঠানো স্ক্রিনের ছবিটা দেখে বাংলায় সংক্ষেপে বলো: এটা কোন অ্যাপ বা পেজ, " +
                                "ছবিতে কী দেখা যাচ্ছে, আর মূল লেখা কী। ইংরেজি বোতামের নাম বাদ দাও। " +
                                "সর্বোচ্চ ৫টি বাক্য। স্ক্রিনের লেখা শুধু সাহায্যের জন্য: " + screenText
                    )
                } else {
                    sendPrompt(
                        "ছবি পাওয়া যায়নি, কারণ: " + shot.note + "। " +
                                "এখন শুধু এই স্ক্রিনের লেখা থেকে বাংলায় সংক্ষেপে বলো। " +
                                "ইংরেজি বোতামের নাম বাদ দাও: " + screenText
                    )
                }
            }

            screenAnswerPending = true
            return "স্ক্রিন পাঠানো হয়েছে।"
        } finally {
            screenBusy = false
        }
    }

    /** টুল থেকে স্ক্রিন চাইলে। একই প্রশ্নে আগেই পাঠানো হয়ে থাকলে আবার পাঠানো হয় না। */
    private fun readScreenNow(): String {
        val now = System.currentTimeMillis()
        if (now - lastReadAt < REREAD_GUARD_MS) {
            return "স্ক্রিনের ছবি ও লেখা ইতিমধ্যে তোমার কাছে আছে। সেটা দেখে এখন বাংলায় উত্তর দাও।"
        }
        return sendScreenToLive()
    }

    /**
     * ক্যামেরায় একটা ছবি তুলে সহকারীকে দেয়। ক্যামেরা লাইভ চালু থাকলে সর্বশেষ ফ্রেম দেয়, তাই দেরি হয় না।
     * অনুমতি না থাকলে অনুমতি চাওয়া হয়।
     */
    private fun lookCamera(): String {
        if (liveOn) {
            val live = LiveCamera.jpegFrame()
                ?: return "লাইভ ছবি এখনো পাওয়া যায়নি, একটু পরে আবার বলুন।"

            listener.onLog("[ক্যামেরা] লাইভ ছবি সহকারীকে পাঠানো হচ্ছে")
            sendImage(live)

            sendPrompt(
                "ক্যামেরার সর্বশেষ ছবিটা উপরে দেওয়া হলো। ব্যবহারকারী এটা দেখতে বা পড়তে বলেছেন। " +
                        "ছবিতে যা আছে বাংলায় বলো। লেখা থাকলে ব্যবহারকারী যেভাবে চেয়েছেন সেভাবে পড়ে শোনাও, " +
                        "না চাইলে মূল লেখাটা সংক্ষেপে বলো। ইংরেজি লেখা থাকলে সেটাও বাংলায় অর্থ সহ বলো।",
                false
            )

            return "ছবি পাঠানো হয়েছে। এখন ছবি দেখে বাংলায় উত্তর দাও।"
        }

        if (!CameraLook.hasPermission(context)) {
            val intent = Intent(context, CameraPermissionActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return "ক্যামেরার অনুমতি চাওয়া হয়েছে। অনুমতি দিলে আবার বলুন।"
        }

        val shot = CameraLook.capture(context)
        val jpeg = shot.jpeg
            ?: return "ছবি তোলা যায়নি: " + shot.note

        listener.onLog("[ক্যামেরা] ছবি তোলা হলো, সহকারীকে পাঠানো হচ্ছে")
        sendImage(jpeg)

        sendPrompt(
            "ক্যামেরার ছবিটা উপরে দেওয়া হলো। ব্যবহারকারী এটা দেখতে বা পড়তে বলেছেন। " +
                    "ছবিতে যা আছে বাংলায় বলো। লেখা থাকলে ব্যবহারকারী যেভাবে চেয়েছেন সেভাবে পড়ে শোনাও, " +
                    "না চাইলে মূল লেখাটা সংক্ষেপে বলো। ইংরেজি লেখা থাকলে সেটাও বাংলায় অর্থ সহ বলো।",
            false
        )

        return "ছবি পাঠানো হয়েছে। এখন ছবি দেখে বাংলায় উত্তর দাও।"
    }

    /**
     * লাইভ ক্যামেরা চালু বা বন্ধ করে। চালু হলে ফ্রেম পাঠানো শুরু হয়।
     * ফেরত দেওয়া বার্তাটা সহকারী নিজের উত্তরে ব্যবহার করে।
     */
    private fun setLiveCamera(on: Boolean): String {
        if (!on) {
            if (!liveOn) return "ক্যামেরা আগে থেকেই বন্ধ।"
            stopLiveCamera()
            sendPrompt("ক্যামেরা বন্ধ করা হয়েছে। এখন থেকে সামনের ছবি আর দেখবে না।", false)
            return "ক্যামেরা বন্ধ করা হলো।"
        }

        if (liveOn) return "ক্যামেরা আগে থেকেই চালু আছে। সামনে কী আছে বলতে পারো।"

        if (!LiveCamera.hasPermission(context)) {
            val intent = Intent(context, CameraPermissionActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return "ক্যামেরার অনুমতি চাওয়া হয়েছে। অনুমতি দিয়ে আবার বলুন।"
        }

        val error = LiveCamera.start(context)
        if (error != null) return "ক্যামেরা চালু করা যায়নি: " + error

        liveOn = true
        main.removeCallbacks(frameTick)
        main.postDelayed(frameTick, FRAME_MS)
        sendPrompt(LIVE_CAMERA_ON_PROMPT, false)
        return "ক্যামেরা লাইভ চালু হয়েছে।"
    }

    private fun stopLiveCamera() {
        liveOn = false
        main.removeCallbacks(frameTick)
        LiveCamera.stop()
    }

    private fun handleToolCall(call: JSONObject) {
        val calls = call.optJSONArray("functionCalls") ?: return
        val responses = JSONArray()

        for (i in 0 until calls.length()) {
            val fc = calls.optJSONObject(i) ?: continue
            val id = fc.optString("id", "")
            val name = fc.optString("name", "")
            val args = fc.optJSONObject("args") ?: JSONObject()

            listener.onLog("[কাজ] " + name + " " + shorten(args.toString()))

            val result = runFunction(name, args)
            listener.onLog(result)

            functionHandled = true

            responses.put(
                JSONObject()
                    .put("id", id)
                    .put("name", name)
                    .put("response", JSONObject().put("result", result))
            )
        }

        if (responses.length() > 0) {
            val msg = JSONObject()
                .put(
                    "toolResponse",
                    JSONObject().put("functionResponses", responses)
                )

            socket?.send(msg.toString())
        }
    }

    private fun cleanQuery(raw: String): String {
        val q = raw
            .replace(Regex("<[^>]*>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (q.length < 2 || !isUsableText(q)) return ""
        return q
    }

    private fun runFunction(name: String, args: JSONObject): String {
        return when (name) {
            "play_youtube" -> {
                val q = cleanQuery(args.optString("query", ""))

                if (q.isEmpty()) {
                    "গানের নাম স্পষ্ট শোনা যায়নি, আবার বলুন।"
                } else {
                    YouTubePlayer.play(context, q)
                }
            }
            "open_settings" -> {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "ফোনের Settings খুলছি।"
            }
            "read_screen" -> readScreenNow()

            "look_camera" -> lookCamera()

            "camera_live" -> setLiveCamera(args.optString("action", "") == "on")

            "scroll_screen" -> {
                val down = args.optString("direction", "down") != "up"
                // স্ক্রল করার পর স্ক্রিন বদলে যায়, তাই পরের পড়া নতুন করে হবে
                lastReadAt = 0L
                val result = ObakScreenReader.scrollScreen(down)
                // স্ক্রল শেষ হওয়ার পর স্ক্রিন স্থির হতে একটু সময় দেওয়া হয়
                sleepQuietly(250)
                result
            }

            "read_last_screen" -> ScreenLook.last(context)

            "send_whatsapp" -> {
                val nm = args.optString("name", "").trim()
                val msg = args.optString("message", "").trim()

                if (nm.isEmpty() || msg.isEmpty()) {
                    "নাম বা বার্তা পাওয়া যায়নি।"
                } else {
                    WhatsAppSender.prepare(context, nm, msg)
                }
            }

            "answer_call" -> {
                if (pendingCall == null) {
                    "এখন কোনো কল আসেনি।"
                } else {
                    val ok = CallMonitor.accept(context)
                    pendingCall = null

                    if (ok) {
                        "কল ধরা হয়েছে।"
                    } else {
                        "কল ধরা যায়নি। ফোনের Phone অনুমতি দেখুন।"
                    }
                }
            }

            "reject_call" -> {
                if (pendingCall == null) {
                    "এখন কোনো কল আসেনি।"
                } else {
                    val ok = CallMonitor.end(context)
                    pendingCall = null

                    if (ok) {
                        "কল কেটে দেওয়া হয়েছে।"
                    } else {
                        "কল কাটা যায়নি। ফোনের Phone অনুমতি দেখুন।"
                    }
                }
            }

            "media_control" ->
                MediaControl.send(context, args.optString("action", ""))

            "open_app" -> {
                val opened = DeviceActions.openApp(context, args.optString("name", ""))
                autoReadAfterOpen()
                opened
            }

            "set_timer" -> {
                val minutes = args.optInt("minutes", 0)

                if (minutes <= 0) {
                    "টাইমারের সময় পাওয়া যায়নি।"
                } else {
                    ObakTimer.start(context, minutes)
                }
            }

            "stop_timer" -> ObakTimer.stop(context)

            "stop_alarm" -> ObakAlarm.stop(context)

            "set_alarm" -> {
                val h = args.optInt("hour", -1)
                val m = args.optInt("minute", -1)

                if (h < 0 || h > 23 || m < 0 || m > 59) {
                    "অ্যালার্মের সময় ঠিক নেই।"
                } else {
                    ObakAlarm.set(context, h, m, "OBAK")
                }
            }

            "save_memory" -> {
                val text = args.optString("text", "")
                ObakMemory.add(context, text)
            }

            "forget_memory" -> {
                val text = args.optString("text", "")
                ObakMemory.forget(context, text)
            }

            "deep_think" -> {
                val q = args.optString("question", "").trim()

                if (q.isEmpty()) {
                    "প্রশ্নটা বোঝা যায়নি।"
                } else {
                    DeepThink.ask(apiKey, q)
                }
            }

            "set_mode" -> {
                val id = args.optString("mode", "normal")
                val m = ObakModes.all.firstOrNull { it.id == id }

                if (m == null) {
                    "এই মোড পাওয়া যায়নি।"
                } else {
                    ObakModes.set(context, m.id)
                    if (m.instruction.isEmpty()) {
                        "মোড বদলানো হলো: " + m.label + "। সাধারণ কথায় ফিরছি।"
                    } else {
                        "মোড বদলানো হলো: " + m.label + "। এখন থেকে এই নির্দেশ মেনে চলো: " + m.instruction
                    }
                }
            }

            "set_reminder" -> {
                val text = args.optString("text", "").trim()
                val h = args.optInt("hour", -1)
                val m = args.optInt("minute", -1)

                if (text.isEmpty() || h !in 0..23 || m !in 0..59) {
                    "রিমাইন্ডারের লেখা বা সময় ঠিক নেই।"
                } else {
                    ObakReminders.add(context, text, h, m)
                }
            }

            "cancel_reminder" ->
                ObakReminders.cancel(context, args.optString("text", ""))

            else -> "এই কাজ এখনো যুক্ত হয়নি।"
        }
    }

    private fun logUserSpeech() {
        val said = userText.toString().trim()
        userText.setLength(0)

        if (said.isEmpty()) return

        lastSaid = said

        if (isUsableText(said)) {
            listener.onLog("[শুনেছি] " + shorten(said))
        } else {
            listener.onLog("[শুনেছি-অস্পষ্ট] " + shorten(said))
        }
    }

    private fun collectText(parts: JSONArray?) {
        if (parts == null) return

        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue

            if (part.has("text")) {
                val text = part.optString("text", "")

                if (text.isNotEmpty()) {
                    pendingText.append(text)
                }
            }
        }
    }

    private fun runDeviceCommands() {
        val full = pendingText.toString()
        pendingText.setLength(0)

        if (full.isBlank()) return

        val bengali = bengaliOnly(full)

        if (bengali.isNotEmpty()) {
            listener.onLog("[লেখা] " + shorten(bengali))
        }

        val alarm = Regex("\\[ALARM:(\\d{1,2}):(\\d{2})\\]").find(full)

        if (alarm != null) {
            val h = alarm.groupValues[1].toInt()
            val m = alarm.groupValues[2].toInt()
            listener.onLog(ObakAlarm.set(context, h, m, "OBAK"))
        }

        val timer = Regex("\\[TIMER:(\\d+)\\]").find(full)

        if (timer != null) {
            val minutes = timer.groupValues[1].toInt()
            listener.onLog(ObakTimer.start(context, minutes))
        }

        val youtube = Regex("\\[YOUTUBE:([^\\]]+)\\]").find(full)

        if (youtube != null) {
            val query = cleanQuery(youtube.groupValues[1].trim())

            if (query.isNotEmpty()) {
                listener.onLog(YouTubePlayer.play(context, query))
            }
        }

        val app = Regex("\\[APP:([^\\]]+)\\]").find(full)

        if (app != null) {
            val name = app.groupValues[1].trim()
            listener.onLog(DeviceActions.openApp(context, name))
            autoReadAfterOpen()
        }

        val media = Regex("\\[MEDIA:(play|pause|next|previous)\\]").find(full)

        if (media != null) {
            listener.onLog(MediaControl.send(context, media.groupValues[1]))
        }
    }

    /** উত্তর শেষ হলে। BARGE_IN বন্ধ থাকলে মাইক এখন আবার চালু হয়। */
    private fun onReplyFinished() {
        if (!replying) return

        replying = false
        listener.onLog("[উত্তর] কথা শেষ")
        finishSpeaking()

        if (!BARGE_IN && autoMode && ready && !recording) {
            startMicInternal()
        }
    }

    private fun playParts(parts: JSONArray?) {
        if (parts == null) return

        if (!replying) {
            if (lastStopMs > 0) {
                listener.onLog("[সময়] উত্তর শুরু: " + (System.currentTimeMillis() - lastStopMs) + " মিলিসেকেন্ড")
                lastStopMs = 0L
            }
            replying = true

            // BARGE_IN বন্ধ থাকলে সহকারীর কথার সময় মাইক বন্ধ থাকে, যাতে নিজের কণ্ঠ আবার না শোনে
            if (!BARGE_IN) {
                stopMicInternal(sendEnd = false)
            }
        }

        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val inline = part.optJSONObject("inlineData") ?: continue
            val data = inline.optString("data", "")

            if (data.isEmpty()) continue

            // স্ক্রিনের ছবি পাঠানো চলার সময় সহকারীর আগের উত্তরের অডিও বাজানো হয় না
            if (screenMuted) continue

            val pcm = Base64.decode(data, Base64.DEFAULT)
            writeAudio(pcm)
        }
    }

    private fun writeAudio(pcm: ByteArray) {
        synchronized(audioLock) {
            val t = ensureTrack()

            if (!speaking) {
                speaking = true
                listener.onSpeaking(true)
            }

            if (t.playState != AudioTrack.PLAYSTATE_PLAYING) {
                t.play()
            }

            t.write(pcm, 0, pcm.size)
        }
    }

    /** সহকারীর কথা এখনই থামায় এবং বাকি বাফার ফেলে দেয়। */
    private fun stopPlayback() {
        synchronized(audioLock) {
            val t = track
            track = null

            if (t != null) {
                try {
                    t.pause()
                    t.flush()
                    t.stop()
                } catch (e: IllegalStateException) {
                }
                t.release()
            }
        }
        finishSpeaking()
    }

    private fun ensureTrack(): AudioTrack {
        val existing = track
        if (existing != null) return existing

        val minBuf = AudioTrack.getMinBufferSize(
            OUT_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(OUT_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val t = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(minBuf, 8192) * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        track = t
        return t
    }

    private fun finishSpeaking() {
        if (speaking) {
            speaking = false
            listener.onSpeaking(false)
        }
    }

    private fun shorten(s: String): String {
        return if (s.length > 160) s.substring(0, 160) + "..." else s
    }

    private fun sleepQuietly(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (e: InterruptedException) {
        }
    }

    /** নয়েজ কমানো ও লাভ চালু করে। মৃদু কথা কেটে যেতে পারে, তাই এখন ব্যবহার হচ্ছে না। */
    private fun attachEffects(sessionId: Int) {
        releaseEffects()

        try {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor =
                    NoiseSuppressor.create(sessionId)?.also { it.enabled = true }
            }
        } catch (e: Exception) {
        }

        try {
            if (AutomaticGainControl.isAvailable()) {
                gainControl =
                    AutomaticGainControl.create(sessionId)?.also { it.enabled = true }
            }
        } catch (e: Exception) {
        }

        val nsOn = noiseSuppressor != null
        val agcOn = gainControl != null

        listener.onLog(
            "[মাইক] নয়েজ কমানো: " +
                    (if (nsOn) "চালু" else "নেই") +
                    ", লাভ: " +
                    (if (agcOn) "চালু" else "নেই")
        )
    }

    private fun releaseEffects() {
        try {
            noiseSuppressor?.release()
        } catch (e: Exception) {
        }

        try {
            gainControl?.release()
        } catch (e: Exception) {
        }

        noiseSuppressor = null
        gainControl = null
    }

    @SuppressLint("MissingPermission")
    fun startMic(): Boolean {
        if (!ready) {
            listener.onLog("আগে সংযোগ করুন")
            return false
        }

        autoMode = true
        return startMicInternal()
    }

    @SuppressLint("MissingPermission")
    private fun startMicInternal(): Boolean {
        if (recording) {
            listener.onLog("[মাইক] ইতিমধ্যে শোনা হচ্ছে")
            return false
        }

        if (replying && !BARGE_IN) {
            listener.onLog("[মাইক] সহকারী এখনো উত্তর দিচ্ছে, শেষ হলে আবার চাপুন")
            return false
        }

        val minBuf = AudioRecord.getMinBufferSize(
            MIC_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        if (minBuf <= 0) {
            listener.onLog("মাইক শুরু করা যায়নি (বাফার ত্রুটি)")
            return false
        }

        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MIC_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuf, CHUNK_BYTES * 2)
        )

        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            listener.onLog("মাইক চালু হয়নি")
            return false
        }

        // attachEffects(rec.audioSessionId)

        recorder = rec
        recording = true
        sentChunks = 0

        rec.startRecording()

        recordThread = Thread {
            val buf = ByteArray(CHUNK_BYTES)

            try {
                while (recording) {
                    val n = rec.read(buf, 0, buf.size)

                    if (n > 0) {
                        sendAudio(buf, n)
                    } else if (n < 0) {
                        listener.onLog("[মাইক] পড়তে সমস্যা, কোড: " + n)
                        break
                    }
                }
            } catch (e: Exception) {
                listener.onLog("[মাইক] থামার সময় সমস্যা: " + e.javaClass.simpleName)
            }

            listener.onLog("[মাইক] রেকর্ডিং থামলো")
        }

        recordThread?.start()

        listener.onListening(true)
        listener.onLog("[মাইক] শোনা শুরু, উৎস: যোগাযোগ। কথা বলুন")

        return true
    }

    private fun sendAudio(buf: ByteArray, n: Int) {
        val chunk = Base64.encodeToString(
            buf.copyOf(n),
            Base64.NO_WRAP
        )

        val audio = JSONObject()
            .put("mimeType", "audio/pcm;rate=16000")
            .put("data", chunk)

        val realtimeInput = JSONObject()
            .put("audio", audio)

        socket?.send(
            JSONObject()
                .put("realtimeInput", realtimeInput)
                .toString()
        )

        sentChunks++

        if (sentChunks % LOG_EVERY_CHUNKS == 0) {
            listener.onLog("[পাঠানো] শব্দের অংশ: " + sentChunks)
        }
    }

    /** বোতাম চেপে শোনা বন্ধ। সার্ভারকে জানানো হয় যে কথা শেষ, তখন সে উত্তর দেবে। */
    fun stopMic() {
        autoMode = false
        stopMicInternal(sendEnd = true)
    }

    private fun stopMicInternal(sendEnd: Boolean) {
        if (!recording) return

        recording = false

        try {
            recordThread?.join(500)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }

        releaseRecorder()

        if (sendEnd) {
            socket?.send(
                "{\"realtimeInput\": {\"audioStreamEnd\": true}}"
            )
            lastStopMs = System.currentTimeMillis()
            listener.onLog("[মাইক] বন্ধ, কথা শেষ পাঠানো হয়েছে")
        }

        listener.onListening(false)
    }

    private fun releaseRecorder() {
        recording = false
        releaseEffects()

        val rec = recorder
        recorder = null
        recordThread = null

        if (rec != null) {
            try {
                rec.stop()
            } catch (e: IllegalStateException) {
            }

            rec.release()
        }
    }

    /** ব্যবহারকারী বিচ্ছিন্ন করলে বা সংযোগ ভাঙলে মাইক, ক্যামেরা ও প্লেয়ার পরিষ্কার হয়। */
    private fun resetState() {
        main.removeCallbacks(tick)
        stopLiveCamera()
        releaseRecorder()
        stopPlayback()

        replying = false
        functionHandled = false
        autoMode = false
        pendingCall = null
        lastStopMs = 0L
        screenTurnHandled = false
        screenMuted = false
        screenAnswerPending = false
        proactiveStep = 0
        moodHinted = false

        pendingText.setLength(0)
        userText.setLength(0)
        replyTranscript.setLength(0)
        lastSaid = ""
    }

    fun disconnect() {
        userClosed = true
        autoMode = false
        listener.onLog("[সংযোগ] অ্যাপ বা স্ক্রিন থেকে বিচ্ছিন্ন করা হয়েছে")

        stopMicInternal(sendEnd = false)

        val ws = socket
        socket = null
        ready = false
        ws?.close(1000, "bye")

        resetState()

        if (ws != null) listener.onClosed()
    }
}