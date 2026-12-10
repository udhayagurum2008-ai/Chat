package com.example.mesh.android

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import com.example.mesh.EndpointDescriptor
import com.example.mesh.MeshConstants
import com.example.mesh.MeshTransport
import com.example.mesh.TransportEvent
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * Google Nearby Connections transport using Strategy.P2P_CLUSTER in low-power BLE mode
 * so normal Wi-Fi internet stays intact during chat relay.
 */
class NearbyMeshTransport(
    private val context: Context,
) : MeshTransport {

    private val client: ConnectionsClient by lazy { Nearby.getConnectionsClient(context) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 128)
    override val events: Flow<TransportEvent> = _events.asSharedFlow()

    @Volatile
    private var started = false

    @Volatile
    private var localEndpointName: String = "MESH|1|BLE"

    @Volatile
    private var maxLinks: Int = 4

    private val discoveredEndpoints = ConcurrentHashMap<String, String>() // endpointId -> name
    private val connectingEndpoints = ConcurrentHashMap.newKeySet<String>()
    private val connectedEndpoints = ConcurrentHashMap<String, Long>() // endpointId -> connectedAt
    private val connectedNames = ConcurrentHashMap<String, String>()
    private val backoffAttempts = ConcurrentHashMap<String, Int>()
    private val incomingFilePayloads = ConcurrentHashMap<Long, Payload>()
    private val outgoingFilePayloads = ConcurrentHashMap.newKeySet<Long>()
    private var radioRestartJob: Job? = null
    private var receiverRegistered = false

    private val radioStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (!started) return
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    if (state == BluetoothAdapter.STATE_ON) {
                        scheduleRadioRestart()
                    }
                }
                WifiManager.WIFI_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN)
                    if (state == WifiManager.WIFI_STATE_ENABLED) {
                        scheduleRadioRestart()
                    }
                }
            }
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> {
                    payload.asBytes()?.let { bytes ->
                        _events.tryEmit(TransportEvent.BytesReceived(endpointId, bytes))
                    }
                }
                Payload.Type.FILE -> {
                    incomingFilePayloads[payload.id] = payload
                    val total = payload.asFile()?.size ?: 0L
                    _events.tryEmit(
                        TransportEvent.FileTransferProgress(
                            endpointId = endpointId,
                            payloadId = payload.id,
                            bytesTransferred = 0L,
                            totalBytes = total,
                            isIncoming = true,
                        ),
                    )
                }
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            val payloadId = update.payloadId
            val isIncoming = incomingFilePayloads.containsKey(payloadId)
            val isOutgoing = outgoingFilePayloads.contains(payloadId)
            if (!isIncoming && !isOutgoing) return

            when (update.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS -> {
                    _events.tryEmit(
                        TransportEvent.FileTransferProgress(
                            endpointId = endpointId,
                            payloadId = payloadId,
                            bytesTransferred = update.bytesTransferred,
                            totalBytes = update.totalBytes,
                            isIncoming = isIncoming,
                        ),
                    )
                }
                PayloadTransferUpdate.Status.SUCCESS -> {
                    if (isIncoming) {
                        val payload = incomingFilePayloads.remove(payloadId)
                        scope.launch {
                            val savedPath = payload?.let { persistIncomingFilePayload(it) }
                            _events.tryEmit(
                                TransportEvent.FileTransferProgress(
                                    endpointId = endpointId,
                                    payloadId = payloadId,
                                    bytesTransferred = update.totalBytes,
                                    totalBytes = update.totalBytes,
                                    isIncoming = true,
                                    completedFilePath = savedPath,
                                    failed = savedPath == null,
                                ),
                            )
                        }
                    } else {
                        outgoingFilePayloads.remove(payloadId)
                        _events.tryEmit(
                            TransportEvent.FileTransferProgress(
                                endpointId = endpointId,
                                payloadId = payloadId,
                                bytesTransferred = update.totalBytes,
                                totalBytes = update.totalBytes,
                                isIncoming = false,
                            ),
                        )
                    }
                }
                PayloadTransferUpdate.Status.FAILURE -> {
                    incomingFilePayloads.remove(payloadId)
                    outgoingFilePayloads.remove(payloadId)
                    _events.tryEmit(
                        TransportEvent.FileTransferProgress(
                            endpointId = endpointId,
                            payloadId = payloadId,
                            bytesTransferred = update.bytesTransferred,
                            totalBytes = update.totalBytes,
                            isIncoming = isIncoming,
                            failed = true,
                        ),
                    )
                }
                PayloadTransferUpdate.Status.CANCELED -> {
                    incomingFilePayloads.remove(payloadId)
                    outgoingFilePayloads.remove(payloadId)
                    _events.tryEmit(
                        TransportEvent.FileTransferProgress(
                            endpointId = endpointId,
                            payloadId = payloadId,
                            bytesTransferred = update.bytesTransferred,
                            totalBytes = update.totalBytes,
                            isIncoming = isIncoming,
                            canceled = true,
                        ),
                    )
                }
            }
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            connectedNames[endpointId] = info.endpointName
            val parsed = EndpointDescriptor.parse(info.endpointName)
            if (parsed == null || parsed.protocolVersion != MeshConstants.PROTOCOL_VERSION) {
                client.rejectConnection(endpointId)
                connectingEndpoints.remove(endpointId)
                return
            }
            if (connectedEndpoints.size >= maxLinks) {
                client.rejectConnection(endpointId)
                connectingEndpoints.remove(endpointId)
                return
            }
            client.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            connectingEndpoints.remove(endpointId)
            when (result.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    backoffAttempts.remove(endpointId)
                    connectedEndpoints[endpointId] = System.currentTimeMillis()
                    val name = connectedNames[endpointId] ?: discoveredEndpoints[endpointId].orEmpty()
                    _events.tryEmit(TransportEvent.PeerConnected(endpointId, name))
                }
                else -> {
                    scheduleReconnectWithBackoff(endpointId)
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            connectedEndpoints.remove(endpointId)
            connectingEndpoints.remove(endpointId)
            _events.tryEmit(TransportEvent.PeerDisconnected(endpointId))
            if (started && discoveredEndpoints.containsKey(endpointId)) {
                scheduleReconnectWithBackoff(endpointId)
            }
        }
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val parsed = EndpointDescriptor.parse(info.endpointName) ?: return
            if (parsed.protocolVersion != MeshConstants.PROTOCOL_VERSION) return

            discoveredEndpoints[endpointId] = info.endpointName
            _events.tryEmit(TransportEvent.PeerDiscovered(endpointId, info.endpointName))
            maybeConnectToEndpoint(endpointId, info.endpointName)
        }

        override fun onEndpointLost(endpointId: String) {
            discoveredEndpoints.remove(endpointId)
            backoffAttempts.remove(endpointId)
        }
    }

    override fun start(endpointName: String, maxActiveLinks: Int) {
        localEndpointName = endpointName
        maxLinks = maxActiveLinks.coerceIn(3, 5)
        if (!HardwareHealthChecker.inspect(context).allReadyForLiveMesh) {
            _events.tryEmit(TransportEvent.TransportError("Bluetooth, Play services, or Nearby permissions unavailable"))
            return
        }
        started = true
        registerRadioReceiverIfNeeded()
        startAdvertisingAndDiscovery()
    }

    override fun stop() {
        started = false
        radioRestartJob?.cancel()
        unregisterRadioReceiver()
        runCatching {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        }
        discoveredEndpoints.clear()
        connectingEndpoints.clear()
        connectedEndpoints.clear()
        connectedNames.clear()
        backoffAttempts.clear()
    }

    override fun updateMaxLinks(maxActiveLinks: Int) {
        maxLinks = maxActiveLinks.coerceIn(3, 5)
        while (connectedEndpoints.size > maxLinks) {
            val oldest = connectedEndpoints.entries.minByOrNull { it.value }?.key ?: break
            disconnect(oldest)
        }
    }

    override fun sendBytes(endpointId: String, bytes: ByteArray): Boolean {
        if (!connectedEndpoints.containsKey(endpointId)) return false
        return runCatching {
            client.sendPayload(endpointId, Payload.fromBytes(bytes))
            true
        }.getOrDefault(false)
    }

    override fun sendFile(endpointId: String, file: File): Long? {
        if (!connectedEndpoints.containsKey(endpointId) || !file.exists()) return null
        return runCatching {
            val payload = Payload.fromFile(file)
            outgoingFilePayloads.add(payload.id)
            client.sendPayload(endpointId, payload)
                .addOnFailureListener {
                    outgoingFilePayloads.remove(payload.id)
                    _events.tryEmit(
                        TransportEvent.FileTransferProgress(
                            endpointId = endpointId,
                            payloadId = payload.id,
                            bytesTransferred = 0L,
                            totalBytes = file.length(),
                            isIncoming = false,
                            failed = true,
                        ),
                    )
                }
            payload.id
        }.getOrNull()
    }

    override fun cancelPayload(payloadId: Long) {
        incomingFilePayloads.remove(payloadId)
        outgoingFilePayloads.remove(payloadId)
        runCatching { client.cancelPayload(payloadId) }
    }

    private fun persistIncomingFilePayload(payload: Payload): String? {
        val nearbyFile = payload.asFile() ?: return null
        return runCatching {
            val notesDir = File(context.filesDir, "notes").apply { mkdirs() }
            val dest = File(notesDir, "nearby_rx_${payload.id}_${System.currentTimeMillis()}.bin")
            val pfd = nearbyFile.asParcelFileDescriptor()
            if (pfd != null) {
                pfd.use { descriptor ->
                    FileInputStream(descriptor.fileDescriptor).use { input ->
                        FileOutputStream(dest).use { output ->
                            input.copyTo(output, bufferSize = 32 * 1024)
                        }
                    }
                }
                dest.absolutePath
            } else {
                val uri = nearbyFile.asUri()
                if (uri != null) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(dest).use { output ->
                            input.copyTo(output, bufferSize = 32 * 1024)
                        }
                    }
                    dest.absolutePath
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    override fun disconnect(endpointId: String) {
        connectedEndpoints.remove(endpointId)
        connectingEndpoints.remove(endpointId)
        runCatching { client.disconnectFromEndpoint(endpointId) }
    }

    override fun rotateNeighbors() {
        if (!started) return
        val unconnectedCandidates = discoveredEndpoints.keys.filter {
            !connectedEndpoints.containsKey(it) && !connectingEndpoints.contains(it)
        }
        if (unconnectedCandidates.isEmpty()) return
        if (connectedEndpoints.size >= maxLinks) {
            val oldest = connectedEndpoints.entries.minByOrNull { it.value }?.key
            if (oldest != null) {
                disconnect(oldest)
            }
        }
        val next = unconnectedCandidates.firstOrNull() ?: return
        val nextName = discoveredEndpoints[next] ?: return
        maybeConnectToEndpoint(next, nextName)
    }

    private fun startAdvertisingAndDiscovery() {
        if (!started) return
        val advOptions = AdvertisingOptions.Builder()
            .setStrategy(Strategy.P2P_CLUSTER)
            .setLowPower(true)
            .build()
        val discOptions = DiscoveryOptions.Builder()
            .setStrategy(Strategy.P2P_CLUSTER)
            .setLowPower(true)
            .build()

        runCatching {
            client.startAdvertising(
                localEndpointName,
                MeshConstants.SERVICE_ID,
                connectionLifecycleCallback,
                advOptions,
            ).addOnFailureListener { e ->
                _events.tryEmit(TransportEvent.TransportError("Advertise: ${e.localizedMessage ?: "failed"}"))
            }

            client.startDiscovery(
                MeshConstants.SERVICE_ID,
                discoveryCallback,
                discOptions,
            ).addOnFailureListener { e ->
                _events.tryEmit(TransportEvent.TransportError("Discover: ${e.localizedMessage ?: "failed"}"))
            }
        }.onFailure { e ->
            _events.tryEmit(TransportEvent.TransportError(e.localizedMessage ?: "Nearby radio start failed"))
        }
    }

    private fun maybeConnectToEndpoint(endpointId: String, remoteName: String) {
        if (!started) return
        if (connectedEndpoints.containsKey(endpointId) || connectingEndpoints.contains(endpointId)) return
        if (connectedEndpoints.size + connectingEndpoints.size >= maxLinks) return

        // Deterministic tie-breaker to reduce simultaneous connection collision
        if (localEndpointName > remoteName) {
            scope.launch {
                delay(1_200L)
                if (started && !connectedEndpoints.containsKey(endpointId) && !connectingEndpoints.contains(endpointId)) {
                    requestConnectionNow(endpointId)
                }
            }
        } else {
            requestConnectionNow(endpointId)
        }
    }

    private fun requestConnectionNow(endpointId: String) {
        if (!connectingEndpoints.add(endpointId)) return
        runCatching {
            client.requestConnection(localEndpointName, endpointId, connectionLifecycleCallback)
                .addOnFailureListener {
                    connectingEndpoints.remove(endpointId)
                    scheduleReconnectWithBackoff(endpointId)
                }
        }.onFailure {
            connectingEndpoints.remove(endpointId)
        }
    }

    private fun scheduleReconnectWithBackoff(endpointId: String) {
        if (!started || !discoveredEndpoints.containsKey(endpointId)) return
        val attempt = (backoffAttempts[endpointId] ?: 0) + 1
        if (attempt > 5) return
        backoffAttempts[endpointId] = attempt
        val backoffMs = (2_000L shl (attempt - 1)).coerceAtMost(30_000L)
        scope.launch {
            delay(backoffMs)
            if (started && discoveredEndpoints.containsKey(endpointId) && !connectedEndpoints.containsKey(endpointId)) {
                requestConnectionNow(endpointId)
            }
        }
    }

    private fun scheduleRadioRestart() {
        radioRestartJob?.cancel()
        radioRestartJob = scope.launch {
            delay(1_500L)
            if (!started) return@launch
            runCatching {
                client.stopAdvertising()
                client.stopDiscovery()
            }
            delay(500L)
            startAdvertisingAndDiscovery()
        }
    }

    private fun registerRadioReceiverIfNeeded() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
        }
        runCatching {
            context.registerReceiver(radioStateReceiver, filter)
            receiverRegistered = true
        }
    }

    private fun unregisterRadioReceiver() {
        if (!receiverRegistered) return
        runCatching { context.unregisterReceiver(radioStateReceiver) }
        receiverRegistered = false
    }
}
