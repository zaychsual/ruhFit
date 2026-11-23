package com.ruhraga.tracker.tasmi

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * On-device Whisper Arabic Quran recognizer + Silero VAD powered by sherpa-onnx.
 * Runs 100% locally with zero API/credit consumption.
 */
class WhisperQuranEngine(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val modelDir = File(appContext.filesDir, MODELS_DIR)
    private val recognizerMutex = Mutex()

    @Volatile
    private var recognizer: OfflineRecognizer? = null

    @Volatile
    private var isReleased = false

    val isInferenceBusy: Boolean
        get() = recognizerMutex.isLocked

    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        copyModelsIfNeeded()
        recognizerMutex.withLock {
            if (isReleased) return@withLock
            if (recognizer != null) return@withLock

            val config = OfflineRecognizerConfig(
                modelConfig = OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(
                        encoder = File(modelDir, ENCODER_FILE).absolutePath,
                        decoder = File(modelDir, DECODER_FILE).absolutePath,
                        language = "ar",
                        task = "transcribe",
                        tailPaddings = 1000
                    ),
                    tokens = File(modelDir, TOKENS_FILE).absolutePath,
                    numThreads = 4,
                    provider = "cpu",
                    modelType = "whisper",
                    debug = false
                ),
                decodingMethod = "greedy_search"
            )
            recognizer = OfflineRecognizer(assetManager = null, config = config)
        }
    }

    suspend fun createVad(): Vad = withContext(Dispatchers.IO) {
        copyModelsIfNeeded()
        val vadConfig = VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = File(modelDir, VAD_FILE).absolutePath,
                threshold = 0.45f,
                minSilenceDuration = 0.45f,
                minSpeechDuration = 0.20f,
                windowSize = 512,
                maxSpeechDuration = 8.0f
            ),
            sampleRate = SAMPLE_RATE,
            numThreads = 1,
            provider = "cpu",
            debug = false
        )
        Vad(assetManager = null, config = vadConfig)
    }

    suspend fun transcribe(samples: FloatArray): String = withContext(Dispatchers.Default) {
        if (samples.isEmpty() || isReleased) return@withContext ""
        val rec = recognizer ?: return@withContext ""

        // Cap below Whisper's 30s limit and append 0.5s silence so final word is not truncated
        val cappedLen = samples.size.coerceAtMost(MAX_AUDIO_SAMPLES)
        val padded = FloatArray(cappedLen + TRAILING_SILENCE_SAMPLES)
        samples.copyInto(padded, destinationOffset = 0, startIndex = 0, endIndex = cappedLen)

        recognizerMutex.withLock {
            if (isReleased) return@withLock ""
            val stream = rec.createStream()
            var text = ""
            stream.use { s ->
                s.acceptWaveform(padded, SAMPLE_RATE)
                rec.decode(s)
                text = rec.getResult(s).text.trim()
            }
            text
        }
    }

    fun release() {
        isReleased = true
        val rec = recognizer
        recognizer = null
        rec?.release()
    }

    private fun copyModelsIfNeeded() {
        if (!modelDir.exists()) {
            modelDir.mkdirs()
        }
        val installedVersion = prefs.getInt(KEY_MODEL_VERSION, 0)
        val allPresent = REQUIRED_FILES.all { name ->
            val f = File(modelDir, name)
            f.exists() && f.length() > 0L
        }
        if (allPresent && installedVersion == MODEL_VERSION) return

        for (fileName in REQUIRED_FILES) {
            val target = File(modelDir, fileName)
            val tmp = File(modelDir, "$fileName.tmp")
            if (tmp.exists()) tmp.delete()
            appContext.assets.open("$ASSET_SUBDIR/$fileName").use { input ->
                tmp.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            if (target.exists()) target.delete()
            check(tmp.renameTo(target)) {
                "Failed to copy Tasmi model file: $fileName"
            }
        }
        prefs.edit().putInt(KEY_MODEL_VERSION, MODEL_VERSION).apply()
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val MAX_AUDIO_SAMPLES = 28 * SAMPLE_RATE
        private const val TRAILING_SILENCE_SAMPLES = 8_000
        private const val PREFS_NAME = "tasmi_model_meta"
        private const val KEY_MODEL_VERSION = "model_version"
        private const val MODEL_VERSION = 1
        private const val ASSET_SUBDIR = "models"
        private const val MODELS_DIR = "tasmi_models"

        private const val VAD_FILE = "silero_vad.onnx"
        private const val ENCODER_FILE = "tiny-ar-quran-encoder.int8.onnx"
        private const val DECODER_FILE = "tiny-ar-quran-decoder.int8.onnx"
        private const val TOKENS_FILE = "tiny-ar-quran-tokens.txt"

        private val REQUIRED_FILES = listOf(
            VAD_FILE,
            ENCODER_FILE,
            DECODER_FILE,
            TOKENS_FILE
        )
    }
}
