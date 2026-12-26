package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream

private const val TAG = "FirebaseAiRepository"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_DIMENSION = 1280
private const val MAX_HISTORY_MESSAGES = 20

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private data class ModelPair(
    val primary: GenerativeModel,
    val fallback: GenerativeModel,
)

class FirebaseAiRepository(
    private val context: Context,
) : AiRepository {

    override val isLiveModelConnected: Boolean = true

    private val modelCache = mutableMapOf<NexiaMode, ModelPair>()

    private fun getModelsForMode(mode: NexiaMode): ModelPair {
        return synchronized(modelCache) {
            modelCache.getOrPut(mode) {
                val instruction = buildSystemInstruction(mode)
                ModelPair(
                    primary = createModel(
                        modelName = PRIMARY_MODEL,
                        level = ThinkingLevel.LOW,
                        instruction = instruction,
                    ),
                    fallback = createModel(
                        modelName = FALLBACK_MODEL,
                        level = ThinkingLevel.MINIMAL,
                        instruction = instruction,
                    ),
                )
            }
        }
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        instruction: Content,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = instruction,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
    )

    private fun buildSystemInstruction(mode: NexiaMode): Content {
        val styleRule = when (mode) {
            NexiaMode.BALANCED ->
                "Responde de forma clara, útil, cercana y natural."
            NexiaMode.CREATIVE ->
                "Sé creativo, original e imaginativo en tus propuestas, manteniendo claridad."
            NexiaMode.CONCISE ->
                "Sé muy directo y conciso. Responde al grano en pocas frases o viñetas cortas."
            NexiaMode.TUTOR ->
                "Actúa como un tutor paciente: explica paso a paso con ejemplos cotidianos y sugiere el siguiente paso para practicar."
        }
        return content {
            text(
                "Eres Nexia IA, un asistente de inteligencia artificial en español, amable, preciso y moderno. " +
                    "Responde siempre en español salvo que el usuario pida otro idioma. " +
                    "Usa formato Markdown limpio cuando ayude a leer mejor (**negritas**, listas o bloques de código). " +
                    styleRule,
            )
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        pair: ModelPair,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(pair.primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(pair.fallback) }
    }

    override fun streamReply(request: AiRequest): Flow<String> = channelFlow {
        val pair = getModelsForMode(request.mode)

        val chatHistory = request.history
            .filter { it.content.isNotBlank() }
            .takeLast(MAX_HISTORY_MESSAGES)
            .map { msg ->
                content(role = if (msg.isUser) "user" else "model") {
                    text(msg.content)
                }
            }

        val attachedBitmap = request.imageUri?.let { uriString ->
            loadDownscaledBitmap(uriString)
        }

        val userContent = if (attachedBitmap != null) {
            content("user") {
                image(attachedBitmap)
                text(request.prompt)
            }
        } else {
            content("user") {
                text(request.prompt)
            }
        }

        val fullText = runWithFallback(pair) { model ->
            val chat = model.startChat(history = chatHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    send(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("Nexia IA devolvió una respuesta vacía.")
        }
    }

    private suspend fun loadDownscaledBitmap(uriString: String): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse(uriString)
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.readBytes()
                } ?: return@withContext null

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

                var sampleSize = 1
                while (
                    bounds.outWidth / sampleSize > MAX_IMAGE_DIMENSION ||
                    bounds.outHeight / sampleSize > MAX_IMAGE_DIMENSION
                ) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                    ?: return@withContext null

                // Re-encode conservatively if still large to stay safely under 20MB inline limit
                val compressed = ByteArrayOutputStream().use { out ->
                    decoded.compress(Bitmap.CompressFormat.JPEG, 85, out)
                    out.toByteArray()
                }
                BitmapFactory.decodeByteArray(compressed, 0, compressed.size) ?: decoded
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load attached image bitmap", e)
                null
            }
        }
}
