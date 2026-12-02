package com.max.ai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.auth.AuthStatus
import com.max.ai.ui.theme.MaxColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountOAuthSheet(
    authStatus: AuthStatus,
    onSignInWithBrowser: () -> Unit,
    onSubmitAuthCode: (String) -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    var authCode by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaxColors.SurfaceGlass,
        contentColor = MaxColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Antigravity Account",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaxColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Offline voice & device actions work without an account. Sign in via inbuilt Antigravity to unlock Online AI — no API key needed.",
                fontSize = 13.sp,
                color = MaxColors.TextMuted,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            when (authStatus) {
                is AuthStatus.Ready -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaxColors.SurfaceCard)
                            .border(1.dp, MaxColors.OfflineEmerald.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaxColors.OfflineEmerald.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Ready",
                                tint = MaxColors.OfflineEmerald
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = authStatus.label,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = MaxColors.TextPrimary
                            )
                            Text(
                                text = "Inbuilt Antigravity CLI • Online AI Enabled",
                                fontSize = 12.sp,
                                color = MaxColors.OfflineEmerald,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onSignOut()
                                onSignInWithBrowser()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Switch Account")
                        }
                        Button(
                            onClick = onSignOut,
                            colors = ButtonDefaults.buttonColors(containerColor = MaxColors.ErrorRose),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }

                is AuthStatus.SigningIn -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaxColors.SurfaceCard)
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaxColors.OnlineCyan,
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Complete Google login in browser...",
                                color = MaxColors.TextPrimary,
                                fontSize = 14.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = authCode,
                            onValueChange = { authCode = it },
                            placeholder = {
                                Text("Paste code from browser (if shown)", fontSize = 12.sp)
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                if (authCode.isNotBlank()) {
                                    onSubmitAuthCode(authCode)
                                    authCode = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaxColors.OnlineCyan,
                                contentColor = MaxColors.ObsidianBg
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Submit Code", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                is AuthStatus.Error,
                is AuthStatus.SignedOut -> {
                    if (authStatus is AuthStatus.Error) {
                        Text(
                            text = authStatus.message,
                            color = MaxColors.ErrorRose,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }

                    Button(
                        onClick = onSignInWithBrowser,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaxColors.OnlineCyan,
                            contentColor = MaxColors.ObsidianBg
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign in with Antigravity", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
