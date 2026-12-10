package com.example.ui.screens.notes

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.ConversationEntity
import com.example.data.db.StudyNoteEntity
import com.example.notes.PdfNotesManager
import com.example.ui.components.CampusAvatar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCampusColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    note: StudyNoteEntity?,
    fallbackFilePath: String,
    fallbackTitle: String,
    conversations: List<ConversationEntity>,
    onToggleBookmark: (noteId: String, pageIndex: Int) -> Unit,
    onShareToChat: (StudyNoteEntity, ConversationEntity) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val campusColors = LocalCampusColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val resolvedPath = note?.localPath?.takeIf { it.isNotBlank() } ?: fallbackFilePath
    val resolvedTitle = note?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle.ifBlank { "PDF Note" }

    var pageCount by remember(resolvedPath) { mutableIntStateOf(note?.pageCount ?: 0) }
    var currentPage by rememberSaveable(resolvedPath) { mutableIntStateOf(0) }
    var invertNightMode by rememberSaveable { mutableStateOf(false) }
    var renderedBitmap by remember(resolvedPath) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(resolvedPath) { mutableStateOf(true) }
    var loadError by remember(resolvedPath) { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }

    var zoomScale by remember(currentPage) { mutableFloatStateOf(1f) }
    var panOffset by remember(currentPage) { mutableStateOf(Offset.Zero) }

    val bookmarkedPages: Set<Int> = remember(note?.bookmarkedPagesCsv) {
        note?.bookmarkedPagesCsv
            .orEmpty()
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()
    }
    val isCurrentBookmarked = currentPage in bookmarkedPages

    LaunchedEffect(resolvedPath) {
        val count = PdfNotesManager.getPdfPageCount(resolvedPath)
        pageCount = count
        if (count == 0) {
            loadError = true
            isLoading = false
        }
    }

    LaunchedEffect(resolvedPath, currentPage, invertNightMode, pageCount) {
        if (pageCount <= 0) return@LaunchedEffect
        isLoading = true
        loadError = false
        val bmp = PdfNotesManager.renderPdfPage(
            filePath = resolvedPath,
            pageIndex = currentPage.coerceIn(0, pageCount - 1),
            targetWidthPx = 1280,
            invertNightMode = invertNightMode,
        )
        renderedBitmap = bmp
        loadError = bmp == null
        isLoading = false
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = if (invertNightMode) Color(0xFF0A0E17) else MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("pdf_viewer_back"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = resolvedTitle,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (pageCount > 0) {
                            Text(
                                text = stringResource(R.string.pdf_viewer_page_counter, currentPage + 1, pageCount),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = campusColors.signalTeal,
                            )
                        }
                    }
                },
                actions = {
                    if (note != null) {
                        IconButton(
                            onClick = { onToggleBookmark(note.id, currentPage) },
                            modifier = Modifier.testTag("pdf_bookmark_toggle"),
                        ) {
                            Icon(
                                imageVector = if (isCurrentBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = stringResource(R.string.pdf_viewer_bookmark_page),
                                tint = if (isCurrentBookmarked) campusColors.gold else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    IconButton(
                        onClick = { invertNightMode = !invertNightMode },
                        modifier = Modifier.testTag("pdf_night_mode_toggle"),
                    ) {
                        Icon(
                            imageVector = if (invertNightMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = stringResource(R.string.pdf_viewer_night_mode),
                            tint = if (invertNightMode) campusColors.signalTeal else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (note != null) {
                        IconButton(
                            onClick = { showShareSheet = true },
                            modifier = Modifier.testTag("pdf_share_chat"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.notes_action_send_chat),
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            PdfNotesManager.openDocumentExternally(context, resolvedPath, "application/pdf")
                        },
                        modifier = Modifier.testTag("pdf_open_external"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = stringResource(R.string.pdf_viewer_open_external),
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (pageCount > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        if (bookmarkedPages.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(bottom = 8.dp),
                            ) {
                                items(bookmarkedPages.sorted()) { pageIdx ->
                                    FilterChip(
                                        selected = currentPage == pageIdx,
                                        onClick = { currentPage = pageIdx.coerceIn(0, pageCount - 1) },
                                        label = {
                                            Text(
                                                text = "P.${pageIdx + 1}",
                                                fontFamily = JetBrainsMonoFontFamily,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Bookmark,
                                                contentDescription = null,
                                                tint = campusColors.gold,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            IconButton(
                                onClick = { if (currentPage > 0) currentPage-- },
                                enabled = currentPage > 0,
                                modifier = Modifier.testTag("pdf_prev_page"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.pdf_viewer_prev_page),
                                )
                            }

                            if (pageCount > 1) {
                                Slider(
                                    value = currentPage.toFloat(),
                                    onValueChange = { currentPage = it.toInt().coerceIn(0, pageCount - 1) },
                                    valueRange = 0f..(pageCount - 1).toFloat(),
                                    steps = (pageCount - 2).coerceAtLeast(0),
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.pdf_viewer_zoom_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            IconButton(
                                onClick = { if (currentPage < pageCount - 1) currentPage++ },
                                enabled = currentPage < pageCount - 1,
                                modifier = Modifier.testTag("pdf_next_page"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.pdf_viewer_next_page),
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(if (invertNightMode) Color(0xFF0A0E17) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .pointerInput(currentPage) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (zoomScale > 1.2f) {
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            } else {
                                zoomScale = 2.2f
                            }
                        },
                    )
                }
                .pointerInput(currentPage) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                        zoomScale = nextScale
                        panOffset = if (nextScale <= 1.02f) {
                            Offset.Zero
                        } else {
                            Offset(
                                x = (panOffset.x + pan.x).coerceIn(-600f, 600f),
                                y = (panOffset.y + pan.y).coerceIn(-900f, 900f),
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                isLoading -> {
                    CircularProgressIndicator(color = campusColors.signalTeal)
                }
                loadError || renderedBitmap == null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            tint = campusColors.coral,
                            modifier = Modifier.size(48.dp),
                        )
                        Text(
                            text = stringResource(R.string.pdf_viewer_error),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                else -> {
                    val bmp = renderedBitmap!!
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .padding(12.dp)
                            .graphicsLayer(
                                scaleX = zoomScale,
                                scaleY = zoomScale,
                                translationX = panOffset.x,
                                translationY = panOffset.y,
                            ),
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "$resolvedTitle page ${currentPage + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }

    if (showShareSheet && note != null) {
        ModalBottomSheet(onDismissRequest = { showShareSheet = false }) {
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
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.height(320.dp),
                ) {
                    items(conversations.filter { !it.isBlocked }, key = { it.id }) { convo ->
                        Surface(
                            onClick = {
                                showShareSheet = false
                                onShareToChat(note, convo)
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.notes_sent_toast, note.title, convo.title),
                                    )
                                }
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
                            }
                        }
                    }
                }
            }
        }
    }
}
