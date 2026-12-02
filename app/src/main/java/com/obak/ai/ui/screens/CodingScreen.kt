package com.obak.ai.ui.screens

import android.content.Context
import android.os.Environment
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
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obak.ai.brain.GeminiClient
import com.obak.ai.brain.GeminiKeyStore
import com.obak.ai.brain.GeminiResult
import com.obak.ai.coding.ProjectFile
import com.obak.ai.coding.ProjectSaver
import com.obak.ai.ui.theme.SunsetMuted
import com.obak.ai.ui.theme.SunsetPurple
import com.obak.ai.ui.theme.SunsetText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val OkGreen = Color(0xFF10B981)
private val ErrRed = Color(0xFFEF4444)

/** Code On The Go-র প্রজেক্ট ফোল্ডার। এখানে লেখা গেলে Code On The Go-তে সরাসরি দেখা যায়। */
private val CodeOnTheGoDir = File("/storage/emulated/0/CodeOnTheGoProjects")

private const val CODING_SYSTEM_PROMPT =
    "তুমি একজন অভিজ্ঞ Android (Kotlin, Jetpack Compose) ডেভেলপার। " +
            "ব্যবহারকারীর বর্ণনা অনুযায়ী সম্পূর্ণ, চলমান প্রজেক্ট লেখো। " +
            "প্রতিটা ফাইলের আগে একটা লাইনে লেখো: ### FILE: পথ/ফাইলের-নাম " +
            "(যেমন: ### FILE: app/src/main/java/com/example/app/MainActivity.kt)। " +
            "তারপর ফাইলের পুরো কোড একটা ```kotlin ব্লকে দাও। " +
            "কোনো TODO বা অসম্পূর্ণ অংশ রেখো না। ব্যাখ্যা ছোট রাখো।"

/**
 * ফাইলগুলো সংরক্ষণ করে। আগে Code On The Go-র ফোল্ডারে চেষ্টা করে,
 * সেখানে লেখা না গেলে অ্যাপের নিজের ফোল্ডারে রাখে। ফেরত দেয় যেখানে রাখা হলো সেই ফোল্ডার।
 */
private fun saveProject(context: Context, name: String, files: List<ProjectFile>): File {
    return try {
        ProjectSaver.save(CodeOnTheGoDir, name, files)
    } catch (e: Exception) {
        val fallback = File(context.getExternalFilesDir(null) ?: context.filesDir, "projects")
        ProjectSaver.save(fallback, name, files)
    }
}

@Composable
fun CodingScreen() {
    val context = LocalContext.current
    val keyStore = remember { GeminiKeyStore(context) }
    val scope = rememberCoroutineScope()

    var description by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("একটা অ্যাপের বর্ণনা লিখুন।") }
    var busy by remember { mutableStateOf(false) }
    var savedPath by remember { mutableStateOf<String?>(null) }
    var fileNames by remember { mutableStateOf<List<String>>(emptyList()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "Coding",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = SunsetPurple
        )
        Text(
            text = "অ্যাপের বর্ণনা দিন, OBAK প্রজেক্ট বানাবে",
            color = SunsetMuted
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(text = "যেমন: একটা সাধারণ টোডো লিস্ট অ্যাপ বানাও") },
            minLines = 3
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                enabled = !busy && description.isNotBlank(),
                onClick = {
                    val key = keyStore.getApiKey()
                    if (key.isNullOrBlank()) {
                        status = "আগে Settings-এ API key বসান।"
                        return@Button
                    }
                    busy = true
                    status = "প্রজেক্ট বানানো হচ্ছে... একটু সময় লাগতে পারে।"
                    fileNames = emptyList()
                    savedPath = null
                    val prompt = description.trim()
                    val model = keyStore.getModel()

                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            GeminiClient.generate(
                                apiKey = key,
                                model = model,
                                systemPrompt = CODING_SYSTEM_PROMPT,
                                userText = prompt
                            )
                        }
                        when (result) {
                            is GeminiResult.Success -> {
                                val files = ProjectSaver.parse(result.text)
                                if (files.isEmpty()) {
                                    status = "উত্তরে কোনো ফাইল পাওয়া যায়নি। আবার চেষ্টা করুন।"
                                } else {
                                    val name = prompt.take(30)
                                    val root = withContext(Dispatchers.IO) {
                                        saveProject(context, name, files)
                                    }
                                    savedPath = root.absolutePath
                                    fileNames = files.map { it.path }
                                    status = "প্রজেক্ট সংরক্ষিত হয়েছে: " + files.size +
                                            "টি ফাইল। এখন Code On The Go-তে এই ফোল্ডারটা খুলে Build চাপুন।"
                                }
                            }
                            is GeminiResult.Failure -> {
                                status = result.message
                            }
                        }
                        busy = false
                    }
                }
            ) {
                Text(text = if (busy) "বানানো হচ্ছে..." else "প্রজেক্ট বানাও")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = status,
            color = if (savedPath != null) OkGreen else SunsetMuted,
            fontWeight = FontWeight.Medium
        )

        savedPath?.let { path ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = "ফোল্ডার: $path", color = SunsetText, fontSize = 12.sp)
        }

        if (fileNames.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "ফাইলসমূহ:",
                fontWeight = FontWeight.Bold,
                color = SunsetText
            )
            fileNames.forEach { name ->
                Text(text = "• $name", color = SunsetMuted, fontSize = 13.sp)
            }
        }
    }
}