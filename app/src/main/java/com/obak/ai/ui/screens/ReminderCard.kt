package com.obak.ai.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obak.ai.brain.ObakReminders
import com.obak.ai.ui.theme.SunsetCard
import com.obak.ai.ui.theme.SunsetMuted
import com.obak.ai.ui.theme.SunsetText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReminderCard() {
    val context = LocalContext.current
    var items by remember { mutableStateOf(ObakReminders.list(context)) }
    var notifyOk by remember { mutableStateOf(ObakReminders.canNotify(context)) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifyOk = granted || ObakReminders.canNotify(context)
    }

    val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SunsetCard)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "রিমাইন্ডার",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = SunsetText
            )
            Text(
                text = "কথায় বলুন, যেমন 'সকাল ৮টায় ওষুধ খেতে মনে করিয়ো'। ঠিক সময়ে অ্যালার্ম ও বার্তা আসবে।",
                color = SunsetMuted
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (!notifyOk) {
                OutlinedButton(
                    onClick = { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                ) {
                    Text(text = "নোটিফিকেশনের অনুমতি দিন")
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (items.isEmpty()) {
                Text(text = "কোনো রিমাইন্ডার নেই।", color = SunsetMuted)
            } else {
                items.forEach { r ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = r.text, color = SunsetText)
                            Text(text = fmt.format(Date(r.at)), color = SunsetMuted)
                        }
                        OutlinedButton(
                            onClick = {
                                ObakReminders.removeById(context, r.id, r.text)
                                items = ObakReminders.list(context)
                            }
                        ) {
                            Text(text = "মুছুন")
                        }
                    }
                }
            }
        }
    }
}