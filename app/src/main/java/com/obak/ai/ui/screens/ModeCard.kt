package com.obak.ai.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obak.ai.brain.ObakModes
import com.obak.ai.ui.theme.SunsetCard
import com.obak.ai.ui.theme.SunsetMuted
import com.obak.ai.ui.theme.SunsetText

@Composable
fun ModeCard() {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(ObakModes.current(context).id) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SunsetCard)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "মোড",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = SunsetText
            )
            Text(
                text = "সহকারীর কথার ধরন বদলায়। কথায়ও বলা যায়, যেমন 'পড়াশোনার মোড চালু করো'।",
                color = SunsetMuted
            )
            Spacer(modifier = Modifier.height(8.dp))

            ObakModes.all.forEach { m ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected == m.id,
                        onClick = {
                            selected = m.id
                            ObakModes.set(context, m.id)
                        }
                    )
                    Text(text = m.label, color = SunsetText)
                }
            }
        }
    }
}