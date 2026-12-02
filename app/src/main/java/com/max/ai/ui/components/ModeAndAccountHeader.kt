package com.max.ai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.agent.AgentMode
import com.max.ai.auth.AuthStatus
import com.max.ai.ui.theme.MaxColors

@Composable
fun ModeAndAccountHeader(
    selectedMode: AgentMode,
    authStatus: AuthStatus,
    isTtsEnabled: Boolean,
    onModeSelected: (AgentMode) -> Unit,
    onToggleTts: () -> Unit,
    onAccountClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Segmented Mode Capsule
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaxColors.SurfaceGlass)
                .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(50))
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AgentMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                val bg = if (isSelected) {
                    when (mode) {
                        AgentMode.OFFLINE -> MaxColors.OfflineEmerald
                        AgentMode.ONLINE -> MaxColors.OnlineCyan
                        AgentMode.AUTO -> MaxColors.OnlineViolet
                    }
                } else {
                    Color.Transparent
                }
                val textColor = if (isSelected) MaxColors.ObsidianBg else MaxColors.TextMuted

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(bg)
                        .clickable { onModeSelected(mode) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = mode.label,
                        color = textColor,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onToggleTts,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = if (isTtsEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                    contentDescription = "Toggle Voice Output",
                    tint = if (isTtsEnabled) MaxColors.TextPrimary else MaxColors.TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Account Pill
            val (dotColor, accountLabel) = when (authStatus) {
                is AuthStatus.Ready -> MaxColors.OfflineEmerald to authStatus.profile.name.substringBefore(" ")
                is AuthStatus.SigningIn -> MaxColors.ActionAmber to "Signing in"
                is AuthStatus.Error -> MaxColors.ErrorRose to "Auth Error"
                is AuthStatus.SignedOut -> MaxColors.TextMuted to "Connect"
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaxColors.SurfaceGlass)
                    .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(50))
                    .clickable(onClick = onAccountClick)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = accountLabel,
                    color = MaxColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = "Account",
                    tint = MaxColors.TextMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
