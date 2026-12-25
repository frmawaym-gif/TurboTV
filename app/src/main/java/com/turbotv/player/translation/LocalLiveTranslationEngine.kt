package com.turbotv.player.translation

import androidx.media3.common.util.UnstableApi
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.turbotv.player.data.model.ArabicDialect
import com.turbotv.player.data.model.SubtitleMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

/**
 * 100% On-device live speech recognition (Vosk) + offline translation (ML Kit EN->AR)
 * + Egyptian / MSA formatter. Runs silently in background without repetitive toasts.
 */
@UnstableApi
class LocalLiveTranslationEngine(
    private val audioTap: LiveAudioCaptureProcessor,
    private val modelManager: SpeechModelManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _liveCaption = MutableStateFlow("")
    val liveCaption: StateFlow<String> = _liveCaption.asStateFlow()

    private val _isEngineActive = MutableStateFlow(false)
    val isEngineActive: StateFlow<Boolean> = _isEngineActive.asStateFlow()

    private var workerJob: Job? = null
    private var voskModel: Model? = null
    private var loadedModelId: String? = null
    private var translator: Translator? = null

    @Volatile private var currentDialect: ArabicDialect = ArabicDialect.EGYPTIAN
    @Volatile private var currentMode: SubtitleMode = SubtitleMode.AUTO
    @Volatile private var embeddedTrackActive: Boolean = false
    @Volatile private var enabled: Boolean = false

    fun updateConfig(
        enabled: Boolean,
        mode: SubtitleMode,
        dialect: ArabicDialect,
        modelId: String,
        hasActiveEmbeddedSubtitle: Boolean
    ) {
        this.enabled = enabled
        this.currentMode = mode
        this.currentDialect = dialect
        this.embeddedTrackActive = hasActiveEmbeddedSubtitle

        val shouldRun = when {
            !enabled -> false
            mode == SubtitleMode.EMBEDDED_ONLY -> false
            mode == SubtitleMode.AUTO && hasActiveEmbeddedSubtitle -> false
            else -> true
        }

        if (shouldRun) {
            startSilently(modelId)
        } else {
            stop()
        }
    }

    private fun startSilently(modelId: String) {
        if (workerJob?.isActive == true && loadedModelId == modelId) {
            audioTap.captureEnabled.set(true)
            return
        }
        stop()

        val modelDir = modelManager.getModelDir(modelId) ?: return
        val spec = SpeechModelRegistry.byId(modelId)

        workerJob = scope.launch {
            try {
                if (loadedModelId != modelId || voskModel == null) {
                    voskModel?.close()
                    voskModel = Model(modelDir.absolutePath)
                    loadedModelId = modelId
                }
                val model = voskModel ?: return@launch
                val recognizer = Recognizer(model, 16_000.0f)

                if (spec.sourceLangCode == "en" && translator == null) {
                    val opts = TranslatorOptions.Builder()
                        .setSourceLanguage(TranslateLanguage.ENGLISH)
                        .setTargetLanguage(TranslateLanguage.ARABIC)
                        .build()
                    translator = Translation.getClient(opts)
                }

                audioTap.clearQueue()
                audioTap.captureEnabled.set(true)
                _isEngineActive.value = true

                var lastClearAt = System.currentTimeMillis()
                while (isActive && enabled) {
                    val chunk = audioTap.pollChunk()
                    if (chunk == null) {
                        if (System.currentTimeMillis() - lastClearAt > 5_000L && _liveCaption.value.isNotEmpty()) {
                            _liveCaption.value = ""
                        }
                        delay(35)
                        continue
                    }

                    val isFinal = recognizer.acceptWaveForm(chunk, chunk.size)
                    val jsonStr = if (isFinal) recognizer.result else recognizer.partialResult
                    val rawText = extractText(jsonStr, if (isFinal) "text" else "partial")

                    if (rawText.isNotBlank()) {
                        lastClearAt = System.currentTimeMillis()
                        val arabic = if (spec.sourceLangCode == "ar") {
                            rawText
                        } else {
                            translateOffline(rawText)
                        }
                        val formatted = ArabicDialectFormatter.format(arabic, currentDialect)
                        if (formatted.isNotBlank()) {
                            _liveCaption.value = formatted
                        }
                    }
                }
                recognizer.close()
            } catch (_: Exception) {
                // Silent fail in background — never interrupt playback with repetitive dialogs
            } finally {
                audioTap.captureEnabled.set(false)
                _isEngineActive.value = false
                _liveCaption.value = ""
            }
        }
    }

    private suspend fun translateOffline(english: String): String {
        val tr = translator ?: return english
        return try {
            tr.translate(english).await()
        } catch (_: Exception) {
            english
        }
    }

    private fun extractText(json: String?, key: String): String {
        if (json.isNullOrBlank()) return ""
        return runCatching { JSONObject(json).optString(key, "").trim() }.getOrDefault("")
    }

    fun stop() {
        audioTap.captureEnabled.set(false)
        audioTap.clearQueue()
        workerJob?.cancel()
        workerJob = null
        _isEngineActive.value = false
        _liveCaption.value = ""
    }

    fun release() {
        stop()
        voskModel?.close()
        voskModel = null
        loadedModelId = null
        translator?.close()
        translator = null
    }
}
