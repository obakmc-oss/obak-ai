package com.obak.ai.ui.screens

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
import com.obak.ai.brain.ObakMemory
import com.obak.ai.ui.theme.SunsetCard
import com.obak.ai.ui.theme.SunsetMuted
import com.obak.ai.ui.theme.SunsetText

@Composable
fun MemoryCard() {
    val context = LocalContext.current
    var items by remember { mutableStateOf(ObakMemory.all(context)) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SunsetCard)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "মেমোরি",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = SunsetText
            )
            Text(
                text = "সহকারী যা মনে রেখেছে। শুধু এই ফোনে থাকে।",
                color = SunsetMuted
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (items.isEmpty()) {
                Text(text = "এখনো কিছু মনে রাখা হয়নি।", color = SunsetMuted)
            } else {
                items.forEachIndexed { index, item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = item,
                            color = SunsetText,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                ObakMemory.removeAt(context, index)
                                items = ObakMemory.all(context)
                            }
                        ) {
                            Text(text = "মুছুন")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        ObakMemory.clear(context)
                        items = ObakMemory.all(context)
                    }
                ) {
                    Text(text = "সব মুছুন")
                }
            }
        }
    }
}