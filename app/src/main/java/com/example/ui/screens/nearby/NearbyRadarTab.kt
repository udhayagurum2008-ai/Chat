package com.example.ui.screens.nearby

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.PresenceState
import com.example.simulator.MeshSimulator
import com.example.simulator.SimulatorState
import com.example.simulator.VirtualNode
import com.example.ui.components.CampusAvatar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCampusColors
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun NearbyRadarTab(
    simulatorState: SimulatorState,
    meshSnapshot: com.example.mesh.MeshEngineSnapshot,
    hardwareHealth: com.example.mesh.android.HardwareHealthStatus,
    onRequestNearbyPermissions: () -> Unit,
    onFixBluetooth: () -> Unit,
    onFixWifi: () -> Unit,
    onFixPlayServices: () -> Unit,
    onOpenLivePeerChat: (com.example.mesh.ConnectedPeer) -> Unit,
    onOpenPeerChat: (VirtualNode) -> Unit,
    onOpenSimulatorControls: () -> Unit,
    onOpenMyQr: () -> Unit,
    onTriggerWave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val campusColors = LocalCampusColors.current
    var viewIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Radar, 1 = List
    var selectedNode by remember { mutableStateOf<VirtualNode?>(null) }

    val showLivePeers = meshSnapshot.connectedPeers.isNotEmpty()
    val displayedDirect = if (showLivePeers) meshSnapshot.directNearbyCount else simulatorState.directNearbyCount
    val displayedReachable = if (showLivePeers) meshSnapshot.reachableEstimate else simulatorState.reachableEstimate

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
    ) {
        // Hardware & Play Services Health Fix Card (only shown when something needs attention)
        if (!hardwareHealth.allReadyForLiveMesh || !hardwareHealth.wifiEnabled) {
            item(key = "hardware_health_card") {
                HardwareHealthFixCard(
                    health = hardwareHealth,
                    onFixPermissions = onRequestNearbyPermissions,
                    onFixBluetooth = onFixBluetooth,
                    onFixWifi = onFixWifi,
                    onFixPlayServices = onFixPlayServices,
                )
            }
        }

        // Radar / List switcher + Simulator button
        item(key = "radar_controls") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    SegmentedButton(
                        selected = viewIndex == 0,
                        onClick = { viewIndex = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = { Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(stringResource(R.string.nearby_radar_tab)) },
                    )
                    SegmentedButton(
                        selected = viewIndex == 1,
                        onClick = { viewIndex = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = { Icon(Icons.Rounded.ViewList, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(stringResource(R.string.nearby_list_tab)) },
                    )
                }

                Surface(
                    onClick = onOpenSimulatorControls,
                    shape = RoundedCornerShape(14.dp),
                    color = campusColors.raisedSurface,
                    border = BorderStroke(1.dp, campusColors.signalTeal.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("open_simulator_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Science,
                            contentDescription = null,
                            tint = campusColors.signalTeal,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.nearby_open_simulator),
                            style = MaterialTheme.typography.labelMedium,
                            color = campusColors.signalTeal,
                        )
                    }
                }
            }
        }

        // Reachability summary strip (always clearly labeled as estimate)
        item(key = "metrics_strip") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricPill(
                    label = stringResource(R.string.nearby_direct_count, displayedDirect),
                    accent = campusColors.directGreen,
                    modifier = Modifier.weight(1f),
                )
                MetricPill(
                    label = stringResource(R.string.nearby_reachability_estimate, displayedReachable),
                    accent = campusColors.signalTeal,
                    modifier = Modifier.weight(1.3f),
                )
            }
        }

        // Real connected phones section (when live Nearby Connections peers are in range!)
        if (showLivePeers) {
            item(key = "live_peers_header") {
                Text(
                    text = "${stringResource(R.string.mesh_source_live)} (${meshSnapshot.connectedPeers.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = campusColors.directGreen,
                )
            }
            items(meshSnapshot.connectedPeers, key = { "live_${it.endpointId}" }) { livePeer ->
                Surface(
                    onClick = { onOpenLivePeerChat(livePeer) },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, campusColors.directGreen.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CampusAvatar(
                            name = livePeer.displayName,
                            colorIndex = Math.abs(livePeer.friendCode.hashCode()) % 8,
                            size = 44.dp,
                            presenceState = PresenceState.NEARBY_DIRECT,
                            showPresenceDot = true,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(livePeer.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${livePeer.friendCode} • Verified BLE • ~${livePeer.estimatedReachable} est.",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = campusColors.directGreen,
                            )
                        }
                        Button(
                            onClick = { onOpenLivePeerChat(livePeer) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text("Chat")
                        }
                    }
                }
            }
        }

        if (viewIndex == 0) {
            item(key = "radar_canvas") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        RadarTopologyCanvas(
                            state = simulatorState,
                            selectedNodeId = selectedNode?.id,
                            onSelectNode = { selectedNode = it },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            val inspected = selectedNode?.let { sel ->
                simulatorState.nodes.find { it.id == sel.id }
            } ?: simulatorState.nodes.firstOrNull { it.hopCount == 1 }

            if (inspected != null) {
                item(key = "inspected_peer") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, campusColors.signalTeal.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CampusAvatar(
                                name = inspected.name,
                                colorIndex = inspected.avatarColorIndex,
                                size = 44.dp,
                                presenceState = if (inspected.hopCount == 1) PresenceState.NEARBY_DIRECT else PresenceState.IN_MESH,
                                showPresenceDot = true,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(inspected.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${inspected.friendCode} • ${inspected.zone} • " +
                                        if (inspected.hopCount == 1) "Direct" else if (inspected.hopCount > 1) "${inspected.hopCount} hops" else "Out of range",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Button(
                                onClick = { onOpenPeerChat(inspected) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("radar_chat_peer_button"),
                            ) {
                                Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Chat")
                            }
                        }
                    }
                }
            }

            item(key = "radar_quick_buttons") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onTriggerWave,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("radar_ping_wave_button"),
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pulse mesh")
                    }
                    OutlinedButton(
                        onClick = onOpenMyQr,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("My QR")
                    }
                }
            }
        } else {
            val sortedNodes = simulatorState.nodes.sortedWith(
                compareBy<VirtualNode> { if (it.hopCount == 0) 99 else it.hopCount }
                    .thenByDescending { it.signalQuality },
            )
            items(sortedNodes, key = { it.id }) { peer ->
                Surface(
                    onClick = { onOpenPeerChat(peer) },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CampusAvatar(
                            name = peer.name,
                            colorIndex = peer.avatarColorIndex,
                            size = 44.dp,
                            presenceState = when (peer.hopCount) {
                                1 -> PresenceState.NEARBY_DIRECT
                                in 2..5 -> PresenceState.IN_MESH
                                else -> PresenceState.OFFLINE
                            },
                            showPresenceDot = true,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(peer.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${peer.friendCode} • ${peer.zone}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SignalCellularAlt,
                                contentDescription = null,
                                tint = when (peer.hopCount) {
                                    1 -> campusColors.directGreen
                                    in 2..5 -> campusColors.signalTeal
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = when (peer.hopCount) {
                                    1 -> "Direct"
                                    in 2..5 -> "${peer.hopCount} hops"
                                    else -> "Far"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = when (peer.hopCount) {
                                    1 -> campusColors.directGreen
                                    in 2..5 -> campusColors.signalTeal
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HardwareHealthFixCard(
    health: com.example.mesh.android.HardwareHealthStatus,
    onFixPermissions: () -> Unit,
    onFixBluetooth: () -> Unit,
    onFixWifi: () -> Unit,
    onFixPlayServices: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = campusColors.gold.copy(alpha = if (campusColors.isDark) 0.13f else 0.16f),
        border = BorderStroke(1.dp, campusColors.gold.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hardware_health_fix_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.health_fix_title),
                style = MaterialTheme.typography.titleSmall,
                color = campusColors.gold,
            )
            if (!health.playServicesOk) {
                HealthIssueRow(
                    issue = stringResource(R.string.health_issue_play_services),
                    action = stringResource(R.string.health_fix_play_services),
                    onClick = onFixPlayServices,
                )
            }
            if (!health.nearbyPermissionsGranted) {
                HealthIssueRow(
                    issue = stringResource(R.string.health_issue_permissions),
                    action = stringResource(R.string.health_fix_permissions),
                    onClick = onFixPermissions,
                )
            }
            if (!health.bluetoothEnabled) {
                HealthIssueRow(
                    issue = stringResource(R.string.health_issue_bluetooth_off),
                    action = stringResource(R.string.health_fix_bluetooth),
                    onClick = onFixBluetooth,
                )
            }
            if (!health.wifiEnabled) {
                HealthIssueRow(
                    issue = stringResource(R.string.health_issue_wifi_off),
                    action = stringResource(R.string.health_fix_wifi),
                    onClick = onFixWifi,
                )
            }
        }
    }
}

@Composable
private fun HealthIssueRow(
    issue: String,
    action: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = issue,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(action, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun RadarTopologyCanvas(
    state: SimulatorState,
    selectedNodeId: String?,
    onSelectNode: (VirtualNode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val campusColors = LocalCampusColors.current
    val outlineColor = MaterialTheme.colorScheme.outline

    Canvas(
        modifier = modifier.pointerInput(state.nodes) {
            detectTapGestures { tapOffset ->
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxR = minOf(size.width, size.height) * 0.44f
                val closest = state.nodes.minByOrNull { node ->
                    val nx = cx + node.x * maxR
                    val ny = cy + node.y * maxR
                    hypot((nx - tapOffset.x).toDouble(), (ny - tapOffset.y).toDouble())
                }
                if (closest != null) {
                    val nx = cx + closest.x * maxR
                    val ny = cy + closest.y * maxR
                    if (hypot((nx - tapOffset.x).toDouble(), (ny - tapOffset.y).toDouble()) < 54f) {
                        onSelectNode(closest)
                    }
                }
            }
        },
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = size.minDimension * 0.44f

        // Concentric hop rings (1, 2, 3, 4)
        listOf(0.28f, 0.52f, 0.76f, 1.0f).forEachIndexed { idx, frac ->
            drawCircle(
                color = if (idx == 0) campusColors.signalTeal.copy(alpha = 0.25f) else outlineColor.copy(alpha = 0.45f),
                radius = maxR * frac,
                center = Offset(cx, cy),
                style = Stroke(width = 1.2.dp.toPx()),
            )
        }

        // Coordinate lookup for nodes + SELF
        val coords = HashMap<String, Offset>(state.nodes.size + 1)
        coords[MeshSimulator.SELF_ID] = Offset(cx, cy)
        state.nodes.forEach { n ->
            coords[n.id] = Offset(cx + n.x * maxR, cy + n.y * maxR)
        }

        // Mesh links
        state.links.forEach { link ->
            val a = coords[link.fromId] ?: return@forEach
            val b = coords[link.toId] ?: return@forEach
            val isDirect = link.fromId == MeshSimulator.SELF_ID || link.toId == MeshSimulator.SELF_ID
            drawLine(
                color = if (isDirect) {
                    campusColors.directGreen.copy(alpha = 0.55f)
                } else {
                    campusColors.signalTeal.copy(alpha = 0.2f)
                },
                start = a,
                end = b,
                strokeWidth = if (isDirect) 2.dp.toPx() else 1.1.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Animated packet-travel pulses along edges
        state.pulses.forEach { pulse ->
            val a = coords[pulse.fromId] ?: return@forEach
            val b = coords[pulse.toId] ?: return@forEach
            val px = a.x + (b.x - a.x) * pulse.progress
            val py = a.y + (b.y - a.y) * pulse.progress
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(campusColors.gold.copy(alpha = 0.75f), Color.Transparent),
                    center = Offset(px, py),
                    radius = 12.dp.toPx(),
                ),
                radius = 12.dp.toPx(),
                center = Offset(px, py),
            )
            drawCircle(
                color = campusColors.gold,
                radius = 3.5.dp.toPx(),
                center = Offset(px, py),
            )
        }

        // Draw virtual nodes
        state.nodes.forEach { node ->
            val pos = coords[node.id] ?: return@forEach
            val isSelected = node.id == selectedNodeId
            val dotColor = when (node.hopCount) {
                1 -> campusColors.directGreen
                2 -> campusColors.signalTeal
                3, 4, 5 -> campusColors.indigoAccent
                else -> outlineColor
            }
            if (isSelected || node.hopCount == 1) {
                drawCircle(
                    color = dotColor.copy(alpha = if (isSelected) 0.35f else 0.18f),
                    radius = if (isSelected) 16.dp.toPx() else 11.dp.toPx(),
                    center = pos,
                )
            }
            drawCircle(
                color = dotColor,
                radius = if (isSelected) 6.5.dp.toPx() else 4.5.dp.toPx(),
                center = pos,
            )
        }

        // Center "YOU" beacon
        drawCircle(
            brush = Brush.radialGradient(
                listOf(campusColors.signalTeal.copy(alpha = 0.45f), Color.Transparent),
                center = Offset(cx, cy),
                radius = 24.dp.toPx(),
            ),
            radius = 24.dp.toPx(),
            center = Offset(cx, cy),
        )
        drawCircle(
            color = campusColors.signalTeal,
            radius = 8.dp.toPx(),
            center = Offset(cx, cy),
        )
        drawCircle(
            color = Color.White,
            radius = 3.dp.toPx(),
            center = Offset(cx, cy),
        )
    }
}

@Composable
private fun MetricPill(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = JetBrainsMonoFontFamily,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimulatorControlSheet(
    state: SimulatorState,
    onDismiss: () -> Unit,
    onToggleRunning: () -> Unit,
    onChangeNodeCount: (Int) -> Unit,
    onChangeSpeed: (Float) -> Unit,
    onInjectWave: () -> Unit,
    onSimulateIncomingMessage: () -> Unit,
    onSimulateMessageRequest: () -> Unit = {},
) {
    val campusColors = LocalCampusColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Science,
                    contentDescription = null,
                    tint = campusColors.signalTeal,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.simulator_title), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        stringResource(R.string.simulator_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    onClick = onToggleRunning,
                    shape = CircleShape,
                    color = if (state.isRunning) campusColors.signalTeal else campusColors.raisedSurface,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("simulator_toggle_running"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (state.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(
                                if (state.isRunning) R.string.simulator_paused else R.string.simulator_running,
                            ),
                            tint = if (state.isRunning) Color(0xFF04261F) else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Live stats grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SimStatCard(
                    title = stringResource(R.string.simulator_stats_links),
                    value = state.links.size.toString(),
                    modifier = Modifier.weight(1f),
                )
                SimStatCard(
                    title = stringResource(R.string.simulator_stats_avg_hops),
                    value = "%.1f".format(state.averageHops),
                    modifier = Modifier.weight(1f),
                )
                SimStatCard(
                    title = stringResource(R.string.simulator_stats_relayed),
                    value = state.packetsRelayed.toString(),
                    modifier = Modifier.weight(1f),
                )
            }

            // Node count slider (20–50 virtual phones)
            Column {
                Text(
                    text = stringResource(R.string.simulator_nodes_label, state.virtualPhoneCount),
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                )
                Slider(
                    value = state.virtualPhoneCount.toFloat(),
                    onValueChange = { onChangeNodeCount(it.roundToInt()) },
                    valueRange = 20f..50f,
                    steps = 29,
                )
            }

            // Walking speed slider
            Column {
                Text(
                    text = stringResource(R.string.simulator_speed_label, "%.1f×".format(state.speedMultiplier)),
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                )
                Slider(
                    value = state.speedMultiplier,
                    onValueChange = onChangeSpeed,
                    valueRange = 0.25f..2.5f,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onInjectWave,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sim_inject_wave_button"),
                ) {
                    Text(stringResource(R.string.simulator_inject_wave), maxLines = 1)
                }
                OutlinedButton(
                    onClick = onSimulateIncomingMessage,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sim_inject_incoming_button"),
                ) {
                    Text("Incoming msg", maxLines = 1)
                }
            }

            OutlinedButton(
                onClick = onSimulateMessageRequest,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sim_message_request_button"),
            ) {
                Text(stringResource(R.string.sim_message_request_action))
            }
        }
    }
}

@Composable
private fun SimStatCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = LocalCampusColors.current.raisedSurface,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = JetBrainsMonoFontFamily,
                color = LocalCampusColors.current.signalTeal,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
