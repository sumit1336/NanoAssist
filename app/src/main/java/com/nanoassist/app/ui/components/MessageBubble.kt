package com.nanoassist.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.nanoassist.app.model.ChatMessage
import com.nanoassist.app.model.FileSearchResult
import com.nanoassist.app.model.MessageRole
import com.nanoassist.app.model.SystemSettingTarget
import com.nanoassist.app.ui.theme.CyanAccent
import com.nanoassist.app.ui.theme.IndigoAccent
import com.nanoassist.app.ui.theme.SurfaceDark
import com.nanoassist.app.ui.theme.TextMuted
import com.nanoassist.app.ui.theme.TextPrimary

@Composable
fun MessageBubble(
    message: ChatMessage,
    liveTorchOn: Boolean,
    liveSosActive: Boolean,
    onToggleFlash: () -> Unit,
    onToggleSos: () -> Unit,
    onLaunchApp: (String) -> Unit,
    onDialContact: (String) -> Unit,
    onSmsContact: (String) -> Unit,
    onOpenFile: (FileSearchResult) -> Unit,
    onRequestContactsPermission: () -> Unit,
    onRequestMediaPermission: () -> Unit,
    onOpenWebSearch: (String) -> Unit,
    onOpenSetting: (SystemSettingTarget) -> Unit
) {
    val isUser = message.role == MessageRole.USER

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isUser) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp, end = 8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(IndigoAccent, CyanAccent))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Column(
            modifier = Modifier.widthIn(max = 310.dp),
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
        ) {
            if (!isUser && !message.badge.isNullOrBlank()) {
                Text(
                    text = message.badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier.padding(start = 4.dp, bottom = 3.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(
                    topStart = if (isUser) 18.dp else 6.dp,
                    topEnd = if (isUser) 6.dp else 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 18.dp
                ),
                color = if (isUser) MaterialTheme.colorScheme.primaryContainer else SurfaceDark
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    if (message.text.isNotEmpty()) {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else TextPrimary
                        )
                    } else if (message.isStreaming) {
                        StreamingDots()
                    }
                    if (message.isStreaming && message.text.isNotEmpty()) {
                        Spacer(Modifier.size(4.dp))
                        StreamingDots()
                    }
                }
            }

            message.cards.forEach { card ->
                ActionCardItem(
                    card = card,
                    liveTorchOn = liveTorchOn,
                    liveSosActive = liveSosActive,
                    onToggleFlash = onToggleFlash,
                    onToggleSos = onToggleSos,
                    onLaunchApp = onLaunchApp,
                    onDialContact = onDialContact,
                    onSmsContact = onSmsContact,
                    onOpenFile = onOpenFile,
                    onRequestContactsPermission = onRequestContactsPermission,
                    onRequestMediaPermission = onRequestMediaPermission,
                    onOpenWebSearch = onOpenWebSearch,
                    onOpenSetting = onOpenSetting
                )
            }
        }
    }
}

@Composable
private fun StreamingDots() {
    val transition = rememberInfiniteTransition(label = "dots")
    val a1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "d1"
    )
    val a2 by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "d2"
    )
    val a3 by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "d3"
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        listOf(a1, a2, a3).forEach { alpha ->
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .alpha(alpha)
                    .clip(CircleShape)
                    .background(CyanAccent)
            )
            Spacer(Modifier.width(4.dp))
        }
    }
}
