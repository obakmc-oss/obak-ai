package com.obak.ai.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obak.ai.brain.GeminiClient
import com.obak.ai.brain.GeminiKeyStore
import com.obak.ai.brain.GeminiResult
import com.obak.ai.ui.theme.SunsetCard
import com.obak.ai.ui.theme.SunsetMuted
import com.obak.ai.ui.theme.SunsetText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val OkGreen = Color(0xFF10B981)
private val ErrRed = Color(0xFFEF4444)

/** YouTube key যেখানে সংরক্ষিত হয়। YouTubePlayer এই একই জায়গা থেকে পড়ে। */
private const val YT_PREFS = "obak_keys"
private const val YT_KEY_NAME = "youtube_api_key"

private fun ytPrefs(context: Context) =
    context.applicationContext.getSharedPreferences(YT_PREFS, Context.MODE_PRIVATE)

private fun savedYouTubeKey(context: Context): String =
    ytPrefs(context).getString(YT_KEY_NAME, "")?.trim().orEmpty()

@Composable
fun SettingsBrainCard() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyStore = remember { GeminiKeyStore(context) }
    val scope = rememberCoroutineScope()

    var apiKeyInput by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var keyStored by remember { mutableStateOf(!keyStore.getApiKey().isNullOrBlank()) }
    var modelSelected by remember { mutableStateOf(keyStore.getModel()) }
    var brainStatus by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }

    var ytInput by remember { mutableStateOf("") }
    var ytStored by remember { mutableStateOf(savedYouTubeKey(context).isNotBlank()) }
    var ytStatus by remember { mutableStateOf<String?>(null) }
    var showYtHelp by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SunsetCard)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(
                            color = if (keyStored) OkGreen else ErrRed,
                            shape = CircleShape
                        )
                )
                Spacer(modifier = Modifier.padding(4.dp))
                Text(
                    text = if (keyStored) "KEY CONFIGURED · READY" else "KEY নেই · বসান",
                    fontWeight = FontWeight.Bold,
                    color = if (keyStored) OkGreen else ErrRed
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Gemini API Key",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = SunsetText
            )
            Text(text = "Google AI Studio থেকে নেওয়া key", color = SunsetMuted)
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(text = "AIza... key পেস্ট করুন") },
                singleLine = true,
                visualTransformation = if (showKey) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                }
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = {
                    val pasted = clipboard.getText()?.text?.trim()
                    if (!pasted.isNullOrBlank()) {
                        apiKeyInput = pasted
                    }
                }) {
                    Text(text = "Paste Clipboard")
                }
                Spacer(modifier = Modifier.padding(4.dp))
                OutlinedButton(onClick = {
                    apiKeyInput = ""
                    keyStore.clearApiKey()
                    keyStored = false
                    brainStatus = "Key মুছে ফেলা হয়েছে"
                    statusIsError = false
                }) {
                    Text(text = "Clear")
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = { showKey = !showKey }) {
                    Text(text = if (showKey) "লুকান" else "দেখুন")
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    val intent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://aistudio.google.com/app/apikey")
                    )
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }) {
                    Text(text = "Key পাবো কোথায়")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Model Engine",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = SunsetText
            )
            Spacer(modifier = Modifier.height(4.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = modelSelected == "gemini-3.1-flash-lite",
                    onClick = { modelSelected = "gemini-3.1-flash-lite" }
                )
                Text(text = "gemini-3.1-flash-lite", color = SunsetText)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = modelSelected == "gemini-3.5-flash-lite",
                    onClick = { modelSelected = "gemini-3.5-flash-lite" }
                )
                Text(text = "gemini-3.5-flash-lite", color = SunsetText)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = modelSelected == "gemini-2.5-flash",
                    onClick = { modelSelected = "gemini-2.5-flash" }
                )
                Text(text = "gemini-2.5-flash (স্থিতিশীল)", color = SunsetText)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = modelSelected == "gemini-3.8-flash",
                    onClick = { modelSelected = "gemini-3.8-flash" }
                )
                Text(text = "gemini-3.8-flash", color = SunsetText)
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    if (apiKeyInput.isNotBlank()) {
                        keyStore.setApiKey(apiKeyInput)
                        apiKeyInput = ""
                    }
                    keyStore.setModel(modelSelected)
                    keyStored = !keyStore.getApiKey().isNullOrBlank()
                    brainStatus = "সংরক্ষিত হয়েছে"
                    statusIsError = false
                }) {
                    Text(text = "Save & Apply")
                }
                Spacer(modifier = Modifier.padding(4.dp))
                OutlinedButton(
                    enabled = !testing,
                    onClick = {
                        val key = apiKeyInput.trim().ifBlank {
                            keyStore.getApiKey().orEmpty()
                        }
                        if (key.isBlank()) {
                            brainStatus = "আগে API key বসান"
                            statusIsError = true
                        } else {
                            testing = true
                            brainStatus = "পরীক্ষা চলছে..."
                            statusIsError = false
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    GeminiClient.generate(
                                        apiKey = key,
                                        model = modelSelected,
                                        systemPrompt = "Reply in one short sentence.",
                                        userText = "Say hello."
                                    )
                                }
                                when (result) {
                                    is GeminiResult.Success -> {
                                        brainStatus = "সংযোগ সফল: ${result.text}"
                                        statusIsError = false
                                    }
                                    is GeminiResult.Failure -> {
                                        brainStatus = result.message
                                        statusIsError = true
                                    }
                                }
                                testing = false
                            }
                        }
                    }
                ) {
                    Text(text = "Test Connection")
                }
            }

            brainStatus?.let { status ->
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = status,
                    color = if (statusIsError) ErrRed else OkGreen,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "YouTube API Key",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = SunsetText
            )
            Text(
                text = if (ytStored) {
                    "YouTube key সংরক্ষিত আছে"
                } else {
                    "গান চালানোর জন্য YouTube Data API key বসান"
                },
                color = SunsetMuted
            )

            TextButton(onClick = { showYtHelp = true }) {
                Text(text = "Key বানানোর নিয়ম দেখুন")
            }

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedTextField(
                value = ytInput,
                onValueChange = { ytInput = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(text = "YouTube key পেস্ট করুন") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    val k = ytInput.trim()
                    if (k.isNotEmpty()) {
                        ytPrefs(context).edit().putString(YT_KEY_NAME, k).apply()
                        ytInput = ""
                        ytStored = true
                        ytStatus = "YouTube key সংরক্ষিত হয়েছে"
                    } else {
                        ytStatus = "আগে YouTube key বসান"
                    }
                }) {
                    Text(text = "Save YouTube Key")
                }
                Spacer(modifier = Modifier.padding(4.dp))
                OutlinedButton(onClick = {
                    ytPrefs(context).edit().remove(YT_KEY_NAME).apply()
                    ytInput = ""
                    ytStored = false
                    ytStatus = "YouTube key মুছে ফেলা হয়েছে"
                }) {
                    Text(text = "Clear")
                }
            }

            ytStatus?.let { s ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = s, color = OkGreen, fontWeight = FontWeight.Medium)
            }
        }
    }

    if (showYtHelp) {
        YouTubeKeyHelpDialog(onDismiss = { showYtHelp = false })
    }
}