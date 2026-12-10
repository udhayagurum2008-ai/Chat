package com.example.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.data.db.ConversationEntity
import com.example.ui.components.CampusMeshLogoMark
import com.example.ui.components.DemoModeBanner
import com.example.ui.components.MeshStatusPill
import com.example.ui.screens.chats.ChatDetailScreen
import com.example.ui.screens.chats.ChatListTab
import com.example.ui.screens.chats.NewChatBottomSheet
import com.example.ui.screens.nearby.NearbyRadarTab
import com.example.ui.screens.nearby.SimulatorControlSheet
import com.example.media.PhotoAndQrHelper
import com.example.ui.screens.chats.MessageRequestsScreen
import com.example.ui.screens.chats.StarredMessagesScreen
import com.example.ui.screens.groups.ActiveSosTopBanner
import com.example.ui.screens.groups.CreateGroupBottomSheet
import com.example.ui.screens.groups.GroupInfoScreen
import com.example.ui.screens.notes.NotesLibraryTab
import com.example.ui.screens.notes.PdfViewerScreen
import com.example.ui.screens.notes.PhotosToPdfScreen
import com.example.ui.screens.onboarding.OnboardingScreen
import com.example.ui.screens.onboarding.SafetyRulesScreen
import com.example.ui.screens.profile.BackupRestoreScreen
import com.example.ui.screens.profile.ProfileQrScreen
import com.example.ui.screens.profile.SettingsScreen
import com.example.ui.screens.profile.VerifySecurityCodeScreen
import com.example.ui.screens.setup.SetupFlowScreen
import com.example.ui.screens.splash.AnimatedMeshSplashScreen
import com.example.ui.screens.updates.UpdatesTab
import com.example.ui.theme.LocalCampusColors
import com.example.ui.viewmodel.CampusMeshViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// Type-safe Navigation Compose routes
@Serializable
data object SplashRoute

@Serializable
data object OnboardingRoute

@Serializable
data object SafetyRoute

@Serializable
data object SetupRoute

@Serializable
data object HomeRoute

@Serializable
data class ChatRoute(val conversationId: String)

@Serializable
data object ProfileRoute

@Serializable
data object SettingsRoute

@Serializable
data object BackupRestoreRoute

@Serializable
data object StarredRoute

@Serializable
data object MessageRequestsRoute

@Serializable
data class VerifySecurityRoute(val conversationId: String)

@Serializable
data class PdfViewerRoute(
    val noteId: String = "",
    val filePath: String = "",
    val title: String = "",
)

@Serializable
data class PhotosToPdfRoute(val preselectedConversationId: String? = null)

@Serializable
data class GroupInfoRoute(val conversationId: String)

private enum class HomeTab(val labelRes: Int, val icon: ImageVector) {
    CHATS(R.string.tab_chats, Icons.Rounded.Chat),
    UPDATES(R.string.tab_updates, Icons.Rounded.Campaign),
    NOTES(R.string.tab_notes, Icons.Rounded.Description),
    NEARBY(R.string.tab_nearby, Icons.Rounded.Radar),
}

