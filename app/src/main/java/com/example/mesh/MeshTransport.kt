package com.example.mesh

import java.io.File
import kotlinx.coroutines.flow.Flow

sealed class TransportEvent {
    data class PeerDiscovered(
        val endpointId: String,
        val endpointName: String,
    ) : TransportEvent()

    data class PeerConnected(
        val endpointId: String,
        val endpointName: String,
    ) : TransportEvent()

    data class PeerDisconnected(
        val endpointId: String,
    ) : TransportEvent()

    data class BytesReceived(
        val endpointId: String,
        val bytes: ByteArray,
    ) : TransportEvent()

    data class FileTransferProgress(
        val endpointId: String,
        val payloadId: Long,
        val bytesTransferred: Long,
        val totalBytes: Long,
        val isIncoming: Boolean,
        val completedFilePath: String? = null,
        val failed: Boolean = false,
        val canceled: Boolean = false,
    ) : TransportEvent()

    data class TransportError(
        val message: String,
    ) : TransportEvent()
}

interface MeshTransport {
    val events: Flow<TransportEvent>
    fun start(endpointName: String, maxActiveLinks: Int)
    fun stop()
    fun updateMaxLinks(maxActiveLinks: Int)
    fun sendBytes(endpointId: String, bytes: ByteArray): Boolean
    fun sendFile(endpointId: String, file: File): Long? = null
    fun cancelPayload(payloadId: Long) {}
    fun disconnect(endpointId: String)
    fun rotateNeighbors()
}
