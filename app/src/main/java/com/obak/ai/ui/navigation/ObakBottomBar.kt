package com.obak.ai.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obak.ai.R

private val BarBg = Color(0xE60B1520)
private val BarBorder = Color(0x5522D3EE)
private val ActiveCyan = Color(0xFF22D3EE)
private val IdleText = Color(0xFF64748B)
private val MicGradStart = Color(0xFFEC4899)
private val MicGradEnd = Color(0xFF7C3AED)

@Composable
fun ObakBottomBar(
    current: ObakScreen,
    onSelect: (ObakScreen) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(40.dp))
            .background(BarBg)
            .border(1.dp, BarBorder, RoundedCornerShape(40.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            BarItem(
                label = stringResource(R.string.nav_home),
                icon = "⌂",
                selected = current == ObakScreen.HOME,
                onClick = { onSelect(ObakScreen.HOME) }
            )
            BarItem(
                label = stringResource(R.string.nav_chat),
                icon = "💬",
                selected = current == ObakScreen.CHAT,
                onClick = { onSelect(ObakScreen.CHAT) }
            )
            MicCenter(onClick = { onSelect(ObakScreen.MIC) })
            BarItem(
                label = stringResource(R.string.nav_settings),
                icon = "⚙",
                selected = current == ObakScreen.SETTINGS,
                onClick = { onSelect(ObakScreen.SETTINGS) }
            )
            BarItem(
                label = stringResource(R.string.nav_updates),
                icon = "🔔",
                selected = current == ObakScreen.UPDATES,
                onClick = { onSelect(ObakScreen.UPDATES) }
            )
        }
    }
}

@Composable
private fun BarItem(
    label: String,
    icon: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val color = if (selected) ActiveCyan else IdleText
    Column(
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = icon, fontSize = 18.sp, color = color)
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = color
        )
    }
}

@Composable
private fun MicCenter(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(60.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(MicGradStart, MicGradEnd)))
            .border(1.dp, ActiveCyan.copy(alpha = 0.6f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text = "🎤", fontSize = 22.sp)
    }
}