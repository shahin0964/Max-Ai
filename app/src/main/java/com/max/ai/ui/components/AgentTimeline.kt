package com.max.ai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.agent.AgentMessage
import com.max.ai.agent.EngineSource
import com.max.ai.ui.theme.MaxColors

@Composable
fun AgentTimeline(
    messages: List<AgentMessage>,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(messages, key = { it.id }) { msg ->
            AgentMessageBubble(message = msg)
        }
    }
}

@Composable
private fun AgentMessageBubble(message: AgentMessage) {
    val alignment = if (message.isUser) Alignment.End else Alignment.Start
    val bubbleBg = if (message.isUser) MaxColors.SurfaceCard else MaxColors.SurfaceGlass
    val borderColor = if (message.isUser) {
        MaxColors.BorderSubtle
    } else {
        when (message.source) {
            EngineSource.OFFLINE_ACTION -> MaxColors.ActionAmber.copy(alpha = 0.45f)
            EngineSource.OFFLINE_CORE -> MaxColors.OfflineEmerald.copy(alpha = 0.35f)
            EngineSource.ONLINE_GEMINI -> MaxColors.OnlineCyan.copy(alpha = 0.45f)
            EngineSource.SYSTEM -> MaxColors.BorderSubtle
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(bubbleBg)
                .border(1.dp, borderColor, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column {
                if (!message.isUser) {
                    val badgeColor = when (message.source) {
                        EngineSource.OFFLINE_ACTION -> MaxColors.ActionAmber
                        EngineSource.OFFLINE_CORE -> MaxColors.OfflineEmerald
                        EngineSource.ONLINE_GEMINI -> MaxColors.OnlineCyan
                        EngineSource.SYSTEM -> MaxColors.TextMuted
                    }
                    Text(
                        text = message.source.badge.uppercase(),
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = message.text,
                    color = MaxColors.TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
fun QuickCommandChips(
    onChipClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val chips = listOf(
        "Time?" to "What time is it?",
        "Battery" to "Check battery",
        "Torch On" to "Turn on flashlight",
        "Set Alarm 7:00" to "Set alarm for 7:00",
        "My Notes" to "Show my notes"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        chips.forEach { (label, command) ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaxColors.SurfaceGlass)
                    .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(50))
                    .clickable { onChipClick(command) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = label,
                    color = MaxColors.TextMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
