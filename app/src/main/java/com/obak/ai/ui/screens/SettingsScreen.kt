package com.obak.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obak.ai.R
import com.obak.ai.brain.VoicePrefs
import com.obak.ai.persona.ObakReplyEngine
import com.obak.ai.persona.PersonaStyle
import com.obak.ai.presentation.chat.ChatViewModel
import com.obak.ai.ui.theme.SunsetCard
import com.obak.ai.ui.theme.SunsetMuted
import com.obak.ai.ui.theme.SunsetPurple
import com.obak.ai.ui.theme.SunsetText

@Composable
fun SettingsScreen(
    chatViewModel: ChatViewModel,
    onOpenPrivacy: () -> Unit,
    onOpenCoding: () -> Unit
) {
    var previewText by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = SunsetText
            )
            Text(
                text = stringResource(R.string.settings_subtitle),
                color = SunsetMuted
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SunsetCard)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "OBAK-এর পার্সোনা",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = SunsetText
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    PersonaStyle.values().forEach { style ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = chatViewModel.persona == style,
                                onClick = { chatViewModel.changePersona(style) }
                            )
                            Text(
                                text = style.label,
                                color = SunsetText,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    previewText = ObakReplyEngine
                                        .reply(style, "কেমন আছো", null)
                                        .text
                                }
                            ) {
                                Text(text = "Preview")
                            }
                        }
                    }

                    previewText?.let { text ->
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "নমুনা: $text",
                            color = SunsetPurple
                        )
                    }
                }
            }
        }

        item {
            SettingsBrainCard()
        }

        item {
            MemoryCard()
        }

        item {
            ModeCard()
        }

        item {
            ReminderCard()
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SunsetCard)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Privacy ও ডেটা",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = SunsetText
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = onOpenPrivacy) {
                        Text(text = "Privacy দেখুন")
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SunsetCard)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Coding",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = SunsetText
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = onOpenCoding) {
                        Text(text = "প্রজেক্ট বানাও")
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceChoiceCard() {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(VoicePrefs.get(context)) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SunsetCard)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "কণ্ঠ",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = SunsetText
            )
            Text(
                text = "পরের সংযোগ থেকে এই কণ্ঠ শোনা যাবে।",
                color = SunsetMuted
            )
            Spacer(modifier = Modifier.height(8.dp))

            VoicePrefs.options.forEach { opt ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected == opt.id,
                        onClick = {
                            selected = opt.id
                            VoicePrefs.set(context, opt.id)
                        }
                    )
                    Text(
                        text = opt.id + " · " + opt.label,
                        color = SunsetText
                    )
                }
            }
        }
    }
}