package com.notchus.kot.input

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService
import org.vosk.android.SpeechStreamService
import org.vosk.android.RecognitionListener
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoskManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var model: Model? = null
    private var speechService: SpeechService? = null
    private var isListening = false

    var onPartialResult: ((String) -> Unit)? = null
    var onFinalResult: ((String) -> Unit)? = null

    suspend fun initModel() = withContext(Dispatchers.IO) {
        if (model != null) return@withContext

        val modelDir = File(context.filesDir, "vosk-model")
        if (!modelDir.exists()) {
            unpackModelFromAssets(modelDir)
        }

        try {
            model = Model(modelDir.absolutePath)
            Log.d(TAG, "Vosk model loaded successfully")
        } catch (e: IOException) {
            Log.e(TAG, "Failed to load Vosk model", e)
        }
    }

    fun startListening() {
        val m = model ?: run {
            Log.w(TAG, "Model not initialized")
            return
        }

        if (isListening) return

        try {
            val recognizer = Recognizer(m, 16000.0f)
            speechService = SpeechService(recognizer, 16000.0f).apply {
                startListening(object : RecognitionListener {
                    override fun onPartialResult(hypothesis: String?) {
                        hypothesis ?: return
                        val partial = parsePartial(hypothesis)
                        if (partial.isNotEmpty()) {
                            onPartialResult?.invoke(partial)
                        }
                    }

                    override fun onResult(hypothesis: String?) {
                        hypothesis ?: return
                        val text = parseResult(hypothesis)
                        if (text.isNotEmpty()) {
                            onFinalResult?.invoke(text)
                        }
                    }

                    override fun onFinalResult(hypothesis: String?) {
                        hypothesis ?: return
                        val text = parseResult(hypothesis)
                        if (text.isNotEmpty()) {
                            onFinalResult?.invoke(text)
                        }
                    }

                    override fun onError(exception: Exception?) {
                        Log.e(TAG, "Recognition error", exception)
                    }

                    override fun onTimeout() {
                        stopListening()
                    }
                })
            }
            isListening = true
        } catch (e: IOException) {
            Log.e(TAG, "Failed to start speech service", e)
        }
    }

    fun stopListening() {
        speechService?.stop()
        speechService = null
        isListening = false
    }

    fun isCurrentlyListening(): Boolean = isListening

    fun release() {
        stopListening()
        model?.close()
        model = null
    }

    private fun parsePartial(json: String): String {
        return try {
            JSONObject(json).optString("partial", "")
        } catch (e: Exception) {
            ""
        }
    }

    private fun parseResult(json: String): String {
        return try {
            JSONObject(json).optString("text", "")
        } catch (e: Exception) {
            ""
        }
    }

    private fun unpackModelFromAssets(targetDir: File) {
        targetDir.mkdirs()
        val assetManager = context.assets
        try {
            val modelFiles = assetManager.list("vosk-model") ?: return
            for (file in modelFiles) {
                copyAssetDir("vosk-model/$file", File(targetDir, file))
            }
        } catch (e: IOException) {
            Log.e(TAG, "Failed to unpack model from assets", e)
        }
    }

    private fun copyAssetDir(assetPath: String, targetFile: File) {
        val children = context.assets.list(assetPath)
        if (children != null && children.isNotEmpty()) {
            targetFile.mkdirs()
            for (child in children) {
                copyAssetDir("$assetPath/$child", File(targetFile, child))
            }
        } else {
            targetFile.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            }
        }
    }

    companion object {
        private const val TAG = "VoskManager"
    }
}
