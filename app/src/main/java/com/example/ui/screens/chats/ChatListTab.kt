package com.example.ui.screens.chats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.ConversationEntity
import com.example.data.db.ConversationType
import com.example.data.db.DeliveryStatus
import com.example.data.db.PresenceState
import com.example.simulator.VirtualNode
import com.example.ui.components.CampusAvatar
import com.example.ui.components.DeliveryStatusTicks
import com.example.ui.components.TimeFormatter
import com.example.ui.components.VerifiedBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCampusColors

enum class ChatFilter {
    ALL,
    UNREAD,
    GROUPS,
    NOTES,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListTab(
    conversations: List<ConversationEntity>,
    typingConversationIds: Set<String> = emptySet(),
    searchActive: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenMessageRequests: () -> Unit = {},
    onTogglePin: (ConversationEntity) -> Unit,
    onToggleArchive: (ConversationEntity) -> Unit,
    onToggleMute: (ConversationEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val campusColors = LocalCampusColors.current
    var selectedFilter by rememberSaveable { mutableStateOf(ChatFilter.ALL) }
    var showArchived by rememberSaveable { mutableStateOf(false) }

    val nonBlocked = remember(conversations) { conversations.filter { !it.isBlocked } }
    val requestList = remember(nonBlocked) { nonBlocked.filter { it.isMessageRequest } }
    val acceptedList = remember(nonBlocked) { nonBlocked.filter { !it.isMessageRequest } }
    val archivedList = remember(acceptedList) { acceptedList.filter { it.isArchived } }
    val filtered = remember(acceptedList, selectedFilter, searchQuery, showArchived) {
        val base = if (showArchived) {
            acceptedList.filter { it.isArchived }
        } else {
            acceptedList.filter { !it.isArchived }
        }
        val byFilter = when (selectedFilter) {
            ChatFilter.ALL -> base
            ChatFilter.UNREAD -> base.filter { it.unreadCount > 0 }
            ChatFilter.GROUPS -> base.filter {
                it.type == ConversationType.GROUP.name || it.type == ConversationType.CHANNEL.name
            }
            ChatFilter.NOTES -> base.filter { it.hasNotes }
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) byFilter else byFilter.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.lastMessagePreview.contains(q, ignoreCase = true) ||
                it.friendCode.contains(q, ignoreCase = true)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(visible = searchActive) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text(stringResource(R.string.search_chats_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = {
                        onSearchQueryChange("")
                        onCloseSearch()
                    }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close_search),
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("chat_search_input"),
            )
        }

        // Filter Chips row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(ChatFilter.entries) { filter ->
                val label = when (filter) {
                    ChatFilter.ALL -> stringResource(R.string.filter_all)
                    ChatFilter.UNREAD -> stringResource(R.string.filter_unread)
                    ChatFilter.GROUPS -> stringResource(R.string.filter_groups)
                    ChatFilter.NOTES -> stringResource(R.string.filter_notes)
                }
                val selected = selectedFilter == filter
                FilterChip(
                    selected = selected,
                    onClick = { selectedFilter = filter },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    shape = RoundedCornerShape(999.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = campusColors.signalTeal.copy(alpha = 0.2f),
                        selectedLabelColor = campusColors.signalTeal,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = MaterialTheme.colorScheme.outline,
                        selectedBorderColor = campusColors.signalTeal,
                    ),
                    modifier = Modifier.testTag("chat_filter_${filter.name.lowercase()}"),
                )
            }
        }

