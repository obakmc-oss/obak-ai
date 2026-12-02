package com.obak.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obak.ai.brain.ModelTester
import com.obak.ai.brain.VoiceTester
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CardBg = Color(0xFF0B1620)
private val CardBorder = Color(0xFF22D3EE)
private val OkColor = Color(0xFF4ADE80)
private val BadColor = Color(0xFFF87171)
private val SoftText = Color(0xFF94A3B8)

@Composable
fun ModelTestCard(apiKey: String?) {
    val scope = rememberCoroutineScope()
    val results = remember { mutableStateListOf<ModelTester.Result>() }
    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(CardBg, RoundedCornerShape(16.dp))
            .border(1.dp, CardBorder.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Text(
            text = "Live মডেল পরীক্ষা",
            color = CardBorder,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "কোন মডেল সংযোগ করে, কত দ্রুত, আর বাংলায় উত্তর দেয় কিনা দেখুন।",
            color = SoftText,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = if (running) "চলছে: $progress" else "পরীক্ষা শুরু করুন",
            color = if (running) Color.White else CardBorder,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !running && !apiKey.isNullOrBlank()) {
                    results.clear()
                    running = true
                    scope.launch {
                        for (m in ModelTester.CANDIDATES) {
                            progress = m
                            val r = withContext(Dispatchers.IO) {
                                ModelTester.test(apiKey!!, m)
                            }
                            results.add(r)
                        }
                        running = false
                        progress = ""
                    }
                }
                .padding(vertical = 8.dp)
        )

        if (apiKey.isNullOrBlank()) {
            Text(
                text = "আগে Settings এ API key বসান।",
                color = BadColor,
                fontSize = 12.sp
            )
        }

        results.forEach { r ->
            Spacer(modifier = Modifier.height(8.dp))
            val okBengali = r.bengaliReply.isNotBlank()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x22000000), RoundedCornerShape(10.dp))
                    .padding(10.dp)
            ) {
                Text(
                    text = r.model,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Text(
                    text = when {
                        r.connected && okBengali -> "সংযোগ ✓  বাংলা ✓  (${r.ms} ms)"
                        r.connected -> "সংযোগ ✓  বাংলা ✗  (${r.ms} ms)"
                        else -> "সংযোগ ✗  ${r.error}"
                    },
                    color = if (r.connected && okBengali) OkColor else BadColor,
                    fontSize = 12.sp
                )
                if (okBengali) {
                    Text(
                        text = "উত্তর: " + r.bengaliReply.take(120),
                        color = SoftText,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun ElevenTestButton() {
    val context = LocalContext.current
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val voices = listOf("Kore", "Aoede", "Leda", "Zephyr", "Puck", "Charon")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(CardBg, RoundedCornerShape(16.dp))
            .border(1.dp, CardBorder.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Text(
            text = "Gemini কণ্ঠ পরীক্ষা",
            color = CardBorder,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "প্রতিটি কণ্ঠ একে একে শুনে পছন্দ জানান।",
            color = SoftText,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(10.dp))

        voices.forEach { v ->
            Text(
                text = "কণ্ঠ: $v শুনুন",
                color = CardBorder,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        msg = "$v বাজছে..."
                        scope.launch {
                            val r = withContext(Dispatchers.IO) {
                                VoiceTester.speak(
                                    context,
                                    v,
                                    "হ্যালো, আমি অবাক। তুমি কেমন আছো? আজ আমি তোমাকে কীভাবে সাহায্য করতে পারি?"
                                )
                            }
                            msg = r
                        }
                    }
                    .padding(vertical = 8.dp)
            )
        }

        if (msg.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = msg, color = Color.White, fontSize = 12.sp)
        }
    }
}
@Composable
fun OpenAiTestCard() {
    val context = LocalContext.current
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(CardBg, RoundedCornerShape(16.dp))
            .border(1.dp, CardBorder.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Text(
            text = "OpenAI কণ্ঠ পরীক্ষা",
            color = CardBorder,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "প্রতিটি কণ্ঠ একে একে শুনে পছন্দ জানান।",
            color = SoftText,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(10.dp))

        com.obak.ai.brain.OpenAiTest.VOICES.forEach { v ->
            Text(
                text = "কণ্ঠ: $v শুনুন",
                color = CardBorder,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        msg = "$v বাজছে..."
                        scope.launch {
                            val r = withContext(Dispatchers.IO) {
                                com.obak.ai.brain.OpenAiTest.speakAndTime(
                                    context,
                                    v,
                                    "হ্যালো, আমি অবাক। তুমি কেমন আছো? আজ আমি তোমাকে কীভাবে সাহায্য করতে পারি?"
                                )
                            }
                            msg = r
                        }
                    }
                    .padding(vertical = 8.dp)
            )
        }

        if (msg.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = msg, color = Color.White, fontSize = 12.sp)
        }
    }
}
@Composable
fun TtsTestCard(apiKey: String?) {
    val context = LocalContext.current
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val voices = listOf("Achernar", "Vindemiatrix", "Sulafat", "Despina", "Callirrhoe", "Aoede")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(CardBg, RoundedCornerShape(16.dp))
            .border(1.dp, CardBorder.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Text(
            text = "Gemini 3.8 Flash-Lite TTS পরীক্ষা",
            color = CardBorder,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "প্রিবিল্ট কণ্ঠ শুনে দেখুন কোনটা কোমল ও বন্ধুর মতো লাগে।",
            color = SoftText,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (apiKey.isNullOrBlank()) {
            Text(text = "আগে Settings এ API key বসান।", color = BadColor, fontSize = 12.sp)
        }

        voices.forEach { v ->
            Text(
                text = "কণ্ঠ: $v শুনুন",
                color = CardBorder,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !apiKey.isNullOrBlank()) {
                        msg = "$v বাজছে..."
                        scope.launch {
                            val r = withContext(Dispatchers.IO) {
                                com.obak.ai.brain.TtsTest.speakAndTime(
                                    context,
                                    apiKey!!,
                                    v,
                                    "হ্যালো, আমি অবাক। তুমি কেমন আছো? আজ আমি তোমাকে কীভাবে সাহায্য করতে পারি?"
                                )
                            }
                            msg = r
                        }
                    }
                    .padding(vertical = 8.dp)
            )
        }

        if (msg.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = msg, color = Color.White, fontSize = 12.sp)
        }
    }
}