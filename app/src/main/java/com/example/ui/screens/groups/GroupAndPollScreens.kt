package com.example.ui.screens.groups

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.ConversationEntity
import com.example.data.db.ConversationType
import com.example.data.db.SosAlertEntity
import com.example.data.repository.ChatRepository
import com.example.mesh.PollStateJson
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import com.example.core.crypto.QrCodeGenerator
import com.example.ui.components.CampusAvatar
import com.example.ui.theme.AvatarGradients
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCampusColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.LaunchedEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGroupBottomSheet(
    contacts: List<ConversationEntity>,
    onDismiss: () -> Unit,
    onCreate: (title: String, desc: String, colorIdx: Int, members: List<Pair<String, String>>) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val campusColors = LocalCampusColors.current
    var title by rememberSaveable { mutableStateOf("") }
    var desc by rememberSaveable { mutableStateOf("") }
    var colorIdx by rememberSaveable { mutableIntStateOf(0) }
    val selectedCodes = remember { mutableStateListOf<String>() }

    val directContacts = remember(contacts) {
        contacts.filter { it.type == ConversationType.DIRECT.name && !it.isBlocked && !it.isMessageRequest }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.create_group_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                text = stringResource(R.string.create_group_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 40) title = it },
                label = { Text(stringResource(R.string.group_name_label)) },
                placeholder = { Text(stringResource(R.string.group_name_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_group_name_input"),
            )

            OutlinedTextField(
                value = desc,
                onValueChange = { if (it.length <= 100) desc = it },
                label = { Text(stringResource(R.string.group_desc_label)) },
                placeholder = { Text(stringResource(R.string.group_desc_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AvatarGradients.forEachIndexed { idx, pair ->
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(pair.first, pair.second)))
                            .border(
                                width = if (idx == colorIdx) 2.5.dp else 0.dp,
                                color = if (idx == colorIdx) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape,
                            )
                            .clickable { colorIdx = idx },
                    )
                }
            }

            if (directContacts.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.group_pick_members),
                    style = MaterialTheme.typography.titleSmall,
                )
                directContacts.take(8).forEach { contact ->
                    val checked = contact.friendCode in selectedCodes
                    Surface(
                        onClick = {
                            if (checked) selectedCodes.remove(contact.friendCode) else selectedCodes.add(contact.friendCode)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (checked) campusColors.signalTeal.copy(alpha = 0.14f) else campusColors.raisedSurface,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (checked) selectedCodes.remove(contact.friendCode) else selectedCodes.add(contact.friendCode)
                                },
                            )
                            CampusAvatar(
                                name = contact.title,
                                colorIndex = contact.avatarColorIndex,
                                size = 34.dp,
                                showPresenceDot = false,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    contact.friendCode,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val members = directContacts
                        .filter { it.friendCode in selectedCodes }
                        .map { it.title to it.friendCode }
                    onCreate(title, desc, colorIdx, members)
                },
                enabled = title.trim().length >= 2,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("create_group_submit_button"),
            ) {
                Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.group_create_cta))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoScreen(
    conversation: ConversationEntity?,
    allContacts: List<ConversationEntity>,
    inviteUri: String,
    onAddMember: (name: String, friendCode: String) -> Unit,
    onRemoveMemberAndRotate: (friendCode: String) -> Unit,
    onSetDisappearingTimer: (Long) -> Unit,
    onLeaveGroup: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val campusColors = LocalCampusColors.current

    var showTimerDialog by remember { mutableStateOf(false) }
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }

    val members = remember(conversation?.groupMembersCsv) {
        ChatRepository.parseGroupMembers(conversation?.groupMembersCsv.orEmpty())
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                title = { Text(stringResource(R.string.group_info_title)) },
            )
        },
    ) { innerPadding ->
        if (conversation == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("Group not found")
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CampusAvatar(
                        name = conversation.title,
                        colorIndex = conversation.avatarColorIndex,
                        size = 76.dp,
                        conversationType = ConversationType.GROUP,
                        showPresenceDot = false,
                    )
                    Text(conversation.title, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = conversation.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = campusColors.signalTeal.copy(alpha = 0.14f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = campusColors.signalTeal,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(R.string.group_e2ee_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = campusColors.signalTeal,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Group Invite QR Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = campusColors.raisedSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(stringResource(R.string.group_invite_qr_title), style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = stringResource(R.string.group_invite_qr_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (inviteUri.isNotBlank()) {
                            QrCodeCard(content = inviteUri, size = 190.dp)
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Group Invite", inviteUri))
                                    scope.launch {
                                        snackbarHostState.showSnackbar(context.getString(R.string.snackbar_copied))
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("copy_group_invite_button"),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.group_copy_invite))
                            }
                        }
                    }
                }
            }

            // Disappearing Messages row
            item {
                Surface(
                    onClick = { showTimerDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("group_disappearing_timer_row"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = campusColors.signalTeal)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.disappearing_title), style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = formatDisappearingLabel(conversation.disappearingTimerSeconds),
                                style = MaterialTheme.typography.bodySmall,
                                color = campusColors.signalTeal,
                            )
                        }
                    }
                }
            }

            // Members header + Add button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.group_members_header, members.size.coerceAtLeast(1)),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TextButton(
                        onClick = { showAddMemberDialog = true },
                        modifier = Modifier.testTag("group_add_member_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.group_add_member))
                    }
                }
            }

            items(members, key = { "${it.first}_${it.second}" }) { (name, code) ->
                val isAdminRow = code.equals("ADMIN", ignoreCase = true) || name.equals("You", ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CampusAvatar(name = name, colorIndex = Math.abs(name.hashCode()) % 8, size = 38.dp, showPresenceDot = false)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (isAdminRow) "Group Admin" else code,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = if (isAdminRow) campusColors.signalTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!isAdminRow) {
                            IconButton(
                                onClick = {
                                    onRemoveMemberAndRotate(code)
                                    scope.launch {
                                        snackbarHostState.showSnackbar(context.getString(R.string.group_key_rotated_toast))
                                    }
                                },
                                modifier = Modifier.testTag("remove_member_$code"),
                            ) {
                                Icon(
                                    Icons.Rounded.PersonRemove,
                                    contentDescription = stringResource(R.string.group_remove_rotate),
                                    tint = campusColors.coral,
                                )
                            }
                        }
                    }
                }
            }

            // Leave Group
            item {
                OutlinedButton(
                    onClick = { showLeaveDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = campusColors.coral),
                    border = BorderStroke(1.dp, campusColors.coral.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("leave_group_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.group_leave_button))
                }
            }
        }
    }

    if (showTimerDialog && conversation != null) {
        DisappearingTimerDialog(
            currentSeconds = conversation.disappearingTimerSeconds,
            onSelect = { secs ->
                showTimerDialog = false
                onSetDisappearingTimer(secs)
            },
            onDismiss = { showTimerDialog = false },
        )
    }

    if (showAddMemberDialog) {
        val eligible = allContacts.filter { c ->
            c.type == ConversationType.DIRECT.name &&
                !c.isBlocked &&
                members.none { it.second.equals(c.friendCode, ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { showAddMemberDialog = false },
            title = { Text(stringResource(R.string.group_add_member)) },
            text = {
                if (eligible.isEmpty()) {
                    Text("All your contacts are already in this group. Share the Group Invite QR above to invite new classmates!")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        eligible.take(6).forEach { c ->
                            Surface(
                                onClick = {
                                    onAddMember(c.title, c.friendCode)
                                    showAddMemberDialog = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = campusColors.raisedSurface,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CampusAvatar(name = c.title, colorIndex = c.avatarColorIndex, size = 32.dp, showPresenceDot = false)
                                    Column {
                                        Text(c.title, style = MaterialTheme.typography.titleSmall)
                                        Text(c.friendCode, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFontFamily)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddMemberDialog = false }) { Text(stringResource(R.string.close)) }
            },
        )
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text(stringResource(R.string.group_leave_confirm_title)) },
            text = { Text(stringResource(R.string.group_leave_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveDialog = false
                        onLeaveGroup()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = campusColors.coral),
                ) {
                    Text(stringResource(R.string.group_leave_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
fun CreatePollDialog(
    onDismiss: () -> Unit,
    onCreatePoll: (question: String, options: List<String>, allowMultiple: Boolean) -> Unit,
) {
    var question by rememberSaveable { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "", "") }
    var allowMultiple by rememberSaveable { mutableStateOf(false) }

    val validOptions = options.map { it.trim() }.filter { it.isNotBlank() }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Poll, contentDescription = null) },
        title = { Text(stringResource(R.string.poll_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { if (it.length <= 120) question = it },
                    label = { Text(stringResource(R.string.poll_question_label)) },
                    placeholder = { Text(stringResource(R.string.poll_question_hint)) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("poll_question_input"),
                )
                options.forEachIndexed { idx, value ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { if (it.length <= 60) options[idx] = it },
                        placeholder = { Text(stringResource(R.string.poll_option_hint, idx + 1)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("poll_option_input_$idx"),
                    )
                }
                if (options.size < 5) {
                    TextButton(onClick = { options.add("") }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.poll_add_option))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.poll_allow_multiple), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = allowMultiple, onCheckedChange = { allowMultiple = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreatePoll(question.trim(), validOptions, allowMultiple) },
                enabled = question.trim().length >= 2 && validOptions.size >= 2,
                modifier = Modifier.testTag("poll_submit_button"),
            ) {
                Text(stringResource(R.string.poll_send_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
fun PollBubbleContent(
    poll: PollStateJson,
    myVoterCode: String,
    textColor: Color,
    onVote: (Int) -> Unit,
) {
    val campusColors = LocalCampusColors.current
    val totalVotes = remember(poll) {
        poll.options.sumOf { it.voterCodes.size }.coerceAtLeast(1)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Poll,
                contentDescription = null,
                tint = campusColors.signalTeal,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = poll.question,
                style = MaterialTheme.typography.titleSmall,
                color = textColor,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = if (poll.allowMultiple) "Select one or more" else "Select one",
            style = MaterialTheme.typography.labelSmall,
            color = textColor.copy(alpha = 0.7f),
        )
        poll.options.forEachIndexed { idx, opt ->
            val votedByMe = opt.voterCodes.contains(myVoterCode)
            val fraction = opt.voterCodes.size.toFloat() / totalVotes.toFloat()
            Surface(
                onClick = { onVote(idx) },
                shape = RoundedCornerShape(12.dp),
                color = textColor.copy(alpha = if (votedByMe) 0.14f else 0.06f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("poll_option_row_$idx"),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (votedByMe) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (votedByMe) campusColors.signalTeal else textColor.copy(alpha = 0.65f),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = opt.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = opt.voterCodes.size.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = textColor.copy(alpha = 0.8f),
                        )
                    }
                    LinearProgressIndicator(
                        progress = { if (poll.options.sumOf { it.voterCodes.size } == 0) 0f else fraction },
                        color = campusColors.signalTeal,
                        trackColor = textColor.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp)),
                    )
                }
            }
        }
        val rawTotal = poll.options.sumOf { it.voterCodes.size }
        Text(
            text = stringResource(R.string.poll_votes_count, rawTotal),
            style = MaterialTheme.typography.labelSmall,
            color = textColor.copy(alpha = 0.72f),
        )
    }
}

@Composable
fun DisappearingTimerDialog(
    currentSeconds: Long,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val choices = listOf(
        0L to stringResource(R.string.disappearing_off),
        3600L to stringResource(R.string.disappearing_1h),
        86_400L to stringResource(R.string.disappearing_1d),
        604_800L to stringResource(R.string.disappearing_7d),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Timer, contentDescription = null) },
        title = { Text(stringResource(R.string.disappearing_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.disappearing_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                choices.forEach { (secs, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(secs) }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("timer_option_$secs"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RadioButton(selected = currentSeconds == secs, onClick = { onSelect(secs) })
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SosComposerDialog(
    onDismiss: () -> Unit,
    onSend: (category: String, message: String, manualLocation: String) -> Unit,
) {
    val campusColors = LocalCampusColors.current
    val categories = listOf("Medical", "Safety", "Fire", "Lost / Help", "Campus Alert")
    var selectedCategory by rememberSaveable { mutableStateOf(categories.first()) }
    var location by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var confirmed by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = campusColors.coral,
            )
        },
        title = { Text(stringResource(R.string.sos_dialog_title), color = campusColors.coral) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = campusColors.coral.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, campusColors.coral.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = stringResource(R.string.sos_disclaimer),
                        style = MaterialTheme.typography.labelMedium,
                        color = campusColors.coral,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(10.dp),
                    )
                }

                Text(stringResource(R.string.sos_category_label), style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                OutlinedTextField(
                    value = location,
                    onValueChange = { if (it.length <= 100) location = it },
                    label = { Text(stringResource(R.string.sos_location_label)) },
                    placeholder = { Text(stringResource(R.string.sos_location_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sos_location_input"),
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = { if (it.length <= 240) message = it },
                    label = { Text(stringResource(R.string.sos_message_label)) },
                    placeholder = { Text(stringResource(R.string.sos_message_hint)) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sos_message_input"),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { confirmed = !confirmed },
                ) {
                    Checkbox(
                        checked = confirmed,
                        onCheckedChange = { confirmed = it },
                        modifier = Modifier.testTag("sos_confirm_checkbox"),
                    )
                    Text(
                        text = stringResource(R.string.sos_confirm_checkbox),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSend(selectedCategory, message, location) },
                enabled = confirmed && message.trim().length >= 3,
                colors = ButtonDefaults.buttonColors(
                    containerColor = campusColors.coral,
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("sos_send_confirm_button"),
            ) {
                Text(stringResource(R.string.sos_send_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
fun ActiveSosTopBanner(
    alert: SosAlertEntity,
    onOpenUpdates: () -> Unit,
    onAcknowledge: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    Surface(
        onClick = onOpenUpdates,
        color = campusColors.coral,
        contentColor = Color.White,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_sos_top_banner"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sos_active_banner, alert.category, alert.senderName),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = alert.message,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
            }
            TextButton(
                onClick = onAcknowledge,
                colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
            ) {
                Text(stringResource(R.string.sos_acknowledge), fontWeight = FontWeight.Bold)
            }
        }
    }
}

fun formatDisappearingLabel(seconds: Long): String = when (seconds) {
    3600L -> "1 hour"
    86_400L -> "1 day"
    604_800L -> "7 days"
    else -> "Off"
}

@Composable
fun QrCodeCard(
    content: String,
    size: Dp = 200.dp,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(content) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(content) {
        bitmap = withContext(Dispatchers.Default) {
            QrCodeGenerator.generateQrBitmap(content, sizePx = 560)
        }
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        modifier = modifier.size(size),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = stringResource(R.string.cd_qr_code),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
