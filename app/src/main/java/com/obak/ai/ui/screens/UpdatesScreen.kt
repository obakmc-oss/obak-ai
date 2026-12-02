package com.obak.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obak.ai.R
import com.obak.ai.ui.theme.SunsetCard
import com.obak.ai.ui.theme.SunsetMuted
import com.obak.ai.ui.theme.SunsetPurple
import com.obak.ai.ui.theme.SunsetText

@Composable
fun UpdatesScreen() {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.updates_title),
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = SunsetText
            )
            Text(
                text = stringResource(R.string.updates_subtitle),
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
                        text = stringResource(R.string.update_phase1_title),
                        fontWeight = FontWeight.Bold,
                        color = SunsetPurple
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.update_phase1_desc),
                        color = SunsetMuted
                    )
                }
            }
        }
    }
}