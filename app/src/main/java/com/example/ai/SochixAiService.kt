package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.model.AiMode
import com.example.model.ChatMessage
import com.example.model.MessageRole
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

private const val TAG = "SochixAiService"

// Ultra-fast primary model with minimal thinking for instant interactive chat replies,
// paired with gemini-4-hydrogen (LOW thinking) as automatic fallback.
private const val PRIMARY_MODEL_NAME = "gemini-3.5-flash-lite"
private const val FALLBACK_MODEL_NAME = "gemini-4-hydrogen"
private const val FIRST_TOKEN_TIMEOUT_MS = 10_000L
private const val PRIMARY_TOTAL_TIMEOUT_MS = 25_000L
private const val FALLBACK_TOTAL_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_DIMENSION = 896
private const val MAX_HISTORY_MESSAGES = 10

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

private class FirstTokenTimeoutException :
    CancellationException("Timed out waiting for first response token.")

class SochixAiService(private val appContext: Context) {

    private val primaryModels = ConcurrentHashMap<AiMode, GenerativeModel>()
    private val fallbackModels = ConcurrentHashMap<AiMode, GenerativeModel>()

    private fun getPrimaryModel(mode: AiMode): GenerativeModel =
        primaryModels.getOrPut(mode) {
            createModel(
                modelName = PRIMARY_MODEL_NAME,
                level = ThinkingLevel.MINIMAL,
                systemPrompt = mode.systemPrompt
            )
        }

