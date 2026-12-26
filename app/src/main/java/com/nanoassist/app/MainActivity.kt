package com.nanoassist.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nanoassist.app.ui.AssistantViewModel
import com.nanoassist.app.ui.components.MessageBubble
import com.nanoassist.app.ui.components.ModelManagerSheet
import com.nanoassist.app.ui.theme.AmberTorch
import com.nanoassist.app.ui.theme.CoralAlert
import com.nanoassist.app.ui.theme.CyanAccent
import com.nanoassist.app.ui.theme.EmeraldOffline
import com.nanoassist.app.ui.theme.ObsidianBg
import com.nanoassist.app.ui.theme.NanoAssistTheme
import com.nanoassist.app.ui.theme.SurfaceBorder
import com.nanoassist.app.ui.theme.SurfaceDark
import com.nanoassist.app.ui.theme.SurfaceElevated
import com.nanoassist.app.ui.theme.TextMuted
import com.nanoassist.app.ui.theme.TextPrimary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NanoAssistTheme {
                NanoAssistScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NanoAssistScreen(viewModel: AssistantViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    var showModelSheet by remember { mutableStateOf(false) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startVoiceInput()
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.retryLastContactSearch()
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) viewModel.retryLastFileSearch()
    }

    val importModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importModel(uri)
    }

    LaunchedEffect(uiState.messages.size, uiState.messages.lastOrNull()?.text?.length) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianBg),
                title = {
                    Column {
                        Text(
                            "NanoAssist",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        StatusPill(
                            isLoading = uiState.engineStatus.isLoading,
                            isReady = uiState.engineStatus.isReady,
                            modelName = uiState.engineStatus.loadedModelName,
                            backendLabel = uiState.engineStatus.activeBackend.label,
                            onClick = { showModelSheet = true }
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.toggleVoiceReplies() }) {
                        Icon(
                            imageVector = if (uiState.voiceRepliesEnabled) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = if (uiState.voiceRepliesEnabled) {
                                "Mute spoken replies"
                            } else {
                                "Enable spoken replies"
                            },
                            tint = when {
                                uiState.isSpeaking -> EmeraldOffline
                                uiState.voiceRepliesEnabled -> CyanAccent
                                else -> TextMuted
                            }
                        )
                    }
                    IconButton(onClick = { showModelSheet = true }) {
                        Icon(Icons.Rounded.Memory, "Manage offline models", tint = CyanAccent)
                    }
                    IconButton(onClick = { viewModel.clearChat() }) {
                        Icon(Icons.Rounded.DeleteSweep, "Clear chat", tint = TextMuted)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(uiState.messages, key = { it.id }) { msg ->
                    MessageBubble(
                        message = msg,
                        liveTorchOn = uiState.flashlightOn,
                        liveSosActive = uiState.sosActive,
                        onToggleFlash = { viewModel.toggleFlashlightQuick() },
                        onToggleSos = { viewModel.toggleSosQuick() },
                        onLaunchApp = { pkg -> viewModel.launchApp(pkg) },
                        onDialContact = { num -> viewModel.dialContact(num) },
                        onSmsContact = { num -> viewModel.smsContact(num) },
                        onOpenFile = { file -> viewModel.openFile(file) },
                        onRequestContactsPermission = {
                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        },
                        onRequestMediaPermission = {
                            mediaPermissionLauncher.launch(viewModel.requiredMediaPermissions())
                        },
                        onOpenWebSearch = { q -> viewModel.openWebSearch(q) },
                        onOpenSetting = { target -> viewModel.openSetting(target) }
                    )
                }
            }

            // Quick hardware & search chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = { viewModel.toggleFlashlightQuick() },
                    label = { Text(if (uiState.flashlightOn) "Flash ON" else "Flash") },
                    leadingIcon = {
                        Icon(
                            if (uiState.flashlightOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                            null,
                            tint = if (uiState.flashlightOn) AmberTorch else TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (uiState.flashlightOn) AmberTorch.copy(alpha = 0.16f) else SurfaceDark
                    )
                )
                AssistChip(
                    onClick = { viewModel.toggleSosQuick() },
                    label = { Text(if (uiState.sosActive) "Stop SOS" else "SOS") },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            null,
                            tint = if (uiState.sosActive) CoralAlert else AmberTorch,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(containerColor = SurfaceDark)
                )
                AssistChip(
                    onClick = { viewModel.sendMessage("apps") },
                    label = { Text("Apps") },
                    leadingIcon = { Icon(Icons.Rounded.Apps, null, tint = CyanAccent, modifier = Modifier.size(18.dp)) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = SurfaceDark)
                )
                AssistChip(
                    onClick = { viewModel.sendMessage("contacts") },
                    label = { Text("Contacts") },
                    leadingIcon = { Icon(Icons.Rounded.Person, null, tint = CyanAccent, modifier = Modifier.size(18.dp)) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = SurfaceDark)
                )
                AssistChip(
                    onClick = { viewModel.sendMessage("recent files") },
                    label = { Text("Files") },
                    leadingIcon = { Icon(Icons.Rounded.Description, null, tint = CyanAccent, modifier = Modifier.size(18.dp)) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = SurfaceDark)
                )
                AssistChip(
                    onClick = { viewModel.sendMessage("battery") },
                    label = { Text("Status") },
                    leadingIcon = { Icon(Icons.Rounded.BatteryStd, null, tint = EmeraldOffline, modifier = Modifier.size(18.dp)) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = SurfaceDark)
                )
            }

            // Active voice listening pill or dismissible error banner
            if (uiState.isListening) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = CoralAlert.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = CoralAlert,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = uiState.listeningPartial.ifBlank {
                                if (uiState.voiceOnDeviceOnly) "Listening offline…" else "Listening…"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.cancelVoiceInput() },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel listening",
                                tint = TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            } else {
                uiState.voiceError?.let { err ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = AmberTorch.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberTorch,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.dismissVoiceError() },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Message composer
            Surface(
                color = SurfaceDark,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Ask offline, tap mic, toggle flash…", color = TextMuted) },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = SurfaceBorder,
                            focusedContainerColor = SurfaceElevated,
                            unfocusedContainerColor = SurfaceElevated,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (input.isNotBlank()) {
                                    viewModel.sendMessage(input)
                                    input = ""
                                }
                            }
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                    val listening = uiState.isListening
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (listening) CoralAlert else SurfaceElevated)
                            .clickable {
                                if (listening) {
                                    viewModel.stopVoiceInput()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        viewModel.startVoiceInput()
                                    } else {
                                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (listening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                            contentDescription = if (listening) "Stop listening" else "Voice input",
                            tint = if (listening) ObsidianBg else CyanAccent
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    val generating = uiState.isGenerating
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (generating) CoralAlert else if (input.isNotBlank()) CyanAccent else SurfaceElevated
                            )
                            .clickable {
                                if (generating) {
                                    viewModel.stopGeneration()
                                } else if (input.isNotBlank()) {
                                    viewModel.sendMessage(input)
                                    input = ""
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (generating) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.Send,
                            contentDescription = if (generating) "Stop" else "Send",
                            tint = if (generating || input.isNotBlank()) ObsidianBg else TextMuted
                        )
                    }
                }
            }
        }
    }

    if (showModelSheet) {
        ModelManagerSheet(
            uiState = uiState,
            onDismiss = { showModelSheet = false },
            onDownload = { spec -> viewModel.downloadModel(spec) },
            onCancelDownload = { viewModel.cancelDownload() },
            onImportLocalFile = { importModelLauncher.launch(arrayOf("*/*")) },
            onSelectModel = { model -> viewModel.selectAndLoadModel(model) },
            onDeleteModel = { model -> viewModel.deleteModel(model) },
            onSelectBackend = { backend -> viewModel.setBackend(backend) },
            onToggleHybrid = { enabled -> viewModel.setHybridInstantActions(enabled) },
            onClearError = { viewModel.modelManager.clearDownloadError() }
        )
    }
}

@Composable
private fun StatusPill(
    isLoading: Boolean,
    isReady: Boolean,
    modelName: String?,
    backendLabel: String,
    onClick: () -> Unit
) {
    val dotColor: Color
    val label: String
    when {
        isLoading -> {
            dotColor = AmberTorch
            label = "Loading ${modelName ?: "model"}…"
        }
        isReady -> {
            dotColor = EmeraldOffline
            val shortName = modelName?.removeSuffix(".litertlm") ?: "Model"
            label = "Offline • $shortName ($backendLabel)"
        }
        else -> {
            dotColor = CyanAccent
            label = "Offline • Instant Mode (Tap to add LLM)"
        }
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(10.dp),
                strokeWidth = 1.5.dp,
                color = AmberTorch
            )
        } else {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
    }
}
