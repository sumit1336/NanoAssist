package com.nanoassist.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nanoassist.app.llm.ModelManager
import com.nanoassist.app.model.ActionCard
import com.nanoassist.app.model.FileSearchResult
import com.nanoassist.app.model.SystemSettingTarget
import com.nanoassist.app.ui.theme.AmberTorch
import com.nanoassist.app.ui.theme.CoralAlert
import com.nanoassist.app.ui.theme.CyanAccent
import com.nanoassist.app.ui.theme.EmeraldOffline
import com.nanoassist.app.ui.theme.SurfaceBorder
import com.nanoassist.app.ui.theme.SurfaceElevated
import com.nanoassist.app.ui.theme.TextMuted
import com.nanoassist.app.ui.theme.TextPrimary

@Composable
fun ActionCardItem(
    card: ActionCard,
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
    when (card) {
        is ActionCard.Flashlight -> FlashlightCard(
            available = card.available,
            isOn = liveTorchOn,
            sosActive = liveSosActive,
            note = card.note,
            onToggle = onToggleFlash,
            onToggleSos = onToggleSos
        )
        is ActionCard.Apps -> AppsCard(card, onLaunchApp)
        is ActionCard.Contacts -> ContactsCard(card, onDialContact, onSmsContact, onRequestContactsPermission)
        is ActionCard.Files -> FilesCard(card, onOpenFile, onRequestMediaPermission)
        is ActionCard.DeviceStatus -> DeviceStatusCard(card)
        is ActionCard.WebSearch -> WebSearchCard(card, onOpenWebSearch)
        is ActionCard.SettingShortcut -> SettingCard(card, onOpenSetting)
        is ActionCard.TimerOrAlarm -> TimerAlarmCard(card)
    }
}

@Composable
private fun CardShell(
    borderColor: Color = SurfaceBorder,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            content()
        }
    }
}

@Composable
private fun FlashlightCard(
    available: Boolean,
    isOn: Boolean,
    sosActive: Boolean,
    note: String?,
    onToggle: () -> Unit,
    onToggleSos: () -> Unit
) {
    val active = isOn || sosActive
    CardShell(borderColor = if (active) AmberTorch.copy(alpha = 0.7f) else SurfaceBorder) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (active) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                    contentDescription = "Flashlight",
                    tint = if (active) AmberTorch else TextMuted,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = when {
                            !available -> "Flashlight unavailable"
                            sosActive -> "SOS Strobe Active"
                            isOn -> "Flashlight is ON"
                            else -> "Flashlight is OFF"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    if (!note.isNullOrBlank()) {
                        Text(note, style = MaterialTheme.typography.bodySmall, color = CoralAlert)
                    } else {
                        Text("Hardware Torch • Offline", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }
            }
            if (available) {
                Switch(checked = isOn && !sosActive, onCheckedChange = { onToggle() })
            }
        }
        if (available) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onToggleSos,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (sosActive) CoralAlert else SurfaceBorder)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = if (sosActive) CoralAlert else AmberTorch,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (sosActive) "Stop SOS Blink" else "Start SOS Blink",
                    color = if (sosActive) CoralAlert else TextPrimary
                )
            }
        }
    }
}