    private fun getFallbackModel(mode: AiMode): GenerativeModel =
        fallbackModels.getOrPut(mode) {
            createModel(
                modelName = FALLBACK_MODEL_NAME,
                level = ThinkingLevel.LOW,
                systemPrompt = mode.systemPrompt
            )
        }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text(systemPrompt)
        }
    )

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

    suspend fun streamReply(
        mode: AiMode,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        imagePath: String?,
        onFirstToken: () -> Unit,
        onPartialText: (String) -> Unit
    ): String {
        val (historyContent, outgoingContent) = withContext(Dispatchers.IO) {
            val history = buildHistoryContent(historyMessages)
            val attachedBitmap = imagePath?.let { loadScaledBitmap(it) }
            val outgoing = content("user") {
                if (attachedBitmap != null) {
                    image(attachedBitmap)
                }
                val effectivePrompt = userPrompt.ifBlank {
                    "Analyze this image and describe what you see in detail."
                }
                text(effectivePrompt)
            }
            history to outgoing
        }

        val primary = getPrimaryModel(mode)
        val fallback = getFallbackModel(mode)

        try {
            return streamWithFirstTokenWatchdog(
                model = primary,
                historyContent = historyContent,
                outgoingContent = outgoingContent,
                firstTokenTimeoutMs = FIRST_TOKEN_TIMEOUT_MS,
                totalTimeoutMs = PRIMARY_TOTAL_TIMEOUT_MS,
                onFirstToken = onFirstToken,
                onPartialText = onPartialText
            )
        } catch (e: FirstTokenTimeoutException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model did not emit first token within ${FIRST_TOKEN_TIMEOUT_MS}ms; falling back", e)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TOTAL_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }

        return withTimeout(FALLBACK_TOTAL_TIMEOUT_MS) {
            streamFromModel(
                model = fallback,
                historyContent = historyContent,
                outgoingContent = outgoingContent,
                onFirstToken = onFirstToken,
                onPartialText = onPartialText
            )
        }
    }

    private suspend fun streamWithFirstTokenWatchdog(
        model: GenerativeModel,
        historyContent: List<Content>,
        outgoingContent: Content,
        firstTokenTimeoutMs: Long,
        totalTimeoutMs: Long,
        onFirstToken: () -> Unit,
        onPartialText: (String) -> Unit
    ): String = withTimeout(totalTimeoutMs) {
        coroutineScope {
            val gotFirstToken = AtomicBoolean(false)
            val timedOutFirstToken = AtomicBoolean(false)
            lateinit var watchdog: kotlinx.coroutines.Job

            val streamDeferred = async {
                streamFromModel(
                    model = model,
                    historyContent = historyContent,
                    outgoingContent = outgoingContent,
                    onFirstToken = {
                        if (gotFirstToken.compareAndSet(false, true)) {
                            watchdog.cancel()
                        }
                        onFirstToken()
                    },
                    onPartialText = onPartialText
                )
            }

            watchdog = launch {
                delay(firstTokenTimeoutMs)
                if (!gotFirstToken.get()) {
                    timedOutFirstToken.set(true)
                    streamDeferred.cancel()
                }
            }

            try {
                streamDeferred.await()
            } catch (e: CancellationException) {
                if (timedOutFirstToken.get()) {
                    throw FirstTokenTimeoutException()
                }
                throw e
            } finally {
                watchdog.cancel()
            }
        }
    }

    private suspend fun streamFromModel(
        model: GenerativeModel,
        historyContent: List<Content>,
        outgoingContent: Content,
        onFirstToken: () -> Unit,
        onPartialText: (String) -> Unit
    ): String {
        val chat = model.startChat(history = historyContent)
        val accumulatedText = StringBuilder()
        var emittedFirstToken = false

        chat.sendMessageStream(outgoingContent).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                if (!emittedFirstToken) {
                    emittedFirstToken = true
                    onFirstToken()
                }
                accumulatedText.append(delta)
                onPartialText(accumulatedText.toString())
            }
        }

        return accumulatedText.toString()
    }

    private fun buildHistoryContent(messages: List<ChatMessage>): List<Content> {
        val recent = messages.takeLast(MAX_HISTORY_MESSAGES)
        // Only re-attach at most the most recent prior image to avoid heavy multi-image payloads slowing down chat turns.
        val latestHistoryImageIndex = recent.indexOfLast {
            it.role == MessageRole.USER && it.imagePath != null
        }

        return recent.mapIndexedNotNull { index, msg ->
            val roleStr = when (msg.role) {
                MessageRole.USER -> "user"
                MessageRole.MODEL -> "model"
            }
            val includeImage = index == latestHistoryImageIndex && msg.imagePath != null
            if (msg.text.isBlank() && !includeImage) {
                null
            } else {
                content(roleStr) {
                    if (includeImage && msg.imagePath != null) {
                        loadScaledBitmap(msg.imagePath)?.let { bmp -> image(bmp) }
                    }
                    if (msg.text.isNotBlank()) {
                        text(msg.text)
                    } else if (includeImage) {
                        text("[User shared an image]")
                    }
                }
            }
        }
    }

    suspend fun copyPickedImageToInternalStorage(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val bitmap = decodeAndScaleFromUri(uri) ?: return@withContext null
            val dir = File(appContext.filesDir, "attachments").apply { mkdirs() }
            val file = File(dir, "img_${UUID.randomUUID()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }
            bitmap.recycle()
            file.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist picked image", e)
            null
        }
    }

    private fun decodeAndScaleFromUri(uri: Uri): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > MAX_IMAGE_DIMENSION) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = appContext.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        return scaleBitmapIfNeeded(decoded)
    }

    private fun loadScaledBitmap(filePath: String): Bitmap? {
        return try {
            val file = File(filePath)
            if (!file.exists()) return null
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(filePath, boundsOpts)
            val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > MAX_IMAGE_DIMENSION) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bmp = BitmapFactory.decodeFile(filePath, decodeOpts) ?: return null
            scaleBitmapIfNeeded(bmp)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load bitmap from $filePath", e)
            null
        }
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap): Bitmap {
        val maxDim = max(bitmap.width, bitmap.height)
        if (maxDim <= MAX_IMAGE_DIMENSION) return bitmap
        val ratio = MAX_IMAGE_DIMENSION.toFloat() / maxDim.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        if (scaled != bitmap) {
            bitmap.recycle()
        }
        return scaled
    }
}