@Composable
fun CampusMeshApp(
    viewModel: CampusMeshViewModel,
) {
    val navController = rememberNavController()
    val context = LocalContext.current

    val userPrefs by viewModel.userPrefs.collectAsStateWithLifecycle()
    val prefsLoaded by viewModel.prefsLoaded.collectAsStateWithLifecycle()
    val identityKeys by viewModel.identityKeys.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val studyNotes by viewModel.studyNotes.collectAsStateWithLifecycle()
    val statusUpdates by viewModel.statusUpdates.collectAsStateWithLifecycle()
    val sosAlerts by viewModel.sosAlerts.collectAsStateWithLifecycle()
    val starredMessages by viewModel.starredMessages.collectAsStateWithLifecycle()
    val typingIds by viewModel.typingConversationIds.collectAsStateWithLifecycle()
    val pendingOpenChatId by viewModel.pendingOpenConversationId.collectAsStateWithLifecycle()
    val simulatorState by viewModel.simulatorState.collectAsStateWithLifecycle()
    val meshSnapshot by viewModel.meshSnapshot.collectAsStateWithLifecycle()
    val hardwareHealth by viewModel.hardwareHealth.collectAsStateWithLifecycle()
    val receivedBackupPath by viewModel.receivedBackupFilePath.collectAsStateWithLifecycle()
    val receivedBackupSender by viewModel.receivedBackupSenderName.collectAsStateWithLifecycle()

    val nearbyPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshHardwareHealth(context)
    }

    val notificationPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) {}

    LaunchedEffect(userPrefs.onboardingCompleted, userPrefs.liveMeshEnabled) {
        viewModel.refreshHardwareHealth(context)
    }

    LaunchedEffect(pendingOpenChatId, userPrefs.onboardingCompleted) {
        val targetId = pendingOpenChatId
        if (!targetId.isNullOrBlank() && userPrefs.onboardingCompleted) {
            viewModel.consumePendingOpenConversation()
            when (targetId) {
                "backup_restore" -> navController.navigate(BackupRestoreRoute)
                "sos_updates" -> navController.navigate(HomeRoute)
                else -> navController.navigate(ChatRoute(targetId))
            }
        }
    }

    fun launchQrScanToAddContact(onError: (String) -> Unit = {}) {
        PhotoAndQrHelper.launchGoogleQrScanner(
            context = context,
            onScanned = { raw ->
                viewModel.addOrOpenContactByFriendCode(raw) { chatId ->
                    navController.navigate(ChatRoute(chatId))
                }
            },
            onUnavailableOrError = {
                onError(context.getString(R.string.scan_qr_unavailable))
            },
        )
    }

    NavHost(
        navController = navController,
        startDestination = SplashRoute,
    ) {
        composable<SplashRoute> {
            AnimatedMeshSplashScreen(
                onFinished = {
                    val target: Any = when {
                        !prefsLoaded -> OnboardingRoute
                        userPrefs.onboardingCompleted -> HomeRoute
                        userPrefs.safetyAccepted -> SetupRoute
                        else -> OnboardingRoute
                    }
                    navController.navigate(target) {
                        popUpTo<SplashRoute> { inclusive = true }
                    }
                },
            )
        }

        composable<OnboardingRoute> {
            OnboardingScreen(
                onContinueToSafety = {
                    navController.navigate(SafetyRoute) {
                        popUpTo<OnboardingRoute> { inclusive = true }
                    }
                },
            )
        }

        composable<SafetyRoute> {
            SafetyRulesScreen(
                onAccept = {
                    viewModel.markSafetyAccepted()
                    navController.navigate(SetupRoute) {
                        popUpTo<SafetyRoute> { inclusive = true }
                    }
                },
            )
        }

        composable<SetupRoute> {
            SetupFlowScreen(
                initialName = userPrefs.displayName,
                initialAbout = userPrefs.aboutText,
                initialColorIndex = userPrefs.avatarColorIndex,
                initialPhotoPath = userPrefs.photoPath,
                previewFriendCode = viewModel::previewFriendCode,
                simulatorState = simulatorState,
                onPickPhotoCopy = viewModel::copyPhotoToInternalStorage,
                onSaveIdentity = { name, about, colorIdx, photo, done ->
                    viewModel.saveProfile(name, about, colorIdx, photo, done)
                },
                onFinishSetup = {
                    viewModel.completeSetup(context)
                    navController.navigate(HomeRoute) {
                        popUpTo<SetupRoute> { inclusive = true }
                    }
                },
            )
        }

        composable<HomeRoute> {
            HomeShellScreen(
                conversations = conversations,
                typingConversationIds = typingIds,
                studyNotes = studyNotes,
                statusUpdates = statusUpdates,
                sosAlerts = sosAlerts,
                simulatorState = simulatorState,
                meshSnapshot = meshSnapshot,
                hardwareHealth = hardwareHealth,
                demoModeEnabled = userPrefs.demoModeEnabled,
                buildChannelInviteUri = viewModel::buildChannelInviteUri,
                onRequestNearbyPermissions = {
                    nearbyPermLauncher.launch(
                        com.example.mesh.android.HardwareHealthChecker.requiredNearbyPermissions().toTypedArray(),
                    )
                },
                onFixBluetooth = { com.example.mesh.android.HardwareHealthChecker.openBluetoothSettings(context) },
                onFixWifi = { com.example.mesh.android.HardwareHealthChecker.openWifiSettings(context) },
                onFixPlayServices = { com.example.mesh.android.HardwareHealthChecker.openPlayServicesFix(context) },
                onOpenChat = { id ->
                    viewModel.markConversationRead(id)
                    navController.navigate(ChatRoute(id))
                },
                onOpenMessageRequests = { navController.navigate(MessageRequestsRoute) },
                onOpenStarred = { navController.navigate(StarredRoute) },
                onOpenProfile = { navController.navigate(ProfileRoute) },
                onOpenSettings = { navController.navigate(SettingsRoute) },
                onLeaveDemo = { viewModel.leaveDemoMode() },
                onTogglePin = { convo -> viewModel.setPinned(convo.id, !convo.isPinned) },
                onToggleArchive = { convo -> viewModel.setArchived(convo.id, !convo.isArchived) },
                onToggleMute = { convo -> viewModel.setMuted(convo.id, !convo.isMuted) },
                onAddByFriendCode = { code ->
                    viewModel.addOrOpenContactByFriendCode(code) { chatId ->
                        navController.navigate(ChatRoute(chatId))
                    }
                },
                onScanQr = { onError -> launchQrScanToAddContact(onError) },
                onOpenLivePeer = { peer ->
                    viewModel.openChatWithLivePeer(peer) { chatId ->
                        navController.navigate(ChatRoute(chatId))
                    }
                },
                onOpenSimulatedPeer = { node ->
                    viewModel.openChatWithSimulatedNode(node) { chatId ->
                        navController.navigate(ChatRoute(chatId))
                    }
                },
                onToggleSimRunning = { viewModel.meshSimulator.toggleRunning() },
                onChangeSimNodes = { viewModel.meshSimulator.setNodeCount(it) },
                onChangeSimSpeed = { viewModel.meshSimulator.setSpeedMultiplier(it) },
                onInjectWave = { viewModel.meshSimulator.triggerPacketWave("WAVE") },
                onSimulateIncoming = { viewModel.simulateIncomingMessageToTopChat() },
                onSimulateMessageRequest = { viewModel.simulateIncomingMessageRequest() },
                onOpenPdfNote = { note ->
                    navController.navigate(
                        PdfViewerRoute(noteId = note.id, filePath = note.localPath, title = note.title),
                    )
                },
                onOpenPhotosToPdf = { navController.navigate(PhotosToPdfRoute()) },
                onImportDocument = { uri, subject, onDone ->
                    viewModel.importDocumentToLibrary(context, uri, subject) { saved ->
                        onDone(saved != null)
                    }
                },
                onSendNoteToChat = { note, convo ->
                    viewModel.sendExistingNoteToChat(note, convo)
                },
                onMoveNoteSubject = viewModel::updateNoteSubject,
                onToggleNoteStar = viewModel::toggleNoteStarred,
                onDeleteNote = viewModel::deleteStudyNote,
                onSimulateIncomingPdf = {
                    viewModel.simulateIncomingPdfNote(context)
                },
                onCreateGroup = { title, desc, colorIdx, members ->
                    viewModel.createGroup(title, desc, colorIdx, members) { groupId ->
                        navController.navigate(ChatRoute(groupId))
                    }
                },
                onCreateChannel = { title, desc, colorIdx ->
                    viewModel.createChannel(title, desc, colorIdx) { chanId ->
                        navController.navigate(ChatRoute(chanId))
                    }
                },
                onToggleFollowChannel = viewModel::toggleFollowChannel,
                onPostStatus = { text, colorIdx, photoUri ->
                    viewModel.postStatusUpdate(context, text, colorIdx, photoUri)
                },
                onMarkStatusViewed = viewModel::markStatusViewed,
                onSendSos = viewModel::sendSosAlert,
                onAcknowledgeSos = viewModel::acknowledgeSosAlert,
                onSimulateIncomingSos = viewModel::simulateIncomingSos,
            )
        }

        composable<ChatRoute> { entry ->
            val route = entry.toRoute<ChatRoute>()
            val conversation by viewModel.observeConversation(route.conversationId)
                .collectAsStateWithLifecycle(initialValue = null)
            val messages by viewModel.observeMessages(route.conversationId)
                .collectAsStateWithLifecycle(initialValue = emptyList())

            ChatDetailScreen(
                conversation = conversation,
                allConversations = conversations,
                messages = messages,
                isPeerTyping = route.conversationId in typingIds,
                myDisplayName = userPrefs.displayName.ifBlank { "Student" },
                myFriendCode = userPrefs.friendCode.ifBlank { "MESH-0000" },
                wallpaper = userPrefs.chatWallpaper,
                voiceNoteManager = viewModel.voiceNoteManager,
                onActiveChanged = { active ->
                    viewModel.setActiveConversation(if (active) route.conversationId else null)
                },
                onBack = { navController.popBackStack() },
                onSendMessage = { body, kind, replySender, replyPreview ->
                    viewModel.sendMessage(
                        conversationId = route.conversationId,
                        conversation = conversation,
                        body = body,
                        kind = kind,
                        replyToSender = replySender,
                        replyToPreview = replyPreview,
                    )
                },
                onSendVoiceNote = { recorded, replySender, replyPreview ->
                    viewModel.sendVoiceNote(
                        conversationId = route.conversationId,
                        conversation = conversation,
                        recorded = recorded,
                        replyToSender = replySender,
                        replyToPreview = replyPreview,
                    )
                },
                onSendPhoto = { uri, caption, isViewOnce, replySender, replyPreview ->
                    viewModel.sendPhotoMessage(
                        context = context,
                        conversationId = route.conversationId,
                        conversation = conversation,
                        sourceUri = uri,
                        caption = caption,
                        isViewOnce = isViewOnce,
                        replyToSender = replySender,
                        replyToPreview = replyPreview,
                    )
                },
                onSendDocument = { uri ->
                    conversation?.let { convo ->
                        viewModel.sendDocumentToChat(context, convo, uri)
                    }
                },
                onOpenPhotosToPdf = {
                    navController.navigate(PhotosToPdfRoute(preselectedConversationId = route.conversationId))
                },
                onOpenPdfFile = { filePath, title ->
                    val matchingNote = studyNotes.firstOrNull { it.localPath == filePath }
                    navController.navigate(
                        PdfViewerRoute(
                            noteId = matchingNote?.id.orEmpty(),
                            filePath = filePath,
                            title = title,
                        ),
                    )
                },
                onPauseTransfer = viewModel::pauseDocumentTransfer,
                onResumeTransfer = { msg -> viewModel.resumeDocumentTransfer(conversation, msg) },
                onTypingChanged = { isTyping ->
                    viewModel.onUserTypingChanged(conversation, isTyping)
                },
                onSimulateReply = {
                    viewModel.simulateIncomingReply(
                        conversationId = route.conversationId,
                        peerName = conversation?.title ?: "Peer",
                    )
                },
                onSaveDraft = { draft -> viewModel.saveDraft(route.conversationId, draft) },
                onSetReaction = { msgId, emoji -> viewModel.setReaction(conversation, msgId, emoji) },
                onToggleStar = viewModel::toggleStar,
                onEditMessage = { msg, newBody -> viewModel.editMessage(conversation, msg, newBody) },
                onDeleteForEveryone = { msg -> viewModel.deleteMessageForEveryone(conversation, msg) },
                onDeleteMessage = viewModel::deleteMessageForMe,
                onForwardMessage = { msg, targetConvo -> viewModel.forwardMessage(msg, targetConvo) },
                onConsumeViewOnce = viewModel::consumeViewOncePhoto,
                onAcceptRequest = { viewModel.acceptMessageRequest(route.conversationId) },
                onBlockPeer = {
                    conversation?.let { convo ->
                        viewModel.blockConversation(convo) { navController.popBackStack() }
                    }
                },
                onOpenVerifySecurity = {
                    navController.navigate(VerifySecurityRoute(route.conversationId))
                },
                onOpenSettings = { navController.navigate(SettingsRoute) },
                onToggleMute = {
                    conversation?.let { viewModel.setMuted(it.id, !it.isMuted) }
                },
                onOpenGroupInfo = {
                    navController.navigate(GroupInfoRoute(route.conversationId))
                },
                onSendPoll = { q, opts, multi ->
                    conversation?.let { viewModel.sendPoll(it, q, opts, multi) }
                },
                onVotePoll = { msg, optIdx ->
                    conversation?.let { viewModel.voteOnPoll(it, msg, optIdx) }
                },
                onSetDisappearingTimer = { secs ->
                    viewModel.setDisappearingTimer(route.conversationId, secs)
                },
                onToggleFollowChannel = {
                    conversation?.let { viewModel.toggleFollowChannel(it.id, it.isFollowingChannel) }
                },
            )
        }

        composable<GroupInfoRoute> { entry ->
            val route = entry.toRoute<GroupInfoRoute>()
            val group by viewModel.observeConversation(route.conversationId)
                .collectAsStateWithLifecycle(initialValue = null)
            val inviteUri = remember(group?.id, group?.groupKeyBase64, group?.title) {
                group?.let { viewModel.buildGroupInviteUri(it) }.orEmpty()
            }
            GroupInfoScreen(
                conversation = group,
                allContacts = conversations,
                inviteUri = inviteUri,
                onAddMember = { name, code -> viewModel.addGroupMember(route.conversationId, name, code) },
                onRemoveMemberAndRotate = { code -> viewModel.removeGroupMemberAndRotateKey(route.conversationId, code) },
                onSetDisappearingTimer = { secs -> viewModel.setDisappearingTimer(route.conversationId, secs) },
                onLeaveGroup = {
                    viewModel.leaveGroup(route.conversationId) {
                        navController.navigate(HomeRoute) {
                            popUpTo<HomeRoute> { inclusive = false }
                        }
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable<StarredRoute> {
            StarredMessagesScreen(
                starredMessages = starredMessages,
                conversations = conversations,
                onOpenConversation = { id -> navController.navigate(ChatRoute(id)) },
                onUnstar = { msgId -> viewModel.toggleStar(msgId, currentlyStarred = true) },
                onBack = { navController.popBackStack() },
            )
        }

        composable<MessageRequestsRoute> {
            val requests = remember(conversations) {
                conversations.filter { it.isMessageRequest && !it.isBlocked }
            }
            MessageRequestsScreen(
                requests = requests,
                onOpenRequest = { id -> navController.navigate(ChatRoute(id)) },
                onAccept = viewModel::acceptMessageRequest,
                onBlock = { convo -> viewModel.blockConversation(convo) },
                onBack = { navController.popBackStack() },
            )
        }

        composable<ProfileRoute> {
            ProfileQrScreen(
                prefs = userPrefs,
                identityKeys = identityKeys,
                qrUri = viewModel.buildMyQrUri(),
                onPickPhotoCopy = viewModel::copyPhotoToInternalStorage,
                onSaveProfile = viewModel::saveProfile,
                onScanFriendQr = { launchQrScanToAddContact() },
                onBack = { navController.popBackStack() },
            )
        }

        composable<SettingsRoute> {
            SettingsScreen(
                prefs = userPrefs,
                meshSnapshot = meshSnapshot,
                isKeystoreBacked = identityKeys?.isKeystoreBacked ?: true,
                hasReceivedNearbyBackup = !receivedBackupPath.isNullOrBlank(),
                onSetLiveMesh = { enabled -> viewModel.setLiveMeshEnabled(context, enabled) },
                onSetRelayPolicy = viewModel::setRelayPolicy,
                onSetRelayCapMb = viewModel::setRelayStorageCapMb,
                onSetMaxLinks = viewModel::setMaxActiveLinks,
                onSetResumeOnBoot = viewModel::setResumeOnBoot,
                onSetReadReceipts = viewModel::setSendReadReceipts,
                onOpenStarred = { navController.navigate(StarredRoute) },
                onOpenBackupRestore = { navController.navigate(BackupRestoreRoute) },
                onCompactStorage = viewModel::compactRelayAndPruneExpired,
                onRequestNotificationPermission = {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        notificationPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onSetTheme = viewModel::setThemeMode,
                onSetTextSize = viewModel::setChatTextSize,
                onSetWallpaper = viewModel::setChatWallpaper,
                onSetReduceMotion = viewModel::setReduceMotion,
                onLeaveDemo = viewModel::leaveDemoMode,
                onRestoreDemo = viewModel::restoreDemoData,
                onDeleteEverything = {
                    viewModel.deleteEverything(context) {
                        navController.navigate(OnboardingRoute) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable<BackupRestoreRoute> {
            BackupRestoreScreen(
                friendCode = userPrefs.friendCode,
                suggestedFileName = viewModel.suggestedBackupFileName(),
                connectedPeers = meshSnapshot.connectedPeers,
                receivedBackupPath = receivedBackupPath,
                receivedBackupSender = receivedBackupSender,
                onExportToUri = { uri, pass, onResult ->
                    viewModel.exportBackupToUri(context, uri, pass, onResult)
                },
                onSendToNearbyPeer = { peer, pass, onResult ->
                    viewModel.sendBackupToNearbyPeer(context, peer, pass, onResult)
                },
                onRestoreFromUri = { uri, pass, onResult ->
                    viewModel.restoreBackupFromUri(context, uri, pass, onResult)
                },
                onRestoreReceivedNearby = { pass, onResult ->
                    viewModel.restoreReceivedNearbyBackup(context, pass, onResult)
                },
                onDismissReceivedBackup = viewModel::dismissReceivedBackup,
                onBack = { navController.popBackStack() },
            )
        }

        composable<VerifySecurityRoute> { entry ->
            val route = entry.toRoute<VerifySecurityRoute>()
            val conversation by viewModel.observeConversation(route.conversationId)
                .collectAsStateWithLifecycle(initialValue = null)
            val blocks = remember(conversation?.peerPubKeyBase64, identityKeys?.ed25519PublicBase64) {
                viewModel.computeSafetyBlocks(conversation?.peerPubKeyBase64 ?: "PEER")
            }

            VerifySecurityCodeScreen(
                peerName = conversation?.title ?: "Peer",
                isVerified = conversation?.isVerified ?: false,
                safetyBlocks = blocks,
                onToggleVerified = { verified ->
                    viewModel.setVerified(route.conversationId, verified)
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable<PdfViewerRoute> { entry ->
            val route = entry.toRoute<PdfViewerRoute>()
            val matchedNote = remember(studyNotes, route.noteId, route.filePath) {
                studyNotes.firstOrNull {
                    (route.noteId.isNotBlank() && it.id == route.noteId) ||
                        (route.filePath.isNotBlank() && it.localPath == route.filePath)
                }
            }
            PdfViewerScreen(
                note = matchedNote,
                fallbackFilePath = route.filePath,
                fallbackTitle = route.title,
                conversations = conversations,
                onToggleBookmark = viewModel::toggleNotePageBookmark,
                onShareToChat = { note, convo -> viewModel.sendExistingNoteToChat(note, convo) },
                onBack = { navController.popBackStack() },
            )
        }

        composable<PhotosToPdfRoute> { entry ->
            val route = entry.toRoute<PhotosToPdfRoute>()
            PhotosToPdfScreen(
                conversations = conversations,
                preselectedConversationId = route.preselectedConversationId,
                onCreatePdf = { pages, title, subject, enhance, sendToConvo, onDone ->
                    viewModel.createPdfFromPhotos(
                        context = context,
                        pages = pages,
                        title = title,
                        subjectFolder = subject,
                        enhanceWhiteboard = enhance,
                        sendToConversation = sendToConvo,
                        onDone = { saved -> onDone(saved?.id) },
                    )
                },
                onOpenCreatedPdf = { createdId ->
                    navController.popBackStack()
                    navController.navigate(PdfViewerRoute(noteId = createdId))
                },
                onBack = { navController.popBackStack() },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeShellScreen(
    conversations: List<ConversationEntity>,
    typingConversationIds: Set<String>,
    studyNotes: List<com.example.data.db.StudyNoteEntity>,
    statusUpdates: List<com.example.data.db.StatusUpdateEntity>,
    sosAlerts: List<com.example.data.db.SosAlertEntity>,
    simulatorState: com.example.simulator.SimulatorState,
    meshSnapshot: com.example.mesh.MeshEngineSnapshot,
    hardwareHealth: com.example.mesh.android.HardwareHealthStatus,
    demoModeEnabled: Boolean,
    buildChannelInviteUri: (ConversationEntity) -> String,
    onRequestNearbyPermissions: () -> Unit,
    onFixBluetooth: () -> Unit,
    onFixWifi: () -> Unit,
    onFixPlayServices: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenMessageRequests: () -> Unit,
    onOpenStarred: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onLeaveDemo: () -> Unit,
    onTogglePin: (ConversationEntity) -> Unit,
    onToggleArchive: (ConversationEntity) -> Unit,
    onToggleMute: (ConversationEntity) -> Unit,
    onAddByFriendCode: (String) -> Unit,
    onScanQr: ((String) -> Unit) -> Unit,
    onOpenLivePeer: (com.example.mesh.ConnectedPeer) -> Unit,
    onOpenSimulatedPeer: (com.example.simulator.VirtualNode) -> Unit,
    onToggleSimRunning: () -> Unit,
    onChangeSimNodes: (Int) -> Unit,
    onChangeSimSpeed: (Float) -> Unit,
    onInjectWave: () -> Unit,
    onSimulateIncoming: () -> Unit,
    onSimulateMessageRequest: () -> Unit,
    onOpenPdfNote: (com.example.data.db.StudyNoteEntity) -> Unit,
    onOpenPhotosToPdf: () -> Unit,
    onImportDocument: (android.net.Uri, String, (Boolean) -> Unit) -> Unit,
    onSendNoteToChat: (com.example.data.db.StudyNoteEntity, ConversationEntity) -> Unit,
    onMoveNoteSubject: (String, String) -> Unit,
    onToggleNoteStar: (String, Boolean) -> Unit,
    onDeleteNote: (String) -> Unit,
    onSimulateIncomingPdf: () -> Unit,
    onCreateGroup: (title: String, desc: String, colorIdx: Int, members: List<Pair<String, String>>) -> Unit,
    onCreateChannel: (title: String, desc: String, colorIdx: Int) -> Unit,
    onToggleFollowChannel: (String, Boolean) -> Unit,
    onPostStatus: (text: String, bgColorIdx: Int, photoUri: android.net.Uri?) -> Unit,
    onMarkStatusViewed: (String) -> Unit,
    onSendSos: (category: String, message: String, manualLocation: String) -> Unit,
    onAcknowledgeSos: (String) -> Unit,
    onSimulateIncomingSos: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val campusColors = LocalCampusColors.current

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedTab = HomeTab.entries[selectedTabIndex]

    var searchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showNewChatSheet by remember { mutableStateOf(false) }
    var showCreateGroupSheet by remember { mutableStateOf(false) }
    var showSimulatorSheet by remember { mutableStateOf(false) }

    val unreadChatsCount = remember(conversations) {
        conversations.count { !it.isArchived && it.unreadCount > 0 }
    }
    val activeIncomingSos = remember(sosAlerts) {
        sosAlerts.firstOrNull { !it.isMine && !it.isAcknowledged }
    }
    val unackedSosCount = remember(sosAlerts) {
        sosAlerts.count { !it.isMine && !it.isAcknowledged }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    Spacer(modifier = Modifier.size(12.dp))
                    CampusMeshLogoMark(modifier = Modifier.size(34.dp))
                    Spacer(modifier = Modifier.size(20.dp))
                    HomeTab.entries.forEachIndexed { idx, tab ->
                        NavigationRailItem(
                            selected = selectedTabIndex == idx,
                            onClick = { selectedTabIndex = idx },
                            icon = {
                                TabIconWithBadge(
                                    icon = tab.icon,
                                    badgeCount = when (tab) {
                                        HomeTab.CHATS -> unreadChatsCount
                                        HomeTab.UPDATES -> unackedSosCount
                                        else -> 0
                                    },
                                )
                            },
                            label = { Text(stringResource(tab.labelRes)) },
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Column {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                            ),
                            title = {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (!useRail) {
                                            CampusMeshLogoMark(
                                                modifier = Modifier.size(24.dp),
                                                nodeColor = campusColors.signalTeal,
                                                glowEnabled = false,
                                            )
                                        }
                                        Text(
                                            text = if (selectedTab == HomeTab.CHATS) {
                                                stringResource(R.string.app_name)
                                            } else {
                                                stringResource(selectedTab.labelRes)
                                            },
                                            style = MaterialTheme.typography.titleLarge,
                                        )
                                    }
                                    val preferLivePill = meshSnapshot.isRunning &&
                                        (meshSnapshot.directNearbyCount > 0 || !simulatorState.isRunning)
                                    MeshStatusPill(
                                        directNearby = if (preferLivePill) meshSnapshot.directNearbyCount else simulatorState.directNearbyCount,
                                        reachableEstimate = if (preferLivePill) meshSnapshot.reachableEstimate else simulatorState.reachableEstimate,
                                        isRunning = if (preferLivePill) meshSnapshot.isRunning else simulatorState.isRunning,
                                        isLiveRadio = preferLivePill,
                                        onClick = { selectedTabIndex = HomeTab.NEARBY.ordinal },
                                    )
                                }
                            },
                            actions = {
                                if (selectedTab == HomeTab.CHATS) {
                                    IconButton(
                                        onClick = { searchActive = !searchActive },
                                        modifier = Modifier.testTag("top_search_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = stringResource(R.string.cd_search),
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onOpenProfile,
                                    modifier = Modifier.testTag("top_qr_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCode2,
                                        contentDescription = stringResource(R.string.cd_profile_qr),
                                        tint = campusColors.signalTeal,
                                    )
                                }
                                Box {
                                    IconButton(
                                        onClick = { showOverflowMenu = true },
                                        modifier = Modifier.testTag("top_more_menu"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = stringResource(R.string.cd_more_options),
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.profile_title)) },
                                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                onOpenProfile()
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.starred_title)) },
                                            leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                onOpenStarred()
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.simulator_title)) },
                                            leadingIcon = { Icon(Icons.Rounded.Science, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showSimulatorSheet = true
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.settings_title)) },
                                            leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                onOpenSettings()
                                            },
                                        )
                                    }
                                }
                            },
                        )
                        if (activeIncomingSos != null) {
                            ActiveSosTopBanner(
                                alert = activeIncomingSos,
                                onOpenUpdates = { selectedTabIndex = HomeTab.UPDATES.ordinal },
                                onAcknowledge = { onAcknowledgeSos(activeIncomingSos.id) },
                            )
                        }
                        if (demoModeEnabled) {
                            DemoModeBanner(onLeaveDemo = onLeaveDemo)
                        }
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            HomeTab.entries.forEachIndexed { idx, tab ->
                                NavigationBarItem(
                                    selected = selectedTabIndex == idx,
                                    onClick = { selectedTabIndex = idx },
                                    icon = {
                                        TabIconWithBadge(
                                            icon = tab.icon,
                                            badgeCount = when (tab) {
                                                HomeTab.CHATS -> unreadChatsCount
                                                HomeTab.UPDATES -> unackedSosCount
                                                else -> 0
                                            },
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag("bottom_tab_${tab.name.lowercase()}"),
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (selectedTab == HomeTab.CHATS) {
                        FloatingActionButton(
                            onClick = { showNewChatSheet = true },
                            containerColor = campusColors.signalTeal,
                            contentColor = Color(0xFF04261F),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.testTag("new_chat_fab"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Create,
                                contentDescription = stringResource(R.string.new_chat_fab),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    when (selectedTab) {
                        HomeTab.CHATS -> ChatListTab(
                            conversations = conversations,
                            typingConversationIds = typingConversationIds,
                            searchActive = searchActive,
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it },
                            onCloseSearch = { searchActive = false },
                            onOpenChat = onOpenChat,
                            onOpenMessageRequests = onOpenMessageRequests,
                            onTogglePin = { convo ->
                                onTogglePin(convo)
                                scope.launch {
                                    val msgRes = if (convo.isPinned) R.string.snackbar_unpinned else R.string.snackbar_pinned
                                    val res = snackbarHostState.showSnackbar(
                                        message = context.getString(msgRes),
                                        actionLabel = context.getString(R.string.action_undo),
                                        duration = SnackbarDuration.Short,
                                    )
                                    if (res == SnackbarResult.ActionPerformed) {
                                        onTogglePin(convo.copy(isPinned = !convo.isPinned))
                                    }
                                }
                            },
                            onToggleArchive = { convo ->
                                onToggleArchive(convo)
                                scope.launch {
                                    val msgRes = if (convo.isArchived) R.string.snackbar_unarchived else R.string.snackbar_archived
                                    val res = snackbarHostState.showSnackbar(
                                        message = context.getString(msgRes),
                                        actionLabel = context.getString(R.string.action_undo),
                                        duration = SnackbarDuration.Short,
                                    )
                                    if (res == SnackbarResult.ActionPerformed) {
                                        onToggleArchive(convo.copy(isArchived = !convo.isArchived))
                                    }
                                }
                            },
                            onToggleMute = onToggleMute,
                        )

                        HomeTab.UPDATES -> UpdatesTab(
                            conversations = conversations,
                            statusUpdates = statusUpdates,
                            sosAlerts = sosAlerts,
                            isSimulatorOrDemo = demoModeEnabled || simulatorState.isRunning,
                            buildChannelInviteUri = buildChannelInviteUri,
                            onOpenConversation = onOpenChat,
                            onCreateChannel = onCreateChannel,
                            onToggleFollowChannel = onToggleFollowChannel,
                            onScanChannelQr = {
                                onScanQr { err ->
                                    scope.launch { snackbarHostState.showSnackbar(err) }
                                }
                            },
                            onPostStatus = { text, colorIdx, photoUri ->
                                onPostStatus(text, colorIdx, photoUri)
                                scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.status_posted_toast))
                                }
                            },
                            onMarkStatusViewed = onMarkStatusViewed,
                            onReplyToStatus = onAddByFriendCode,
                            onSendSos = { category, msg, loc ->
                                onSendSos(category, msg, loc)
                                scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.sos_sent_toast))
                                }
                            },
                            onAcknowledgeSos = onAcknowledgeSos,
                            onSimulateIncomingSos = onSimulateIncomingSos,
                        )

                        HomeTab.NOTES -> NotesLibraryTab(
                            notes = studyNotes,
                            conversations = conversations,
                            isSimulatorOrDemo = demoModeEnabled || simulatorState.isRunning,
                            onOpenPdfViewer = onOpenPdfNote,
                            onOpenPhotosToPdf = onOpenPhotosToPdf,
                            onImportDocument = { uri, subject ->
                                onImportDocument(uri, subject) { ok ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(
                                                if (ok) R.string.notes_imported_toast else R.string.notes_import_failed,
                                            ),
                                        )
                                    }
                                }
                            },
                            onSendNoteToChat = { note, convo ->
                                onSendNoteToChat(note, convo)
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.notes_sent_toast, note.title, convo.title),
                                    )
                                }
                            },
                            onMoveSubject = onMoveNoteSubject,
                            onToggleStar = onToggleNoteStar,
                            onDeleteNote = onDeleteNote,
                            onSimulateIncomingPdf = {
                                onSimulateIncomingPdf()
                                scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.notes_imported_toast))
                                }
                            },
                        )

                        HomeTab.NEARBY -> NearbyRadarTab(
                            simulatorState = simulatorState,
                            meshSnapshot = meshSnapshot,
                            hardwareHealth = hardwareHealth,
                            onRequestNearbyPermissions = onRequestNearbyPermissions,
                            onFixBluetooth = onFixBluetooth,
                            onFixWifi = onFixWifi,
                            onFixPlayServices = onFixPlayServices,
                            onOpenLivePeerChat = onOpenLivePeer,
                            onOpenPeerChat = onOpenSimulatedPeer,
                            onOpenSimulatorControls = { showSimulatorSheet = true },
                            onOpenMyQr = onOpenProfile,
                            onTriggerWave = onInjectWave,
                        )
                    }
                }
            }
        }
    }

    if (showNewChatSheet) {
        NewChatBottomSheet(
            nearbyPeers = simulatorState.nodes.filter { it.hopCount in 1..2 },
            onDismiss = { showNewChatSheet = false },
            onAddByCode = { code ->
                showNewChatSheet = false
                onAddByFriendCode(code)
            },
            onScanQr = {
                showNewChatSheet = false
                onScanQr { err ->
                    scope.launch { snackbarHostState.showSnackbar(err) }
                }
            },
            onCreateGroup = {
                showNewChatSheet = false
                showCreateGroupSheet = true
            },
            onSelectPeer = { peer ->
                showNewChatSheet = false
                onOpenSimulatedPeer(peer)
            },
            onShowMyQr = {
                showNewChatSheet = false
                onOpenProfile()
            },
        )
    }

    if (showCreateGroupSheet) {
        CreateGroupBottomSheet(
            contacts = conversations,
            onDismiss = { showCreateGroupSheet = false },
            onCreate = { title, desc, colorIdx, members ->
                showCreateGroupSheet = false
                onCreateGroup(title, desc, colorIdx, members)
            },
        )
    }

    if (showSimulatorSheet) {
        SimulatorControlSheet(
            state = simulatorState,
            onDismiss = { showSimulatorSheet = false },
            onToggleRunning = onToggleSimRunning,
            onChangeNodeCount = onChangeSimNodes,
            onChangeSpeed = onChangeSimSpeed,
            onInjectWave = onInjectWave,
            onSimulateIncomingMessage = {
                onSimulateIncoming()
                showSimulatorSheet = false
            },
            onSimulateMessageRequest = {
                onSimulateMessageRequest()
                showSimulatorSheet = false
            },
        )
    }
}

@Composable
private fun TabIconWithBadge(
    icon: ImageVector,
    badgeCount: Int,
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = LocalCampusColors.current.signalTeal,
                    contentColor = Color(0xFF04261F),
                ) {
                    Text(badgeCount.toString())
                }
            },
        ) {
            Icon(imageVector = icon, contentDescription = null)
        }
    } else {
        Icon(imageVector = icon, contentDescription = null)
    }
}
