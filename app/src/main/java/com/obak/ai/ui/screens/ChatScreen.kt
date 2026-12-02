package com.obak.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.obak.ai.R
import com.obak.ai.brain.GeminiKeyStore
import com.obak.ai.presentation.chat.ChatMessage
import com.obak.ai.presentation.chat.ChatViewModel
import com.obak.ai.ui.theme.SunsetCard
import com.obak.ai.ui.theme.SunsetPurple
import com.obak.ai.ui.theme.SunsetText

@Composable
fun ChatScreen(viewModel: ChatViewModel = viewModel()) {
    val context = LocalContext.current
    val keyStore = remember { GeminiKeyStore(context) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        viewModel.attach(keyStore, context.filesDir, context)
    }

    LaunchedEffect(viewModel.messages.size) {
        if (viewModel.messages.isNotEmpty()) {
            listState.animateScrollToItem(viewModel.messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.chat_title),
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = SunsetPurple,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = { viewModel.clearHistory() }) {
                Text(text = "মুছুন")
            }
        }

        Spacer(modifier = Modifier.padding(4.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(viewModel.messages) { msg ->
                MessageBubble(msg)
            }
            if (viewModel.thinking) {
                item {
                    Text(
                        text = "OBAK ভাবছে...",
                        color = SunsetPurple,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = viewModel.input,
                onValueChange = { viewModel.onInputChange(it) },
                modifier = Modifier.weight(1f),
                placeholder = { Text(text = "কিছু লিখুন...") },
                singleLine = true
            )
            Spacer(modifier = Modifier.padding(4.dp))
            Button(
                onClick = { viewModel.send() },
                enabled = !viewModel.thinking
            ) {
                Text(text = "পাঠান")
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.fromUser) Alignment.End else Alignment.Start
    ) {
        Text(
            text = message.text,
            color = if (message.fromUser) Color.White else SunsetText,
            modifier = Modifier
                .background(
                    color = if (message.fromUser) SunsetPurple else SunsetCard,
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}