@Composable
private fun AppsCard(card: ActionCard.Apps, onLaunchApp: (String) -> Unit) {
    CardShell {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Apps, null, tint = CyanAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Installed Apps", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        }
        Spacer(Modifier.height(6.dp))
        card.results.forEachIndexed { index, app ->
            if (index > 0) HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onLaunchApp(app.packageName) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(app.label, color = TextPrimary, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open", tint = CyanAccent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ContactsCard(
    card: ActionCard.Contacts,
    onDial: (String) -> Unit,
    onSms: (String) -> Unit,
    onRequestPermission: () -> Unit
) {
    CardShell {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Person, null, tint = CyanAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Contacts", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        }
        Spacer(Modifier.height(6.dp))
        if (card.needsPermission) {
            Text(
                "Permission needed to search contacts offline.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(onClick = onRequestPermission, shape = RoundedCornerShape(12.dp)) {
                Text("Allow Contacts Access")
            }
        } else if (card.results.isEmpty()) {
            Text("No matching contacts found.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        } else {
            card.results.forEachIndexed { index, contact ->
                if (index > 0) HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(contact.name, color = TextPrimary, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(contact.phoneNumber, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    IconButton(onClick = { onSms(contact.phoneNumber) }) {
                        Icon(Icons.Rounded.Sms, "SMS", tint = CyanAccent)
                    }
                    IconButton(onClick = { onDial(contact.phoneNumber) }) {
                        Icon(Icons.Rounded.Call, "Call", tint = EmeraldOffline)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilesCard(
    card: ActionCard.Files,
    onOpenFile: (FileSearchResult) -> Unit,
    onRequestPermission: () -> Unit
) {
    CardShell {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Description, null, tint = CyanAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Local Files & Media", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        }
        Spacer(Modifier.height(6.dp))
        if (card.needsPermission) {
            Text(
                "Permission needed to read files and media stored on this phone.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(onClick = onRequestPermission, shape = RoundedCornerShape(12.dp)) {
                Text("Allow Media Access")
            }
        } else if (card.results.isEmpty()) {
            Text("No matching files found.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        } else {
            card.results.forEachIndexed { index, file ->
                if (index > 0) HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenFile(file) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(file.name, color = TextPrimary, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${file.category} • ${ModelManager.formatBytes(file.sizeBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open", tint = CyanAccent, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun DeviceStatusCard(card: ActionCard.DeviceStatus) {
    val s = card.snapshot
    CardShell {
        Text("Device Hardware Status", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusMetric(
                modifier = Modifier.weight(1f),
                icon = if (s.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                tint = if (s.batteryPercent in 0..20) CoralAlert else EmeraldOffline,
                label = "Battery",
                value = if (s.batteryPercent >= 0) "${s.batteryPercent}%" else "N/A"
            )
            StatusMetric(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Storage,
                tint = CyanAccent,
                label = "Free Storage",
                value = ModelManager.formatBytes(s.freeStorageBytes)
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusMetric(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Memory,
                tint = MaterialTheme.colorScheme.primary,
                label = "Free RAM",
                value = ModelManager.formatBytes(s.availableRamBytes)
            )
            StatusMetric(
                modifier = Modifier.weight(1f),
                icon = if (s.isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                tint = if (s.isOnline) EmeraldOffline else AmberTorch,
                label = "Network",
                value = if (s.isOnline) "Online" else "Offline"
            )
        }
    }
}

@Composable
private fun StatusMetric(
    modifier: Modifier,
    icon: ImageVector,
    tint: Color,
    label: String,
    value: String
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            }
        }
    }
}

@Composable
private fun WebSearchCard(card: ActionCard.WebSearch, onOpenWebSearch: (String) -> Unit) {
    CardShell {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Public, null, tint = if (card.isOnline) CyanAccent else AmberTorch, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (card.isOnline) "Web Search" else "Web Search (Offline)",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary
            )
        }
        Spacer(Modifier.height(6.dp))
        Text("\"${card.query}\"", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { onOpenWebSearch(card.query) },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Text("Open in Browser", color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun SettingCard(card: ActionCard.SettingShortcut, onOpenSetting: (SystemSettingTarget) -> Unit) {
    CardShell {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Settings, null, tint = CyanAccent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("${card.target.label} Settings", color = TextPrimary, fontWeight = FontWeight.Medium)
            }
            FilledTonalButton(onClick = { onOpenSetting(card.target) }, shape = RoundedCornerShape(10.dp)) {
                Text("Open")
            }
        }
    }
}

@Composable
private fun TimerAlarmCard(card: ActionCard.TimerOrAlarm) {
    CardShell {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Alarm, null, tint = EmeraldOffline, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(card.label, color = TextPrimary, fontWeight = FontWeight.Medium)
        }
    }
}
