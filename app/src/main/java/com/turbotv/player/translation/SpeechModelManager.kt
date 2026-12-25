package com.turbotv.player.translation

import android.content.Context
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

data class SpeechModelSpec(
    val id: String,
    val titleAr: String,
    val descAr: String,
    val downloadUrl: String,
    val approxSizeBytes: Long,
    val isDefault: Boolean,
    val sourceLangCode: String, // "en" or "ar"
    val folderName: String
) {
    val sizeLabelAr: String
        get() {
            val mb = approxSizeBytes / (1024.0 * 1024.0)
            return "%.0f ميجابايت".format(mb)
        }
}

object SpeechModelRegistry {
    val models = listOf(
        SpeechModelSpec(
            id = "en_small",
            titleAr = "النموذج السريع (افتراضي)",
            descAr = "خفيف وسريع جدًا لترجمة القنوات الأجنبية إلى العربية محليًا",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
            approxSizeBytes = 41_205_931L,
            isDefault = true,
            sourceLangCode = "en",
            folderName = "vosk-model-small-en-us-0.15"
        ),
        SpeechModelSpec(
            id = "en_accurate",
            titleAr = "النموذج الأدق (اختياري)",
            descAr = "دقة أعلى لالتقاط الكلام الأجنبي والأفلام مع استهلاك ذاكرة متوسط",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-en-us-0.22-lgraph.zip",
            approxSizeBytes = 130_557_655L,
            isDefault = false,
            sourceLangCode = "en",
            folderName = "vosk-model-en-us-0.22-lgraph"
        ),
        SpeechModelSpec(
            id = "ar_mgb2",
            titleAr = "نموذج الصوت العربي (اختياري)",
            descAr = "لتفريغ وترجمة صوت القنوات العربية نفسها مباشرةً كنص أسفل الفيديو",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-ar-mgb2-0.4.zip",
            approxSizeBytes = 333_241_610L,
            isDefault = false,
            sourceLangCode = "ar",
            folderName = "vosk-model-ar-mgb2-0.4"
        )
    )

    fun byId(id: String): SpeechModelSpec = models.firstOrNull { it.id == id } ?: models.first()
}

data class ModelDownloadState(
    val installedIds: Set<String> = emptySet(),
    val downloadingId: String? = null,
    val progress: Float = 0f,
    val downloadedMb: Float = 0f,
    val totalMb: Float = 0f,
    val statusText: String = "",
    val errorText: String? = null,
    val mlKitArabicInstalled: Boolean = false,
    val mlKitDownloading: Boolean = false
)

class SpeechModelManager(private val context: Context) {

    private val modelsDir: File = File(context.filesDir, "speech_models").apply { mkdirs() }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _state = MutableStateFlow(ModelDownloadState())
    val state: StateFlow<ModelDownloadState> = _state.asStateFlow()

    private var activeJob: Job? = null

    init {
        refreshInstalled()
    }

    fun getModelDir(modelId: String): File? {
        val spec = SpeechModelRegistry.byId(modelId)
        val dir = File(modelsDir, spec.folderName)
        return if (dir.exists() && dir.isDirectory && File(dir, "am").exists()) dir else null
    }

    fun isInstalled(modelId: String): Boolean = getModelDir(modelId) != null

    fun refreshInstalled() {
        val installed = SpeechModelRegistry.models
            .filter { isInstalled(it.id) }
            .map { it.id }
            .toSet()
        _state.value = _state.value.copy(installedIds = installed)

        // Check ML Kit offline EN->AR pack status
        val modelManager = RemoteModelManager.getInstance()
        val arModel = TranslateRemoteModel.Builder(TranslateLanguage.ARABIC).build()
        modelManager.isModelDownloaded(arModel)
            .addOnSuccessListener { ok ->
                _state.value = _state.value.copy(mlKitArabicInstalled = ok)
            }
    }

