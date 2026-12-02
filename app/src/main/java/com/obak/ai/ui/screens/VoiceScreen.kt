package com.obak.ai.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.obak.ai.brain.GeminiKeyStore
import com.obak.ai.brain.LiveSession
import com.obak.ai.brain.LiveSessionListener
import com.obak.ai.brain.VoicePrefs
import com.obak.ai.presentation.chat.ChatViewModel
import com.obak.ai.ui.theme.SunsetMuted
import com.obak.ai.ui.theme.SunsetPurple
import com.obak.ai.ui.theme.SunsetText

private val OkGreen = Color(0xFF10B981)
private val ErrRed = Color(0xFFEF4444)
private val SpeakBlue = Color(0xFF3B82F6)

private const val LIVE_MODEL = "gemini-2.5-flash-native-audio-preview-12-2025"

@Composable
fun VoiceScreen(chatViewModel: ChatViewModel = viewModel()) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val logLines = remember { mutableStateListOf<String>() }

    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var connected by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("সংযোগ করা হয়নি") }
    var session by remember { mutableStateOf<LiveSession?>(null) }
    var voice by remember { mutableStateOf(VoicePrefs.get(context)) }

    fun addLog(line: String) {
        logLines.add(line)
        if (logLines.size > 40) logLines.removeAt(0)
    }

    val listener = remember {
        object : LiveSessionListener {
            override fun onLog(line: String) {
                mainHandler.post { addLog(line) }
            }

            override fun onReady() {
                mainHandler.post {
                    ready = true
                    status = "প্রস্তুত। শুরু চাপুন, তারপর কথা বলুন।"
                }
            }

            override fun onSpeaking(speakingNow: Boolean) {
                mainHandler.post {
                    speaking = speakingNow
                    status = when {
                        speakingNow -> "বলছি..."
                        listening -> "শুনছি... কথা বলুন।"
                        else -> "উত্তর শেষ। আবার কথা বলতে শুরু চাপুন।"
                    }
                }
            }

            override fun onListening(listeningNow: Boolean) {
                mainHandler.post {
                    listening = listeningNow
                    if (listeningNow) {
                        status = "শুনছি... কথা বলুন।"
                    } else if (!speaking) {
                        status = "কথা শেষ। উত্তরের জন্য অপেক্ষা করুন..."
                    }
                }
            }

            override fun onClosed() {
                mainHandler.post {
                    connected = false
                    ready = false
                    listening = false
                    speaking = false
                    session = null
                    status = "সংযোগ বন্ধ হয়েছে।"
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
        status = if (granted) "মাইকের অনুমতি পাওয়া গেছে।" else "মাইকের অনুমতি দেওয়া হয়নি।"
    }

    DisposableEffect(Unit) {
        onDispose { session?.disconnect() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "OBAK Voice",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = SunsetPurple
        )

        Spacer(modifier = Modifier.height(12.dp))

        val micText = if (micGranted) "মাইক: অনুমতি আছে" else "মাইক: অনুমতি নেই"
        Text(
            text = micText,
            color = if (micGranted) OkGreen else ErrRed,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = status,
            color = when {
                speaking -> SpeakBlue
                listening -> OkGreen
                else -> SunsetMuted
            },
            fontWeight = if (speaking || listening) FontWeight.Bold else FontWeight.Normal
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "কণ্ঠ: " + VoicePrefs.labelOf(voice),
            color = SunsetText,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            VoicePrefs.options.forEach { opt ->
                if (voice == opt.id) {
                    Button(
                        enabled = !connected,
                        onClick = {}
                    ) {
                        Text(text = opt.id + " · " + opt.label)
                    }
                } else {
                    OutlinedButton(
                        enabled = !connected,
                        onClick = {
                            voice = opt.id
                            VoicePrefs.set(context, opt.id)
                            status = "কণ্ঠ বদলানো হয়েছে। পরের সংযোগ থেকে কার্যকর হবে।"
                        }
                    ) {
                        Text(text = opt.id + " · " + opt.label)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!micGranted) {
                Button(onClick = {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }) {
                    Text(text = "মাইক অনুমতি")
                }
            }
            OutlinedButton(
                enabled = !connected,
                onClick = {
                    val key = GeminiKeyStore(context).getApiKey()
                    if (key.isNullOrBlank()) {
                        status = "আগে Settings-এ API key বসান।"
                        return@OutlinedButton
                    }
                    status = "সংযোগ হচ্ছে..."
                    val s = LiveSession(
                        key,
                        LIVE_MODEL,
                        chatViewModel.persona,
                        context,
                        listener
                    )
                    s.voiceName = voice
                    session = s
                    connected = true
                    s.connect()
                }
            ) {
                Text(text = "সংযোগ করুন")
            }
            OutlinedButton(
                enabled = connected,
                onClick = {
                    session?.disconnect()
                    session = null
                    connected = false
                    ready = false
                    listening = false
                    speaking = false
                    status = "সংযোগ বিচ্ছিন্ন করা হয়েছে।"
                }
            ) {
                Text(text = "বিচ্ছিন্ন")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                enabled = connected && ready && !listening && micGranted,
                onClick = {
                    val ok = session?.startAuto() == true
                    if (!ok) status = "মাইক শুরু হয়নি।"
                }
            ) {
                Text(text = "শুরু")
            }
            OutlinedButton(
                enabled = listening || speaking,
                onClick = {
                    session?.stopMic()
                    listening = false
                    speaking = false
                    status = "থামানো হয়েছে।"
                }
            ) {
                Text(text = "থামুন")
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "লগ",
            fontWeight = FontWeight.Bold,
            color = SunsetText
        )

        logLines.forEach { line ->
            Text(text = line, color = SunsetMuted, fontSize = 12.sp)
        }
    }
}