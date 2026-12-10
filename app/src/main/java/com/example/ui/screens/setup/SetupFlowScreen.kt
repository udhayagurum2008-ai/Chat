package com.example.ui.screens.setup

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.crypto.OemBatteryGuide
import com.example.simulator.SimulatorState
import com.example.ui.components.CampusAvatar
import com.example.ui.theme.AvatarGradients
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCampusColors
import com.example.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SetupFlowScreen(
    initialName: String,
    initialAbout: String,
    initialColorIndex: Int,
    initialPhotoPath: String?,
    previewFriendCode: (String) -> String,
    simulatorState: SimulatorState,
    onPickPhotoCopy: suspend (Context, android.net.Uri) -> String?,
    onSaveIdentity: (String, String, Int, String?, () -> Unit) -> Unit,
    onFinishSetup: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = step > 0) { step -= 1 }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Step progress indicator
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val stepLabel = when (step) {
                0 -> stringResource(R.string.setup_step_identity)
                1 -> stringResource(R.string.setup_step_permissions)
                else -> stringResource(R.string.setup_step_discover)
            }
            Text(
                text = stepLabel,
                style = MaterialTheme.typography.labelMedium,
                color = LocalCampusColors.current.signalTeal,
            )
            LinearProgressIndicator(
                progress = { (step + 1) / 3f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = LocalCampusColors.current.signalTeal,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 560.dp),
        ) {
            when (step) {
                0 -> IdentitySetupStep(
                    initialName = initialName,
                    initialAbout = initialAbout,
                    initialColorIndex = initialColorIndex,
                    initialPhotoPath = initialPhotoPath,
                    previewFriendCode = previewFriendCode,
                    onPickPhotoCopy = onPickPhotoCopy,
                    onContinue = { name, about, colorIdx, photo ->
                        onSaveIdentity(name, about, colorIdx, photo) {
                            step = 1
                        }
                    },
                )
                1 -> PermissionsSetupStep(
                    onContinue = { step = 2 },
                )
                else -> DiscoverNearbyStep(
                    simulatorState = simulatorState,
                    onFinish = onFinishSetup,
                )
            }
        }
    }
}

