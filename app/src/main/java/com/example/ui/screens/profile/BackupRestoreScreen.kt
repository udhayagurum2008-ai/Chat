package com.example.ui.screens.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.backup.EncryptedBackupManager
import com.example.mesh.ConnectedPeer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCampusColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    friendCode: String,
    suggestedFileName: String,
    connectedPeers: List<ConnectedPeer>,
    receivedBackupPath: String?,
    receivedBackupSender: String?,
    onExportToUri: (Uri, String, (Boolean, String) -> Unit) -> Unit,
    onSendToNearbyPeer: (ConnectedPeer, String, (Boolean, String) -> Unit) -> Unit,
    onRestoreFromUri: (Uri, String, (Boolean, String) -> Unit) -> Unit,
    onRestoreReceivedNearby: (String, (Boolean, String) -> Unit) -> Unit,
    onDismissReceivedBackup: () -> Unit,
    onBack: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var exportPass by rememberSaveable { mutableStateOf("") }
    var exportConfirm by rememberSaveable { mutableStateOf("") }
    var showExportPass by rememberSaveable { mutableStateOf(false) }

    var restorePass by rememberSaveable { mutableStateOf("") }
    var showRestorePass by rememberSaveable { mutableStateOf(false) }

    var isBusy by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showNearbyPeerPicker by remember { mutableStateOf(false) }

    val exportValid = exportPass.length >= EncryptedBackupManager.MIN_PASSPHRASE_LENGTH &&
        exportPass == exportConfirm

    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(EncryptedBackupManager.MIME_TYPE),
    ) { uri ->
        if (uri != null && exportValid) {
            isBusy = true
            onExportToUri(uri, exportPass) { ok, message ->
                isBusy = false
                statusBanner = ok to message
                scope.launch { snackbarHostState.showSnackbar(message) }
            }
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null && restorePass.isNotBlank()) {
            isBusy = true
            onRestoreFromUri(uri, restorePass) { ok, message ->
                isBusy = false
                statusBanner = ok to message
                scope.launch { snackbarHostState.showSnackbar(message) }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("backup_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                title = { Text(stringResource(R.string.backup_screen_title)) },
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
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Zero-Cloud Crypto Info Banner
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = campusColors.signalTeal.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, campusColors.signalTeal.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = campusColors.signalTeal,
                            modifier = Modifier.size(28.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.backup_zero_cloud_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = campusColors.signalTeal,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.backup_zero_cloud_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "PBKDF2-SHA256 (120k) + AES-256-GCM • ID: ${friendCode.ifBlank { "MESH" }}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                // Result status banner
                statusBanner?.let { (ok, msg) ->
                    val accent = if (ok) campusColors.directGreen else campusColors.alertRed
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_status_banner"),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                // Incoming Nearby Backup Ready Card
                if (!receivedBackupPath.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = campusColors.indigoAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, campusColors.indigoAccent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_nearby_received_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.PhoneAndroid,
                                    contentDescription = null,
                                    tint = campusColors.indigoAccent,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.backup_nearby_ready_title,
                                        receivedBackupSender ?: "Nearby Phone",
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                text = stringResource(R.string.backup_nearby_ready_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        if (restorePass.isBlank()) {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Enter your backup passphrase below first.")
                                            }
                                            return@Button
                                        }
                                        isBusy = true
                                        onRestoreReceivedNearby(restorePass) { ok, msg ->
                                            isBusy = false
                                            statusBanner = ok to msg
                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    },
                                    enabled = !isBusy && restorePass.isNotBlank(),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(stringResource(R.string.backup_unlock_restore))
                                }
                                OutlinedButton(
                                    onClick = onDismissReceivedBackup,
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text(stringResource(R.string.close))
                                }
                            }
                        }
                    }
                }

                // EXPORT CARD
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.backup_export_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.backup_export_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        OutlinedTextField(
                            value = exportPass,
                            onValueChange = { exportPass = it },
                            label = { Text(stringResource(R.string.backup_passphrase_label)) },
                            placeholder = { Text(stringResource(R.string.backup_passphrase_hint)) },
                            singleLine = true,
                            visualTransformation = if (showExportPass) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showExportPass = !showExportPass }) {
                                    Icon(
                                        imageVector = if (showExportPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = null,
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_export_passphrase_input"),
                        )

                        OutlinedTextField(
                            value = exportConfirm,
                            onValueChange = { exportConfirm = it },
                            label = { Text(stringResource(R.string.backup_confirm_passphrase_label)) },
                            singleLine = true,
                            isError = exportConfirm.isNotEmpty() && exportConfirm != exportPass,
                            visualTransformation = if (showExportPass) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            supportingText = {
                                val hint = when {
                                    exportPass.isEmpty() -> "Minimum 8 characters — do not forget it (no cloud recovery)"
                                    exportPass.length < EncryptedBackupManager.MIN_PASSPHRASE_LENGTH -> "Too short (${exportPass.length}/8 chars)"
                                    exportConfirm.isNotEmpty() && exportConfirm != exportPass -> "Passphrases do not match"
                                    exportPass.length >= 12 -> "Strong passphrase ready"
                                    else -> "Valid passphrase ready"
                                }
                                Text(hint)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_export_confirm_input"),
                        )

                        Button(
                            onClick = { createDocLauncher.launch(suggestedFileName) },
                            enabled = exportValid && !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("backup_save_file_button"),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.backup_save_file_cta))
                            }
                        }

                        OutlinedButton(
                            onClick = { showNearbyPeerPicker = true },
                            enabled = exportValid && !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("backup_send_nearby_button"),
                        ) {
                            Icon(Icons.Rounded.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                stringResource(
                                    R.string.backup_send_nearby_cta,
                                    connectedPeers.size,
                                ),
                            )
                        }
                    }
                }

                // RESTORE CARD
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.backup_restore_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.backup_restore_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        OutlinedTextField(
                            value = restorePass,
                            onValueChange = { restorePass = it },
                            label = { Text(stringResource(R.string.backup_restore_passphrase_label)) },
                            singleLine = true,
                            visualTransformation = if (showRestorePass) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showRestorePass = !showRestorePass }) {
                                    Icon(
                                        imageVector = if (showRestorePass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = null,
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_restore_passphrase_input"),
                        )

                        Button(
                            onClick = { openDocLauncher.launch(arrayOf("*/*")) },
                            enabled = restorePass.isNotBlank() && !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = campusColors.indigoAccent,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("backup_pick_file_button"),
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.backup_pick_file_cta))
                        }
                    }
                }
            }
        }
    }

    if (showNearbyPeerPicker) {
        AlertDialog(
            onDismissRequest = { showNearbyPeerPicker = false },
            title = { Text(stringResource(R.string.backup_nearby_picker_title)) },
            text = {
                if (connectedPeers.isEmpty()) {
                    Text(
                        text = stringResource(R.string.backup_nearby_no_peers),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.backup_nearby_picker_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        HorizontalDivider()
                        connectedPeers.forEach { peer ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showNearbyPeerPicker = false
                                        isBusy = true
                                        onSendToNearbyPeer(peer, exportPass) { ok, msg ->
                                            isBusy = false
                                            statusBanner = ok to msg
                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, tint = campusColors.signalTeal)
                                    Column {
                                        Text(peer.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = peer.friendCode.ifBlank { peer.shortDeviceId },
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
            },
            confirmButton = {
                TextButton(onClick = { showNearbyPeerPicker = false }) {
                    Text(stringResource(R.string.close))
                }
            },
        )
    }
}