    suspend fun downloadModel(spec: SpeechModelSpec): Result<File> = withContext(Dispatchers.IO) {
        val tmpZip = File(modelsDir, "${spec.id}.zip.tmp")
        val targetDir = File(modelsDir, spec.folderName)
        _state.value = _state.value.copy(
            downloadingId = spec.id,
            progress = 0f,
            downloadedMb = 0f,
            totalMb = spec.approxSizeBytes / (1024f * 1024f),
            statusText = "جاري الاتصال لتنزيل ${spec.titleAr}...",
            errorText = null
        )

        try {
            val req = Request.Builder().url(spec.downloadUrl).build()
            val response = httpClient.newCall(req).execute()
            if (!response.isSuccessful) {
                response.close()
                error("تعذر التنزيل (${response.code})")
            }

            val body = response.body ?: error("ملف النموذج فارغ")
            val total = body.contentLength().takeIf { it > 0 } ?: spec.approxSizeBytes
            val totalMb = total / (1024f * 1024f)

            var readTotal = 0L
            val buf = ByteArray(32 * 1024)
            body.byteStream().use { input ->
                BufferedOutputStream(FileOutputStream(tmpZip)).use { out ->
                    var n: Int
                    var lastEmit = 0L
                    while (input.read(buf).also { n = it } != -1) {
                        out.write(buf, 0, n)
                        readTotal += n
                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 150) {
                            lastEmit = now
                            _state.value = _state.value.copy(
                                progress = (readTotal.toFloat() / total.toFloat()).coerceIn(0f, 0.9f),
                                downloadedMb = readTotal / (1024f * 1024f),
                                totalMb = totalMb,
                                statusText = "جاري التنزيل..."
                            )
                        }
                    }
                }
            }

            _state.value = _state.value.copy(
                progress = 0.92f,
                statusText = "جاري فك ضغط النموذج على الجهاز..."
            )
            if (targetDir.exists()) targetDir.deleteRecursively()
            unzipSafe(tmpZip, modelsDir)
            tmpZip.delete()

            // Also grab ML Kit offline Arabic translation model silently for EN->AR
            if (spec.sourceLangCode == "en") {
                runCatching { ensureMlKitArabicDownloaded() }
            }

            refreshInstalled()
            _state.value = _state.value.copy(
                downloadingId = null,
                progress = 1f,
                statusText = "تم تثبيت ${spec.titleAr} بنجاح"
            )
            Result.success(targetDir)
        } catch (ce: CancellationException) {
            tmpZip.delete()
            _state.value = _state.value.copy(downloadingId = null, progress = 0f, statusText = "تم إلغاء التنزيل")
            throw ce
        } catch (e: Exception) {
            tmpZip.delete()
            _state.value = _state.value.copy(
                downloadingId = null,
                progress = 0f,
                errorText = e.message ?: "فشل تنزيل النموذج"
            )
            Result.failure(e)
        }
    }

    suspend fun ensureMlKitArabicDownloaded(): Boolean = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(mlKitDownloading = true)
        return@withContext try {
            val manager = RemoteModelManager.getInstance()
            val arModel = TranslateRemoteModel.Builder(TranslateLanguage.ARABIC).build()
            val enModel = TranslateRemoteModel.Builder(TranslateLanguage.ENGLISH).build()
            val conditions = DownloadConditions.Builder().build()
            manager.download(enModel, conditions).await()
            manager.download(arModel, conditions).await()
            _state.value = _state.value.copy(mlKitArabicInstalled = true, mlKitDownloading = false)
            true
        } catch (_: Exception) {
            _state.value = _state.value.copy(mlKitDownloading = false)
            false
        }
    }

    fun deleteModel(modelId: String) {
        val spec = SpeechModelRegistry.byId(modelId)
        File(modelsDir, spec.folderName).deleteRecursively()
        refreshInstalled()
    }

    fun cancelDownload() {
        activeJob?.cancel()
    }

    private fun unzipSafe(zipFile: File, destDir: File) {
        val canonicalDest = destDir.canonicalPath + File.separator
        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(destDir, entry.name)
                if (!outFile.canonicalPath.startsWith(canonicalDest)) {
                    throw SecurityException("مسار غير آمن داخل الملف المضغوط")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                        zis.copyTo(bos)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }
}