@Composable
private fun IdentitySetupStep(
    initialName: String,
    initialAbout: String,
    initialColorIndex: Int,
    initialPhotoPath: String?,
    previewFriendCode: (String) -> String,
    onPickPhotoCopy: suspend (Context, android.net.Uri) -> String?,
    onContinue: (String, String, Int, String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val campusColors = LocalCampusColors.current

    var displayName by rememberSaveable { mutableStateOf(initialName) }
    var aboutText by rememberSaveable { mutableStateOf(initialAbout) }
    var selectedColor by rememberSaveable { mutableIntStateOf(initialColorIndex) }
    var photoPath by rememberSaveable { mutableStateOf(initialPhotoPath) }

    // Zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                photoPath = onPickPhotoCopy(context, uri)
            }
        }
    }

    val liveFriendCode = remember(displayName) {
        previewFriendCode(displayName.ifBlank { "CAMPUS" })
    }

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.setup_identity_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.setup_identity_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Avatar preview + photo picker
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    CampusAvatar(
                        name = displayName.ifBlank { "U" },
                        colorIndex = selectedColor,
                        size = 92.dp,
                        photoPath = photoPath,
                    )
                    Surface(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("setup_pick_photo_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AddAPhoto,
                                contentDescription = stringResource(R.string.setup_pick_photo),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                if (photoPath != null) {
                    TextButton(onClick = { photoPath = null }) {
                        Text(stringResource(R.string.setup_remove_photo))
                    }
                }

                Text(
                    text = stringResource(R.string.setup_avatar_colour),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AvatarGradients.forEachIndexed { idx, pair ->
                        val isSelected = selectedColor == idx && photoPath == null
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(pair.first, pair.second)))
                                .border(
                                    width = if (isSelected) 2.5.dp else 0.dp,
                                    color = if (isSelected) Color.White else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    photoPath = null
                                    selectedColor = idx
                                }
                                .testTag("avatar_color_$idx"),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { if (it.length <= 32) displayName = it },
                label = { Text(stringResource(R.string.setup_name_label)) },
                placeholder = { Text(stringResource(R.string.setup_name_placeholder)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_display_name_input"),
            )

            OutlinedTextField(
                value = aboutText,
                onValueChange = { if (it.length <= 80) aboutText = it },
                label = { Text(stringResource(R.string.setup_about_label)) },
                placeholder = { Text(stringResource(R.string.setup_about_placeholder)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_about_input"),
            )

            // Live Friend Code & On-device Key Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, campusColors.signalTeal.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = campusColors.signalTeal.copy(alpha = 0.16f),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = campusColors.signalTeal,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.setup_friend_code_preview),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = liveFriendCode,
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = campusColors.signalTeal,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Button(
            onClick = {
                val safeName = displayName.trim().ifBlank { "Campus Student" }
                onContinue(safeName, aboutText, selectedColor, photoPath)
            },
            enabled = displayName.trim().isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("setup_identity_continue_button"),
            shape = RoundedCornerShape(18.dp),
        ) {
            Text(
                text = stringResource(R.string.setup_continue),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun PermissionsSetupStep(
    onContinue: () -> Unit,
) {
    val context = LocalContext.current
    val campusColors = LocalCampusColors.current
    val batteryTip = remember { OemBatteryGuide.tipForCurrentDevice() }

    val nearbyPermissions = remember { requiredNearbyPermissions() }
    var nearbyGranted by remember { mutableStateOf(hasAllPermissions(context, nearbyPermissions)) }
    var nearbyDeniedOnce by remember { mutableStateOf(false) }

    val notificationNeeded = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var notifGranted by remember {
        mutableStateOf(
            !notificationNeeded || ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var notifDeniedOnce by remember { mutableStateOf(false) }

    val nearbyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val allOk = result.values.all { it }
        nearbyGranted = allOk
        if (!allOk) nearbyDeniedOnce = true
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notifGranted = granted
        if (!granted) notifDeniedOnce = true
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Card 1: Nearby devices
            PermissionWhyCard(
                icon = Icons.Rounded.BluetoothSearching,
                accent = campusColors.signalTeal,
                title = stringResource(R.string.perm_nearby_title),
                why = stringResource(R.string.perm_nearby_why),
                granted = nearbyGranted,
                deniedOnce = nearbyDeniedOnce,
                onAllow = { nearbyLauncher.launch(nearbyPermissions.toTypedArray()) },
                onOpenSettings = { OemBatteryGuide.openAppDetailsSettings(context) },
                buttonTag = "perm_nearby_allow",
            )

            // Card 2: Notifications
            PermissionWhyCard(
                icon = Icons.Rounded.NotificationsActive,
                accent = campusColors.indigoAccent,
                title = stringResource(R.string.perm_notifications_title),
                why = stringResource(R.string.perm_notifications_why),
                granted = notifGranted,
                deniedOnce = notifDeniedOnce,
                onAllow = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        notifGranted = true
                    }
                },
                onOpenSettings = { OemBatteryGuide.openAppDetailsSettings(context) },
                buttonTag = "perm_notif_allow",
            )

            // Card 3: Microphone (just-in-time explanation)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = campusColors.coral,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.perm_mic_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(R.string.perm_mic_why),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Card 4: Brand-specific Battery Tip
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, campusColors.gold.copy(alpha = 0.45f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = campusColors.gold,
                        )
                        Text(
                            text = stringResource(R.string.perm_battery_title, batteryTip.brandDisplay),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    Text(
                        text = batteryTip.steps,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { OemBatteryGuide.openAppDetailsSettings(context) },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.perm_battery_button))
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Button(
            onClick = onContinue,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("setup_permissions_continue_button"),
            shape = RoundedCornerShape(18.dp),
        ) {
            Text(
                text = stringResource(if (nearbyGranted) R.string.setup_continue else R.string.perm_skip_for_now),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun PermissionWhyCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    why: String,
    granted: Boolean,
    deniedOnce: Boolean,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    buttonTag: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (granted) accent.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(imageVector = icon, contentDescription = null, tint = accent)
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                if (granted) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = LocalCampusColors.current.directGreen,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.perm_granted),
                            style = MaterialTheme.typography.labelMedium,
                            color = LocalCampusColors.current.directGreen,
                        )
                    }
                }
            }
            Text(
                text = why,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!granted) {
                if (deniedOnce) {
                    Text(
                        text = stringResource(R.string.perm_denied_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalCampusColors.current.gold,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onAllow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag(buttonTag),
                    ) {
                        Text(stringResource(R.string.perm_allow))
                    }
                    if (deniedOnce) {
                        OutlinedButton(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(stringResource(R.string.perm_open_settings))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverNearbyStep(
    simulatorState: SimulatorState,
    onFinish: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current

    var foundFirstPeer by remember { mutableStateOf(false) }
    val firstPeer = simulatorState.nodes.firstOrNull { it.hopCount == 1 }
        ?: simulatorState.nodes.firstOrNull()

    LaunchedEffect(Unit) {
        delay(if (reduceMotion) 400L else 1400L)
        foundFirstPeer = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    val infinite = rememberInfiniteTransition(label = "discover_scan")
    val ringExpand by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ring_expand",
    )

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.weight(0.4f))

        Box(
            modifier = Modifier.size(230.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension * 0.48f
                listOf(0.35f, 0.68f, 1.0f).forEach { frac ->
                    drawCircle(
                        color = campusColors.signalTeal.copy(alpha = 0.22f),
                        radius = maxR * frac,
                        center = c,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
                if (!reduceMotion) {
                    drawCircle(
                        color = campusColors.signalTeal.copy(alpha = (1f - ringExpand) * 0.55f),
                        radius = maxR * ringExpand,
                        center = c,
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
                // Center self dot
                drawCircle(
                    color = campusColors.signalTeal,
                    radius = 10.dp.toPx(),
                    center = c,
                )
                if (foundFirstPeer) {
                    val peerOffset = Offset(c.x + maxR * 0.45f, c.y - maxR * 0.35f)
                    drawLine(
                        color = campusColors.directGreen.copy(alpha = 0.8f),
                        start = c,
                        end = peerOffset,
                        strokeWidth = 2.5.dp.toPx(),
                    )
                    drawCircle(
                        color = campusColors.directGreen.copy(alpha = 0.28f),
                        radius = 22.dp.toPx(),
                        center = peerOffset,
                    )
                    drawCircle(
                        color = campusColors.directGreen,
                        radius = 8.dp.toPx(),
                        center = peerOffset,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(if (foundFirstPeer) R.string.discover_found_title else R.string.discover_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.discover_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(18.dp))

        AnimatedVisibility(
            visible = foundFirstPeer && firstPeer != null,
            enter = fadeIn() + scaleIn(),
        ) {
            firstPeer?.let { peer ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = campusColors.directGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, campusColors.directGreen.copy(alpha = 0.55f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Celebration,
                            contentDescription = null,
                            tint = campusColors.gold,
                        )
                        Text(
                            text = stringResource(R.string.discover_first_peer_badge, peer.name, peer.zone),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onFinish,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("setup_finish_button"),
            shape = RoundedCornerShape(18.dp),
        ) {
            Text(
                text = stringResource(if (foundFirstPeer) R.string.discover_start_chatting else R.string.discover_skip),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

private fun requiredNearbyPermissions(): List<String> {
    return buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_ADVERTISE)
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
}

private fun hasAllPermissions(context: Context, permissions: List<String>): Boolean =
    permissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
