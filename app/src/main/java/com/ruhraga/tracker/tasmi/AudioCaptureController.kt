package com.ruhraga.tracker.tasmi

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.k2fsa.sherpa.onnx.Vad
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class QueuedAudioSegment(
    val samples: FloatArray,
    val isFinal: Boolean
)

/**
 * Captures 16 kHz mono microphone audio, runs Silero VAD to detect speech/waqaf
 * boundaries, and dispatches partial & final speech segments sequentially.
 */
class AudioCaptureController {

    private var captureJob: Job? = null
    private var consumerJob: Job? = null

    @Volatile
    var isRunning: Boolean = false
        private set

    fun start(
        context: Context,
        scope: CoroutineScope,
        vad: Vad,
        canAcceptPartial: () -> Boolean,
        onVadState: (isSpeaking: Boolean, micLevel: Float) -> Unit,
        onSpeechSegment: suspend (samples: FloatArray, isFinal: Boolean) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        stop()

        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            vad.release()
            onError(SecurityException("Izin mikrofon belum diberikan"))
            return
        }

        val segmentChannel = Channel<QueuedAudioSegment>(capacity = Channel.UNLIMITED)
        isRunning = true

        consumerJob = scope.launch(Dispatchers.Default) {
            try {
                for (item in segmentChannel) {
                    if (!isActive) break
                    try {
                        onSpeechSegment(item.samples, item.isFinal)
                    } catch (t: Throwable) {
                        onError(t)
                    }
                }
            } finally {
                segmentChannel.close()
            }
        }

        captureJob = scope.launch(Dispatchers.IO) {
            var recorder: AudioRecord? = null
            try {
                recorder = createAudioRecord()
                recorder.startRecording()

                val shortBuf = ShortArray(WINDOW_SIZE)
                val activeSpeech = ArrayList<Float>(SAMPLE_RATE * 6)
                var samplesSincePartial = 0

                while (isActive && isRunning) {
                    val read = recorder.read(shortBuf, 0, WINDOW_SIZE, AudioRecord.READ_BLOCKING)
                    if (read <= 0) continue

                    val floatFrame = FloatArray(read)
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val v = shortBuf[i] / 32768f
                        floatFrame[i] = v
                        sumSq += (v * v)
                    }
                    val rms = sqrt(sumSq / read).toFloat()
                    val level = (rms * 5f).coerceIn(0f, 1f)

                    if (read == WINDOW_SIZE) {
                        vad.acceptWaveform(floatFrame)
                        val speaking = vad.isSpeechDetected()
                        onVadState(speaking, level)

                        if (speaking) {
                            if (activeSpeech.size < MAX_PARTIAL_SAMPLES) {
                                for (v in floatFrame) activeSpeech.add(v)
                            }
                            samplesSincePartial += read
                            if (samplesSincePartial >= PARTIAL_INTERVAL_SAMPLES &&
                                activeSpeech.size >= MIN_PARTIAL_SAMPLES &&
                                canAcceptPartial()
                            ) {
                                samplesSincePartial = 0
                                val snapshot = FloatArray(activeSpeech.size) { activeSpeech[it] }
                                segmentChannel.trySend(QueuedAudioSegment(snapshot, isFinal = false))
                            }
                        }

                        while (!vad.empty()) {
                            val seg = vad.front()
                            vad.pop()
                            activeSpeech.clear()
                            samplesSincePartial = 0
                            if (seg.samples.size >= MIN_FINAL_SAMPLES) {
                                segmentChannel.trySend(QueuedAudioSegment(seg.samples, isFinal = true))
                            }
                        }
                    }
                }

                // Flush trailing speech if any on normal stop
                try {
                    vad.flush()
                    while (!vad.empty()) {
                        val seg = vad.front()
                        vad.pop()
                        if (seg.samples.size >= MIN_FINAL_SAMPLES) {
                            segmentChannel.trySend(QueuedAudioSegment(seg.samples, isFinal = true))
                        }
                    }
                } catch (_: Throwable) {
                }
            } catch (t: Throwable) {
                if (isRunning) {
                    onError(t)
                }
            } finally {
                isRunning = false
                try {
                    if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                } catch (_: Throwable) {
                }
                try {
                    recorder?.release()
                } catch (_: Throwable) {
                }
                try {
                    vad.release()
                } catch (_: Throwable) {
                }
                segmentChannel.close()
                onVadState(false, 0f)
            }
        }
    }

    fun stop() {
        isRunning = false
        captureJob?.cancel()
        captureJob = null
        consumerJob?.cancel()
        consumerJob = null
    }

    private fun createAudioRecord(): AudioRecord {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(WINDOW_SIZE * 2)
        val bufferBytes = maxOf(minBuf, WINDOW_SIZE * 2 * 16)

        val preferred = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferBytes
        )
        if (preferred.state == AudioRecord.STATE_INITIALIZED) {
            return preferred
        }
        preferred.release()

        val fallback = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferBytes
        )
        check(fallback.state == AudioRecord.STATE_INITIALIZED) {
            "Gagal menginisialisasi mikrofon perangkat"
        }
        return fallback
    }

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val WINDOW_SIZE = 512
        private const val PARTIAL_INTERVAL_SAMPLES = 35_200 // ~2.2 seconds
        private const val MIN_PARTIAL_SAMPLES = 16_000 // >= 1.0 second
        private const val MIN_FINAL_SAMPLES = 3_200 // >= 0.2 second
        private const val MAX_PARTIAL_SAMPLES = 10 * SAMPLE_RATE
    }
}
