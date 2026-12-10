package com.example.ui.screens.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.crypto.DeviceIdentityKeys
import com.example.core.crypto.QrCodeGenerator
import com.example.data.prefs.UserProfilePrefs
import com.example.ui.components.CampusAvatar
import com.example.ui.theme.AvatarGradients
import com.example.ui.theme.ChatTextSize
import com.example.ui.theme.ChatWallpaper
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCampusColors
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileQrScreen(
    prefs: UserProfilePrefs,
    identityKeys: DeviceIdentityKeys?,
    qrUri: String,
    onPickPhotoCopy: suspend (Context, android.net.Uri) -> String?,
    onSaveProfile: (String, String, Int, String?, () -> Unit) -> Unit,
    onScanFriendQr: () -> Unit = {},
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val campusColors = LocalCampusColors.current

    var displayName by rememberSaveable(prefs.displayName) { mutableStateOf(prefs.displayName) }
    var aboutText by rememberSaveable(prefs.aboutText) { mutableStateOf(prefs.aboutText) }
    var colorIndex by rememberSaveable(prefs.avatarColorIndex) { mutableIntStateOf(prefs.avatarColorIndex) }
    var photoPath by rememberSaveable(prefs.photoPath) { mutableStateOf(prefs.photoPath) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(qrUri) {
        if (qrUri.isNotBlank()) {
            qrBitmap = QrCodeGenerator.generateQrBitmap(qrUri, sizePx = 640)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch { photoPath = onPickPhotoCopy(context, uri) }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("profile_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                title = { Text(stringResource(R.string.profile_title)) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // QR Card + Friend Code
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, campusColors.signalTeal.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(216.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White)
                                .padding(10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            val bmp = qrBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = stringResource(R.string.cd_qr_code),
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                CircularProgressIndicator(color = campusColors.indigoAccent)
                            }
                        }

                        Text(
                            text = prefs.friendCode.ifBlank { "MESH-0000" },
                            style = MaterialTheme.typography.headlineSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = campusColors.signalTeal,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("profile_friend_code_text"),
                        )

                        Text(
                            text = stringResource(R.string.profile_qr_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Friend Code", prefs.friendCode))
                                    scope.launch {
                                        snackbarHostState.showSnackbar(context.getString(R.string.snackbar_copied))
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("profile_copy_code_button"),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.profile_copy_code), maxLines = 1)
                            }
                            Button(
                                onClick = onScanFriendQr,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("profile_scan_qr_button"),
                            ) {
                                Text(stringResource(R.string.scan_qr_button), maxLines = 1)
                            }
                        }
                    }
                }

                // Editable Profile Section
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            CampusAvatar(
                                name = displayName.ifBlank { "U" },
                                colorIndex = colorIndex,
                                size = 78.dp,
                                photoPath = photoPath,
                            )
                            Surface(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.AddAPhoto,
                                        contentDescription = stringResource(R.string.setup_pick_photo),
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AvatarGradients.forEachIndexed { idx, pair ->
                                val selected = colorIndex == idx && photoPath == null
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(pair.first, pair.second)))
                                        .border(
                                            width = if (selected) 2.dp else 0.dp,
                                            color = if (selected) Color.White else Color.Transparent,
                                            shape = CircleShape,
                                        )
                                        .clickable {
                                            photoPath = null
                                            colorIndex = idx
                                        },
                                )
                            }
                        }

                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { if (it.length <= 32) displayName = it },
                            label = { Text(stringResource(R.string.setup_name_label)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = aboutText,
                            onValueChange = { if (it.length <= 80) aboutText = it },
                            label = { Text(stringResource(R.string.setup_about_label)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Button(
                            onClick = {
                                onSaveProfile(displayName, aboutText, colorIndex, photoPath) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(context.getString(R.string.profile_saved))
                                    }
                                }
                            },
                            enabled = displayName.trim().isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_save_button"),
                        ) {
                            Text(stringResource(R.string.profile_edit_save))
                        }
                    }
                }

                // Real Tink Cryptographic Identity Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = campusColors.signalTeal)
                            Text(
                                text = stringResource(R.string.profile_keys_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        KeyInfoBlock(
                            label = stringResource(R.string.profile_ed25519_label),
                            value = identityKeys?.ed25519Fingerprint ?: "Generating…",
                        )
                        KeyInfoBlock(
                            label = stringResource(R.string.profile_x25519_label),
                            value = identityKeys?.x25519Fingerprint ?: "Generating…",
                        )
                        KeyInfoBlock(
                            label = stringResource(R.string.profile_device_id_label),
                            value = "${identityKeys?.shortDeviceId ?: "----"}|1|BLE",
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = campusColors.directGreen,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(
                                    if (identityKeys?.isKeystoreBacked == true) {
                                        R.string.profile_keystore_backed
                                    } else {
                                        R.string.profile_keystore_local
                                    },
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = campusColors.directGreen,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyInfoBlock(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = JetBrainsMonoFontFamily,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerifySecurityCodeScreen(
    peerName: String,
    isVerified: Boolean,
    safetyBlocks: List<String>,
    onToggleVerified: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(safetyBlocks) {
        if (safetyBlocks.isNotEmpty()) {
            qrBitmap = QrCodeGenerator.generateQrBitmap(
                content = "cmesh://v1/verify?sn=${safetyBlocks.joinToString("")}",
                sizePx = 480,
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                title = { Text(stringResource(R.string.verify_security_title)) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Icon(
                imageVector = if (isVerified) Icons.Rounded.Verified else Icons.Rounded.Shield,
                contentDescription = null,
                tint = if (isVerified) campusColors.directGreen else campusColors.signalTeal,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = stringResource(R.string.verify_security_subtitle, peerName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Box(
                modifier = Modifier
                    .size(188.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White)
                    .padding(10.dp),
                contentAlignment = Alignment.Center,
            ) {
                qrBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = stringResource(R.string.cd_qr_code),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // 12 blocks of 5 digits (4 rows × 3 columns)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    safetyBlocks.chunked(3).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            row.forEach { block ->
                                Text(
                                    text = block,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = campusColors.signalTeal,
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { onToggleVerified(!isVerified) },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("verify_security_toggle_button"),
            ) {
                Text(
                    text = stringResource(
                        if (isVerified) R.string.verify_mark_verified else R.string.verify_mark_button,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    prefs: UserProfilePrefs,
    meshSnapshot: com.example.mesh.MeshEngineSnapshot,
    isKeystoreBacked: Boolean = true,
    hasReceivedNearbyBackup: Boolean = false,
    onSetLiveMesh: (Boolean) -> Unit,
    onSetRelayPolicy: (com.example.mesh.RelayPolicy) -> Unit,
    onSetRelayCapMb: (Int) -> Unit,
    onSetMaxLinks: (Int) -> Unit,
    onSetResumeOnBoot: (Boolean) -> Unit,
    onSetReadReceipts: (Boolean) -> Unit = {},
    onOpenStarred: () -> Unit = {},
    onOpenBackupRestore: () -> Unit = {},
    onCompactStorage: ((String) -> Unit) -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    onSetTheme: (ThemeMode) -> Unit,
    onSetTextSize: (ChatTextSize) -> Unit,
    onSetWallpaper: (ChatWallpaper) -> Unit,
    onSetReduceMotion: (Boolean) -> Unit,
    onLeaveDemo: () -> Unit,
    onRestoreDemo: () -> Unit,
    onDeleteEverything: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val campusColors = LocalCampusColors.current
    val oemGuide = remember { com.example.mesh.android.OemBatteryGuide.forCurrentDevice() }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                title = { Text(stringResource(R.string.settings_title)) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Help the Mesh & Power section (Phase 2)
            SettingsSectionCard(title = stringResource(R.string.settings_mesh_power_title)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_mesh_service_toggle), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.settings_mesh_service_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = prefs.liveMeshEnabled,
                        onCheckedChange = onSetLiveMesh,
                        modifier = Modifier.testTag("settings_live_mesh_switch"),
                    )
                }

                Text(
                    text = stringResource(R.string.settings_relay_mode_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    com.example.mesh.RelayPolicy.entries.forEach { policy ->
                        val label = when (policy) {
                            com.example.mesh.RelayPolicy.OFF -> stringResource(R.string.relay_mode_off)
                            com.example.mesh.RelayPolicy.ONLY_WHILE_CHARGING -> stringResource(R.string.relay_mode_charging)
                            com.example.mesh.RelayPolicy.ALWAYS -> stringResource(R.string.relay_mode_always)
                        }
                        FilterChip(
                            selected = prefs.relayPolicy == policy,
                            onClick = { onSetRelayPolicy(policy) },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.testTag("relay_policy_${policy.name.lowercase()}"),
                        )
                    }
                }

                Column {
                    Text(
                        text = stringResource(R.string.settings_relay_cap_label, prefs.relayStorageCapMb),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                    )
                    androidx.compose.material3.Slider(
                        value = prefs.relayStorageCapMb.toFloat(),
                        onValueChange = { onSetRelayCapMb((it / 25f).toInt() * 25) },
                        valueRange = 50f..500f,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_max_links_label, prefs.maxActiveLinks),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 4, 5).forEach { linkCount ->
                            FilterChip(
                                selected = prefs.maxActiveLinks == linkCount,
                                onClick = { onSetMaxLinks(linkCount) },
                                label = { Text("$linkCount links") },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_boot_resume), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.settings_boot_resume_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = prefs.resumeOnBoot,
                        onCheckedChange = onSetResumeOnBoot,
                    )
                }

                val kbUsed = (meshSnapshot.relayBytesUsed / 1024L).coerceAtLeast(0L)
                Text(
                    text = stringResource(
                        R.string.settings_mesh_stats_summary,
                        meshSnapshot.outboxCount,
                        meshSnapshot.relayStoreCount,
                        "$kbUsed KB",
                        meshSnapshot.dedupeCount,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = campusColors.signalTeal,
                )
            }

            // Messaging & Privacy section (Phase 3)
            SettingsSectionCard(title = stringResource(R.string.tab_chats)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_read_receipts), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.settings_read_receipts_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = prefs.sendReadReceipts,
                        onCheckedChange = onSetReadReceipts,
                        modifier = Modifier.testTag("settings_read_receipts_switch"),
                    )
                }

                OutlinedButton(
                    onClick = onRequestNotificationPermission,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_notif_perm_button"),
                ) {
                    Text(stringResource(R.string.settings_notifications_permission))
                }

                OutlinedButton(
                    onClick = onOpenStarred,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_open_starred_button"),
                ) {
                    Text(stringResource(R.string.starred_title))
                }
            }

            // Phase 6: Encrypted Backup & Phone Transfer
            SettingsSectionCard(title = stringResource(R.string.settings_backup_section)) {
                Text(
                    text = stringResource(R.string.settings_backup_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (hasReceivedNearbyBackup) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = campusColors.indigoAccent.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_backup_pending_badge),
                            style = MaterialTheme.typography.labelMedium,
                            color = campusColors.indigoAccent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                Button(
                    onClick = onOpenBackupRestore,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_open_backup_button"),
                ) {
                    Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_backup_open_cta))
                }
            }

            // Phase 6: OEM Battery & Background Reliability Guide
            SettingsSectionCard(title = stringResource(R.string.settings_battery_section)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BatteryChargingFull,
                        contentDescription = null,
                        tint = campusColors.signalTeal,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = oemGuide.brandTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = oemGuide.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                oemGuide.steps.forEachIndexed { idx, step ->
                    Text(
                        text = "${idx + 1}. $step",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { com.example.mesh.android.OemBatteryGuide.openBatterySettings(context) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_battery_button"),
                    ) {
                        Text(stringResource(R.string.settings_battery_open), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { com.example.mesh.android.OemBatteryGuide.openAppDetailsSettings(context) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_app_info_button"),
                    ) {
                        Text(stringResource(R.string.settings_app_info_open), maxLines = 1)
                    }
                }
            }

            // Phase 6: Offline & Security Diagnostics
            SettingsSectionCard(title = stringResource(R.string.settings_diagnostics_section)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = campusColors.directGreen,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.settings_diag_zero_internet),
                        style = MaterialTheme.typography.labelMedium,
                        color = campusColors.directGreen,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = campusColors.signalTeal,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(
                            if (isKeystoreBacked) R.string.profile_keystore_backed else R.string.profile_keystore_local,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = stringResource(
                        R.string.settings_diag_counters,
                        meshSnapshot.packetsRelayed,
                        meshSnapshot.packetsDropped,
                        meshSnapshot.directNearbyCount,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = {
                        onCompactStorage { summary ->
                            scope.launch { snackbarHostState.showSnackbar(summary) }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_compact_storage_button"),
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_compact_storage_cta))
                }
            }

            // Theme Mode
            SettingsSectionCard(title = stringResource(R.string.settings_theme)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val label = when (mode) {
                            ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                            ThemeMode.DARK -> stringResource(R.string.theme_dark)
                            ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                        }
                        FilterChip(
                            selected = prefs.themeMode == mode,
                            onClick = { onSetTheme(mode) },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}"),
                        )
                    }
                }
            }

            // Text Size
            SettingsSectionCard(title = stringResource(R.string.settings_text_size)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChatTextSize.entries.forEach { size ->
                        val label = when (size) {
                            ChatTextSize.COMPACT -> stringResource(R.string.text_size_small)
                            ChatTextSize.DEFAULT -> stringResource(R.string.text_size_default)
                            ChatTextSize.LARGE -> stringResource(R.string.text_size_large)
                        }
                        FilterChip(
                            selected = prefs.chatTextSize == size,
                            onClick = { onSetTextSize(size) },
                            label = { Text(label) },
                        )
                    }
                }
            }

            // Chat Wallpaper
            SettingsSectionCard(title = stringResource(R.string.settings_wallpaper)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChatWallpaper.entries.forEach { wp ->
                        val label = when (wp) {
                            ChatWallpaper.MIDNIGHT_GRID -> stringResource(R.string.wallpaper_grid)
                            ChatWallpaper.CONSTELLATION -> stringResource(R.string.wallpaper_constellation)
                            ChatWallpaper.MINIMAL -> stringResource(R.string.wallpaper_minimal)
                        }
                        FilterChip(
                            selected = prefs.chatWallpaper == wp,
                            onClick = { onSetWallpaper(wp) },
                            label = { Text(label, maxLines = 1) },
                        )
                    }
                }
            }

            // Reduce Motion
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_reduce_motion), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.settings_reduce_motion_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = prefs.reduceMotion,
                        onCheckedChange = onSetReduceMotion,
                    )
                }
            }

            // Demo Data controls
            SettingsSectionCard(title = stringResource(R.string.settings_demo_section)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (prefs.demoModeEnabled) {
                        OutlinedButton(
                            onClick = onLeaveDemo,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.demo_banner_action))
                        }
                    } else {
                        Button(
                            onClick = onRestoreDemo,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.demo_restore_action))
                        }
                    }
                }
            }

            // Danger Zone: Delete Everything
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = campusColors.alertRed.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, campusColors.alertRed.copy(alpha = 0.45f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_danger_zone),
                        style = MaterialTheme.typography.titleSmall,
                        color = campusColors.alertRed,
                    )
                    Button(
                        onClick = { showDeleteDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = campusColors.alertRed,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_everything_button"),
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_delete_all))
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.settings_delete_confirm_title)) },
            text = { Text(stringResource(R.string.settings_delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteEverything()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.settings_delete_confirm_button),
                        color = campusColors.alertRed,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            HorizontalDivider(color = LocalCampusColors.current.divider, thickness = 0.6.dp)
            content()
        }
    }
}