        if (requestList.isNotEmpty() && !showArchived) {
            Surface(
                onClick = onOpenMessageRequests,
                color = campusColors.signalTeal.copy(alpha = 0.12f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("message_requests_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MarkEmailUnread,
                        contentDescription = null,
                        tint = campusColors.signalTeal,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.msg_requests_banner_title, requestList.size),
                            style = MaterialTheme.typography.titleSmall,
                            color = campusColors.signalTeal,
                        )
                        Text(
                            text = stringResource(R.string.msg_requests_banner_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            HorizontalDivider(color = campusColors.divider, thickness = 0.6.dp)
        }

        if (archivedList.isNotEmpty()) {
            Surface(
                onClick = { showArchived = !showArchived },
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("archived_toggle_row"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = if (showArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                        contentDescription = null,
                        tint = campusColors.signalTeal,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.archived_chats, archivedList.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (showArchived) {
                        Text(
                            text = stringResource(R.string.close),
                            style = MaterialTheme.typography.labelMedium,
                            color = campusColors.signalTeal,
                        )
                    }
                }
            }
            HorizontalDivider(color = campusColors.divider, thickness = 0.6.dp)
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = campusColors.raisedSurface,
                        modifier = Modifier.size(72.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ChatBubbleOutline,
                                contentDescription = null,
                                tint = campusColors.signalTeal,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            stringResource(R.string.chat_search_empty, searchQuery)
                        } else {
                            stringResource(R.string.chat_empty_title)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    if (searchQuery.isBlank()) {
                        Text(
                            text = stringResource(R.string.chat_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 88.dp),
            ) {
                items(
                    items = filtered,
                    key = { it.id },
                ) { convo ->
                    SwipeableChatRow(
                        conversation = convo,
                        isTyping = convo.id in typingConversationIds,
                        onClick = { onOpenChat(convo.id) },
                        onPin = { onTogglePin(convo) },
                        onArchive = { onToggleArchive(convo) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableChatRow(
    conversation: ConversationEntity,
    isTyping: Boolean,
    onClick: () -> Unit,
    onPin: () -> Unit,
    onArchive: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onPin()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onArchive()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val isStart = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val bg = if (isStart) {
                campusColors.indigoAccent.copy(alpha = 0.25f)
            } else {
                campusColors.gold.copy(alpha = 0.22f)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bg)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (isStart) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(
                    imageVector = if (isStart) {
                        Icons.Rounded.PushPin
                    } else if (conversation.isArchived) {
                        Icons.Rounded.Unarchive
                    } else {
                        Icons.Rounded.Archive
                    },
                    contentDescription = null,
                    tint = if (isStart) campusColors.indigoAccent else campusColors.gold,
                )
            }
        },
    ) {
        ChatListItemRow(
            conversation = conversation,
            isTyping = isTyping,
            onClick = onClick,
        )
    }
}

@Composable
private fun ChatListItemRow(
    conversation: ConversationEntity,
    isTyping: Boolean,
    onClick: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    val type = runCatching { ConversationType.valueOf(conversation.type) }
        .getOrDefault(ConversationType.DIRECT)
    val presence = runCatching { PresenceState.valueOf(conversation.presenceState) }
        .getOrDefault(PresenceState.OFFLINE)
    val deliveryStatus = runCatching { DeliveryStatus.valueOf(conversation.lastMessageDeliveryStatus) }
        .getOrDefault(DeliveryStatus.READ)

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("chat_row_${conversation.id}"),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CampusAvatar(
                    name = conversation.title,
                    colorIndex = conversation.avatarColorIndex,
                    size = 52.dp,
                    conversationType = type,
                    presenceState = presence,
                    showPresenceDot = type == ConversationType.DIRECT,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = conversation.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (conversation.isVerified) {
                            VerifiedBadge()
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = TimeFormatter.formatListTime(conversation.lastMessageTimeMillis),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = if (conversation.unreadCount > 0) {
                                campusColors.signalTeal
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (isTyping) {
                            Text(
                                text = stringResource(R.string.status_typing),
                                style = MaterialTheme.typography.bodyMedium,
                                color = campusColors.signalTeal,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                        } else if (conversation.draftText.isNotBlank()) {
                            Text(
                                text = "Draft: ${conversation.draftText}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = campusColors.coral,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            if (conversation.lastMessageOutgoing) {
                                DeliveryStatusTicks(status = deliveryStatus)
                            }
                            Text(
                                text = conversation.lastMessagePreview,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (conversation.isPinned) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = stringResource(R.string.action_pin),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        if (conversation.isMuted) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                                contentDescription = stringResource(R.string.action_mute),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        if (conversation.unreadCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(campusColors.signalTeal)
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = conversation.unreadCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF04261F),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(start = 82.dp, end = 16.dp),
                color = campusColors.divider,
                thickness = 0.6.dp,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatBottomSheet(
    nearbyPeers: List<VirtualNode>,
    onDismiss: () -> Unit,
    onAddByCode: (String) -> Unit,
    onScanQr: () -> Unit = {},
    onCreateGroup: () -> Unit = {},
    onSelectPeer: (VirtualNode) -> Unit,
    onShowMyQr: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val campusColors = LocalCampusColors.current
    var codeInput by rememberSaveable { mutableStateOf("") }
    var invalidCode by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
            Text(
                text = stringResource(R.string.new_chat_title),
                style = MaterialTheme.typography.headlineSmall,
            )

            OutlinedTextField(
                value = codeInput,
                onValueChange = {
                    codeInput = it
                    invalidCode = false
                },
                label = { Text(stringResource(R.string.add_by_code_label)) },
                placeholder = { Text(stringResource(R.string.add_by_code_placeholder)) },
                isError = invalidCode,
                supportingText = if (invalidCode) {
                    { Text(stringResource(R.string.add_by_code_invalid)) }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("new_chat_friend_code_input"),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        val trimmed = codeInput.trim()
                        if (trimmed.length >= 4 && (trimmed.contains("-") || trimmed.startsWith("cmesh://"))) {
                            onAddByCode(trimmed)
                        } else {
                            invalidCode = true
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("add_by_code_submit_button"),
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.add_by_code_button))
                }
                OutlinedButton(
                    onClick = onScanQr,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("sheet_scan_qr_button"),
                ) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.scan_qr_button))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onCreateGroup,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sheet_new_group_button"),
                ) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.new_group_button))
                }
                OutlinedButton(
                    onClick = onShowMyQr,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("sheet_show_qr_button"),
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }

            if (nearbyPeers.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.nearby_peers_header),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                nearbyPeers.take(4).forEach { peer ->
                    Surface(
                        onClick = { onSelectPeer(peer) },
                        shape = RoundedCornerShape(16.dp),
                        color = campusColors.raisedSurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CampusAvatar(
                                name = peer.name,
                                colorIndex = peer.avatarColorIndex,
                                size = 40.dp,
                                presenceState = if (peer.hopCount == 1) PresenceState.NEARBY_DIRECT else PresenceState.IN_MESH,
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
                            Text(
                                text = if (peer.hopCount == 1) "Direct" else "${peer.hopCount} hops",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (peer.hopCount == 1) campusColors.directGreen else campusColors.signalTeal,
                            )
                        }
                    }
                }
            }
        }
    }
}
