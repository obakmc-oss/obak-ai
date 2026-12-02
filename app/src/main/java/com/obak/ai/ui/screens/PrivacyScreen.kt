package com.obak.ai.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.obak.ai.brain.GeminiKeyStore
import com.obak.ai.ui.theme.SunsetCard
import com.obak.ai.ui.theme.SunsetMuted
import com.obak.ai.ui.theme.SunsetPurple
import com.obak.ai.ui.theme.SunsetText
import java.io.File

private val ErrRed = Color(0xFFEF4444)

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val keyStore = remember { GeminiKeyStore(context) }
    val prefs = remember { context.getSharedPreferences("obak_persona", Context.MODE_PRIVATE) }

    var confirming by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableStateOf(0) }

    val historyFile = File(context.filesDir, "chat_history.json")
    val hasKey = !keyStore.getApiKey().isNullOrBlank()
    val chatCount = remember(refresh) { countChatMessages(historyFile) }
    val styleName = when (prefs.getString("style", "girlfriend")) {
        "friendly" -> "বন্ধুসুলভ"
        "neutral" -> "নিরপেক্ষ"
        else -> "প্রেমিক সুর"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "Privacy ও ডেটা",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = SunsetPurple
        )
        Text(
            text = "অ্যাপে কী কী তথ্য সংরক্ষিত আছে",
            color = SunsetMuted
        )

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SunsetCard)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                InfoRow("API key", if (hasKey) "সংরক্ষিত আছে" else "নেই")
                InfoRow("Chat এর বার্তা", chatCount.toString() + "টি")
                InfoRow("পছন্দের ভঙ্গি", styleName)
                InfoRow("Voice ও Chat", "শুধু আপনার ডিভাইসে থাকে")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

                Text(
            text = "ডেটা পাঠানো হয়",
            color = SunsetMuted,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "শুধু আপনার প্রশ্ন Gemini সার্ভারে যায়। এছাড়া কোনো ডেটা কোথাও পাঠানো হয় না।",
            color = SunsetMuted,
            fontSize = 14.sp
        )

        Spacer(modifier = Modifier.height(24.dp))

        if (message != null) {
            Text(text = message!!, color = SunsetPurple)
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (!confirming) {
            Button(onClick = { confirming = true }) {
                Text(text = "সব ডেটা মুছুন")
            }
        } else {
            Text(
                text = "সব ডেটা মুছে যাবে: API key, Chat এর ইতিহাস ও পছন্দ। আপনি কি নিশ্চিত?",
                color = ErrRed,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    keyStore.clearApiKey()
                    historyFile.delete()
                    prefs.edit().clear().apply()
                    confirming = false
                    message = "সব ডেটা মুছে ফেলা হয়েছে।"
                    refresh++
                }) {
                    Text(text = "হ্যাঁ, মুছুন")
                }
                OutlinedButton(onClick = { confirming = false }) {
                    Text(text = "না")
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        OutlinedButton(onClick = onBack) {
            Text(text = "ফিরে যান")
        }
    }
}

private fun countChatMessages(file: File): Int {
    if (!file.exists()) return 0
    return try {
        org.json.JSONArray(file.readText()).length()
    } catch (e: Exception) {
        0
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = SunsetText, fontWeight = FontWeight.Bold)
        Text(text = value, color = SunsetMuted)
    }
    Spacer(modifier = Modifier.height(6.dp))
}