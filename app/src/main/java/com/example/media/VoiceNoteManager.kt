package com.example.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.os.Build
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class VoiceRecordingState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitudes: List<Float> = emptyList(),
)

data class RecordedVoiceNote(
    val filePath: String,
    val durationMs: Long,
)

data class VoicePlaybackState(
    val playingMessageId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 1L,
    val speed: Float = 1.0f,
)

class VoiceNoteManager(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordingStartedAt: Long = 0L
    private var recordTickerJob: Job? = null

    private val _recordingState = MutableStateFlow(VoiceRecordingState())
    val recordingState: StateFlow<VoiceRecordingState> = _recordingState.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var playbackTickerJob: Job? = null

    private val _playbackState = MutableStateFlow(VoicePlaybackState())
    val playbackState: StateFlow<VoicePlaybackState> = _playbackState.asStateFlow()

    fun startRecording(): Boolean {
        stopPlayback()
        if (_recordingState.value.isRecording) return true

        val dir = File(appContext.filesDir, "voice").apply { mkdirs() }
        val outFile = File(dir, "vn_${System.currentTimeMillis()}.m4a")

        return runCatching {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioChannels(1)
            mr.setAudioSamplingRate(16_000)
            mr.setAudioEncodingBitRate(16_000) // ~2 KB/sec — fits easily inside encrypted BLE mesh envelope
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()

            recorder = mr
            recordingFile = outFile
            recordingStartedAt = System.currentTimeMillis()
            _recordingState.value = VoiceRecordingState(
                isRecording = true,
                elapsedMs = 0L,
                amplitudes = listOf(0.2f),
            )
            recordTickerJob?.cancel()
            recordTickerJob = scope.launch {
                while (isActive && _recordingState.value.isRecording) {
                    delay(120L)
                    val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val normalized = (amp / 18_000f).coerceIn(0.12f, 1.0f)
                    val elapsed = System.currentTimeMillis() - recordingStartedAt
                    _recordingState.update { state ->
                        state.copy(
                            elapsedMs = elapsed,
                            amplitudes = (state.amplitudes + normalized).takeLast(28),
                        )
                    }
                    // Safety cap at 60 seconds so voice note stays compact for BLE mesh relay
                    if (elapsed >= 60_000L) {
                        break
                    }
                }
            }
            true
        }.getOrElse {
            cleanupRecorder(deleteFile = true)
            false
        }
    }

    fun stopAndFinishRecording(): RecordedVoiceNote? {
        if (!_recordingState.value.isRecording) return null
        val duration = (System.currentTimeMillis() - recordingStartedAt).coerceAtLeast(500L)
        val file = recordingFile
        val ok = runCatching {
            recorder?.stop()
            true
        }.getOrDefault(false)
        cleanupRecorder(deleteFile = !ok)
        if (!ok || file == null || !file.exists() || file.length() <= 0L) {
            runCatching { file?.delete() }
            return null
        }
        return RecordedVoiceNote(filePath = file.absolutePath, durationMs = duration)
    }

    fun cancelRecording() {
        runCatching { recorder?.stop() }
        cleanupRecorder(deleteFile = true)
    }

    private fun cleanupRecorder(deleteFile: Boolean) {
        recordTickerJob?.cancel()
        recordTickerJob = null
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        if (deleteFile) {
            runCatching { recordingFile?.delete() }
        }
        recordingFile = null
        _recordingState.value = VoiceRecordingState()
    }

    fun togglePlayPause(messageId: String, filePath: String) {
        val current = _playbackState.value
        if (current.playingMessageId == messageId && mediaPlayer != null) {
            val mp = mediaPlayer!!
            if (mp.isPlaying) {
                mp.pause()
                _playbackState.update { it.copy(isPlaying = false) }
            } else {
                applySpeed(mp, current.speed)
                mp.start()
                _playbackState.update { it.copy(isPlaying = true) }
                startPlaybackTicker()
            }
            return
        }

        val file = File(filePath)
        if (!file.exists()) return

        stopPlayback()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                applySpeed(this, current.speed)
                setOnCompletionListener {
                    _playbackState.update {
                        it.copy(isPlaying = false, positionMs = 0L)
                    }
                    playbackTickerJob?.cancel()
                }
                start()
            }
            mediaPlayer = mp
            _playbackState.value = VoicePlaybackState(
                playingMessageId = messageId,
                isPlaying = true,
                positionMs = 0L,
                durationMs = mp.duration.toLong().coerceAtLeast(1L),
                speed = current.speed,
            )
            startPlaybackTicker()
        }.onFailure {
            stopPlayback()
        }
    }

    fun cyclePlaybackSpeed(): Float {
        val nextSpeed = when (_playbackState.value.speed) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        _playbackState.update { it.copy(speed = nextSpeed) }
        mediaPlayer?.let { mp ->
            if (mp.isPlaying) {
                applySpeed(mp, nextSpeed)
            }
        }
        return nextSpeed
    }

    fun stopPlayback() {
        playbackTickerJob?.cancel()
        playbackTickerJob = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        _playbackState.update {
            it.copy(playingMessageId = null, isPlaying = false, positionMs = 0L)
        }
    }

    private fun startPlaybackTicker() {
        playbackTickerJob?.cancel()
        playbackTickerJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer ?: break
                if (!mp.isPlaying) break
                _playbackState.update {
                    it.copy(
                        positionMs = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L),
                        durationMs = runCatching { mp.duration.toLong().coerceAtLeast(1L) }.getOrDefault(1L),
                    )
                }
                delay(100L)
            }
        }
    }

    private fun applySpeed(mp: MediaPlayer, speed: Float) {
        runCatching {
            val params = mp.playbackParams ?: PlaybackParams()
            params.speed = speed
            mp.playbackParams = params
        }
    }
}
