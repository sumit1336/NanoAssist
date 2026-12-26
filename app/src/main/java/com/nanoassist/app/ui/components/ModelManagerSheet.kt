package com.nanoassist.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nanoassist.app.llm.ModelCatalog
import com.nanoassist.app.llm.ModelManager
import com.nanoassist.app.model.AssistantUiState
import com.nanoassist.app.model.BackendOption
import com.nanoassist.app.model.DownloadState
import com.nanoassist.app.model.InstalledModel
import com.nanoassist.app.model.ModelSpec
import com.nanoassist.app.ui.theme.AmberTorch
import com.nanoassist.app.ui.theme.CoralAlert
import com.nanoassist.app.ui.theme.CyanAccent
import com.nanoassist.app.ui.theme.EmeraldOffline
import com.nanoassist.app.ui.theme.SurfaceBorder
import com.nanoassist.app.ui.theme.SurfaceElevated
import com.nanoassist.app.ui.theme.TextMuted
import com.nanoassist.app.ui.theme.TextPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelManagerSheet(
    uiState: AssistantUiState,
    onDismiss: () -> Unit,
    onDownload: (ModelSpec) -> Unit,
    onCancelDownload: () -> Unit,
    onImportLocalFile: () -> Unit,
    onSelectModel: (InstalledModel) -> Unit,
    onDeleteModel: (InstalledModel) -> Unit,
    onSelectBackend: (BackendOption) -> Unit,
    onToggleHybrid: (Boolean) -> Unit,
    onClearError: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                "Offline AI Models",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                "Download once, then chat 100% offline. Free storage: ${ModelManager.formatBytes(uiState.freeStorageBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )

            // Engine notices
            uiState.engineStatus.fallbackNotice?.let { notice ->
                Spacer(Modifier.height(10.dp))
                Text(notice, style = MaterialTheme.typography.bodySmall, color = AmberTorch)
            }
            uiState.engineStatus.error?.let { err ->
                Spacer(Modifier.height(10.dp))
                Text(err, style = MaterialTheme.typography.bodySmall, color = CoralAlert)
            }

            // Active download / import progress
            when (val dl = uiState.downloadState) {
                is DownloadState.Downloading -> {
                    Spacer(Modifier.height(12.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Downloading ${dl.displayName}", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                TextButton(onClick = onCancelDownload) { Text("Cancel") }
                            }
                            LinearProgressIndicator(
                                progress = { dl.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "${ModelManager.formatBytes(dl.bytesDownloaded)} / ${ModelManager.formatBytes(dl.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                }
                is DownloadState.Importing -> {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Importing ${dl.label}…", color = TextPrimary)
                    }
                }
                is DownloadState.Error -> {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(dl.message, color = CoralAlert, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = onClearError) { Text("Dismiss") }
                    }
                }
                DownloadState.Idle -> Unit
            }

            // Installed models
            if (uiState.installedModels.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("Installed on Device", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                Spacer(Modifier.height(8.dp))
                uiState.installedModels.forEach { model ->
                    val isSelected = model.absolutePath == uiState.selectedModelPath
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        border = BorderStroke(1.dp, if (isSelected) EmeraldOffline else SurfaceBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(model.fileName, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                    if (isSelected && uiState.engineStatus.isReady) {
                                        Spacer(Modifier.width(6.dp))
                                        Icon(Icons.Rounded.CheckCircle, null, tint = EmeraldOffline, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text(
                                    "${ModelManager.formatBytes(model.sizeBytes)} • Local",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                            if (!isSelected || !uiState.engineStatus.isReady) {
                                TextButton(onClick = { onSelectModel(model) }) {
                                    Text("Load")
                                }
                            }
                            IconButton(onClick = { onDeleteModel(model) }) {
                                Icon(Icons.Rounded.DeleteOutline, "Delete", tint = CoralAlert)
                            }
                        }
                    }
                }
            }

            // Recommended downloadable models
            Spacer(Modifier.height(16.dp))
            Text("Recommended Downloads", style = MaterialTheme.typography.labelLarge, color = TextMuted)
            Spacer(Modifier.height(8.dp))
            ModelCatalog.recommended.forEach { spec ->
                val alreadyInstalled = uiState.installedModels.any { it.fileName.equals(spec.fileName, ignoreCase = true) }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                    border = BorderStroke(1.dp, SurfaceBorder)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(spec.displayName, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(spec.summary, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${ModelManager.formatBytes(spec.expectedSizeBytes)} • ${spec.minRamGb}GB+ RAM",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAccent
                            )
                            Button(
                                onClick = { onDownload(spec) },
                                enabled = uiState.downloadState is DownloadState.Idle && !alreadyInstalled,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (alreadyInstalled) "Installed" else "Download")
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onImportLocalFile,
                enabled = uiState.downloadState is DownloadState.Idle,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Import .litertlm File from Storage")
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = SurfaceBorder)
            Spacer(Modifier.height(12.dp))

            Text("Compute Backend", style = MaterialTheme.typography.labelLarge, color = TextMuted)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackendOption.entries.forEach { option ->
                    FilterChip(
                        selected = uiState.preferredBackend == option,
                        onClick = { onSelectBackend(option) },
                        label = { Text(option.label) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Hybrid Instant Actions", color = TextPrimary, fontWeight = FontWeight.Medium)
                    Text(
                        "Run flashlight & local search instantly (0 ms) without waiting on the LLM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = uiState.hybridInstantActions, onCheckedChange = onToggleHybrid)
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "Tip (developers): push a model directly via\n" +
                    "adb push model.litertlm /data/local/tmp/model.litertlm && " +
                    "adb shell run-as com.nanoassist.app cp /data/local/tmp/model.litertlm files/",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}
