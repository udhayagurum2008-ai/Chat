package com.example.ui.screens.notes

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.ConversationEntity
import com.example.data.db.StudyNoteEntity
import com.example.notes.PdfNotesManager
import com.example.ui.components.CampusAvatar
import com.example.ui.components.TimeFormatter
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCampusColors
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesLibraryTab(
    notes: List<StudyNoteEntity>,
    conversations: List<ConversationEntity>,
    isSimulatorOrDemo: Boolean,
    onOpenPdfViewer: (StudyNoteEntity) -> Unit,
    onOpenPhotosToPdf: () -> Unit,
    onImportDocument: (Uri, subjectFolder: String) -> Unit,
    onSendNoteToChat: (StudyNoteEntity, ConversationEntity) -> Unit,
    onMoveSubject: (noteId: String, subject: String) -> Unit,
    onToggleStar: (noteId: String, currentlyStarred: Boolean) -> Unit,
    onDeleteNote: (noteId: String) -> Unit,
    onSimulateIncomingPdf: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val campusColors = LocalCampusColors.current

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedSubject by rememberSaveable { mutableStateOf("ALL") }
    var shareTargetNote by remember { mutableStateOf<StudyNoteEntity?>(null) }
    var moveTargetNote by remember { mutableStateOf<StudyNoteEntity?>(null) }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val targetSubject = if (selectedSubject == "ALL") "General" else selectedSubject
            onImportDocument(uri, targetSubject)
        }
    }

    val allSubjects = remember(notes) {
        val fromNotes = notes.map { it.subjectFolder }.filter { it.isNotBlank() }
        (PdfNotesManager.DEFAULT_SUBJECTS + fromNotes).distinct()
    }

    val countsBySubject = remember(notes) {
        notes.groupingBy { it.subjectFolder }.eachCount()
    }

    val filteredNotes = remember(notes, selectedSubject, searchQuery) {
        notes.filter { note ->
            val matchesSubject = selectedSubject == "ALL" || note.subjectFolder.equals(selectedSubject, ignoreCase = true)
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                note.title.contains(q, ignoreCase = true) ||
                note.fileName.contains(q, ignoreCase = true) ||
                note.subjectFolder.contains(q, ignoreCase = true) ||
                note.senderName.contains(q, ignoreCase = true)
            matchesSubject && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Hero Photos -> PDF + Import File actions
        item {
            Surface(
                onClick = onOpenPhotosToPdf,
                shape = RoundedCornerShape(20.dp),
                color = campusColors.indigoAccent.copy(alpha = if (campusColors.isDark) 0.22f else 0.12f),
                border = BorderStroke(1.dp, campusColors.indigoAccent.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notes_photos_to_pdf_card"),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = campusColors.indigoAccent,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = Color.White,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.notes_photos_to_pdf),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.notes_photos_to_pdf_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { openDocLauncher.launch(arrayOf("application/pdf", "*/*")) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("notes_import_file_button"),
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.notes_import_file), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (isSimulatorOrDemo) {
                    OutlinedButton(
                        onClick = onSimulateIncomingPdf,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("notes_sim_receive_pdf_button"),
                    ) {
                        Icon(
                            Icons.Rounded.Science,
                            contentDescription = stringResource(R.string.notes_sim_receive_pdf),
                            tint = campusColors.signalTeal,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sim PDF", maxLines = 1)
                    }
                }
            }
        }

        // Search box
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.notes_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close_search))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notes_search_input"),
            )
        }

        // Subject folders horizontal strip
        item {
            Text(
                text = stringResource(R.string.notes_folders_header),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedSubject == "ALL",
                        onClick = { selectedSubject = "ALL" },
                        label = { Text("${stringResource(R.string.notes_all_subjects)} (${notes.size})") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                    )
                }
                items(allSubjects) { subject ->
                    val count = countsBySubject[subject] ?: 0
                    FilterChip(
                        selected = selectedSubject == subject,
                        onClick = { selectedSubject = subject },
                        label = { Text(if (count > 0) "$subject ($count)" else subject) },
                    )
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.notes_recent_header),
                style = MaterialTheme.typography.titleMedium,
            )
        }

        if (filteredNotes.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = campusColors.raisedSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            tint = campusColors.coral,
                            modifier = Modifier.size(36.dp),
                        )
                        Text(
                            text = stringResource(R.string.notes_empty_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(R.string.notes_empty_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(filteredNotes, key = { it.id }) { note ->
                StudyNoteCard(
                    note = note,
                    onOpen = {
                        if (PdfNotesManager.isPdfFile(note.fileName, note.mimeType)) {
                            onOpenPdfViewer(note)
                        } else {
                            PdfNotesManager.openDocumentExternally(context, note.localPath, note.mimeType)
                        }
                    },
                    onShareToChat = { shareTargetNote = note },
                    onMoveSubject = { moveTargetNote = note },
                    onToggleStar = { onToggleStar(note.id, note.isStarred) },
                    onDelete = { onDeleteNote(note.id) },
                )
            }
        }
    }

    // Send Note to Chat sheet
    val pendingShare = shareTargetNote
    if (pendingShare != null) {
        ModalBottomSheet(onDismissRequest = { shareTargetNote = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.notes_send_to_chat_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "${pendingShare.title} • ${PdfNotesManager.formatFileSize(pendingShare.sizeBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.height(300.dp),
                ) {
                    items(conversations.filter { !it.isBlocked }, key = { it.id }) { convo ->
                        Surface(
                            onClick = {
                                shareTargetNote = null
                                onSendNoteToChat(pendingShare, convo)
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CampusAvatar(name = convo.title, colorIndex = convo.avatarColorIndex, size = 40.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(convo.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = convo.friendCode,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = campusColors.signalTeal)
                            }
                        }
                    }
                }
            }
        }
    }

    // Move Subject dialog
    val pendingMove = moveTargetNote
    if (pendingMove != null) {
        var customSubject by remember(pendingMove.id) { mutableStateOf(pendingMove.subjectFolder) }
        AlertDialog(
            onDismissRequest = { moveTargetNote = null },
            title = { Text(stringResource(R.string.notes_move_subject_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(PdfNotesManager.DEFAULT_SUBJECTS) { subj ->
                            FilterChip(
                                selected = customSubject.equals(subj, ignoreCase = true),
                                onClick = { customSubject = subj },
                                label = { Text(subj) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customSubject,
                        onValueChange = { customSubject = it },
                        placeholder = { Text(stringResource(R.string.notes_custom_subject_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onMoveSubject(pendingMove.id, customSubject)
                        moveTargetNote = null
                    },
                ) {
                    Text(stringResource(R.string.msg_edit_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { moveTargetNote = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun StudyNoteCard(
    note: StudyNoteEntity,
    onOpen: () -> Unit,
    onShareToChat: () -> Unit,
    onMoveSubject: () -> Unit,
    onToggleStar: () -> Unit,
    onDelete: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    var showMenu by remember { mutableStateOf(false) }
    val isPdf = PdfNotesManager.isPdfFile(note.fileName, note.mimeType)
    val thumbFile = note.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
    val bookmarkCount = remember(note.bookmarkedPagesCsv) {
        note.bookmarkedPagesCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.size
    }

    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("study_note_card_${note.id}"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Page-1 Thumbnail or File Icon
            Box(
                modifier = Modifier
                    .size(width = 56.dp, height = 72.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (thumbFile != null) Color.White else campusColors.coral.copy(alpha = 0.16f),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbFile != null) {
                    AsyncImage(
                        model = thumbFile,
                        contentDescription = note.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = if (isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                        contentDescription = null,
                        tint = if (isPdf) campusColors.coral else campusColors.indigoAccent,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = campusColors.signalTeal.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = note.subjectFolder,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = campusColors.signalTeal,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (bookmarkCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = campusColors.gold,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = stringResource(R.string.notes_bookmarks_count, bookmarkCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = campusColors.gold,
                            )
                        }
                    }
                }
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val pagesPart = if (isPdf) "${note.pageCount}p • " else ""
                Text(
                    text = "$pagesPart${PdfNotesManager.formatFileSize(note.sizeBytes)} • ${note.senderName} • ${TimeFormatter.formatListTime(note.createdAtMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                IconButton(onClick = onToggleStar, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (note.isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = stringResource(R.string.msg_action_star),
                        tint = if (note.isStarred) campusColors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box {
                    IconButton(onClick = { showMenu = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_options),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.notes_action_open)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onOpen()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.notes_action_send_chat)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onShareToChat()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.notes_action_move_subject)) },
                            leadingIcon = { Icon(Icons.Rounded.DriveFileMove, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onMoveSubject()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.notes_action_delete)) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = campusColors.coral) },
                            onClick = {
                                showMenu = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}
