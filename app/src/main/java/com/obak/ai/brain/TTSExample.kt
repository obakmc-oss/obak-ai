package com.obak.ai.brain

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Google TTS ব্যবহারের উদাহরণ
 */
class TTSExample {

    companion object {
        /**
         * সহজ উদাহরণ: একটা বাক্য বলা
         */
        fun simpleExample(context: Context, apiKey: String) {
            val tts = GoogleTTS(apiKey, context)
            
            CoroutineScope(Dispatchers.Main).launch {
                tts.speak(
                    text = "হ্যালো জানু, কেমন আছো? আজ আমি তোমাকে কীভাবে সাহায্য করতে পারি?",
                    onStart = {
                        println("কথা শুরু হয়েছে")
                    },
                    onComplete = {
                        println("কথা শেষ হয়েছে")
                        tts.release()
                    },
                    onError = { error ->
                        println("ত্রুটি: $error")
                    }
                )
            }
        }

        /**
         * বিভিন্ন আবেগ নিয়ে কথা বলা
         */
        fun emotionalExample(context: Context, apiKey: String) {
            val tts = GoogleTTS(apiKey, context)
            
            CoroutineScope(Dispatchers.Main).launch {
                // আনন্দের সুরে (উচ্চ pitch, দ্রুত গতি)
                tts.speak(
                    text = "ওয়াও! এটা তো দারুণ খবর!",
                    pitch = 4.0,
                    speed = 1.1,
                    onComplete = {
                        // পরবর্তী বাক্য...
                    }
                )
            }
        }

        /**
         * দুঃখের সুরে (নিচু pitch, ধীর গতি)
         */
        fun sadExample(context: Context, apiKey: String) {
            val tts = GoogleTTS(apiKey, context)
            
            CoroutineScope(Dispatchers.Main).launch {
                tts.speak(
                    text = "আমার খুব খারাপ লাগছে এটা শুনে।",
                    pitch = -2.0,
                    speed = 0.9
                )
            }
        }

        /**
         * স্বাভাবিক বন্ধুসুলভ কথা (default settings)
         */
        fun friendlyExample(context: Context, apiKey: String) {
            val tts = GoogleTTS(apiKey, context)
            
            CoroutineScope(Dispatchers.Main).launch {
                tts.speak(
                    text = "ঠিক আছে, আমি তোমাকে সাহায্য করছি।",
                    pitch = 2.0,    // সামান্য উঁচু, মেয়েলি
                    speed = 1.05    // একটু দ্রুত, স্বাভাবিক
                )
            }
        }

        /**
         * একাধিক বাক্য পরপর বলা
         */
        fun sequenceExample(context: Context, apiKey: String) {
            val tts = GoogleTTS(apiKey, context)
            
            CoroutineScope(Dispatchers.Main).launch {
                // প্রথম বাক্য
                tts.speak(
                    text = "হ্যালো! আমার নাম অবাক।",
                    onComplete = {
                        // দ্বিতীয় বাক্য
                        CoroutineScope(Dispatchers.Main).launch {
                            tts.speak(
                                text = "আমি তোমার ব্যক্তিগত সহকারী।",
                                onComplete = {
                                    tts.release()
                                }
                            )
                        }
                    }
                )
            }
        }
    }
}
