package com.elixryx.domex.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.elixryx.domex.data.model.CitationAnswer
import com.elixryx.domex.data.model.DocumentSection
import com.elixryx.domex.data.model.EntityExtractionResult
import com.elixryx.domex.data.model.SummaryLength
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "DocumentAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_CONTEXT_CHARS = 18_000

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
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

class DocumentAiService {

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryTextModel by lazy {
        createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackTextModel by lazy {
        createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val entitySchema = Schema.obj(
        properties = mapOf(
            "people" to Schema.array(Schema.string(), description = "People or authors mentioned"),
            "organizations" to Schema.array(Schema.string(), description = "Organizations, companies, or teams"),
            "dates" to Schema.array(Schema.string(), description = "Dates, years, deadlines, or milestones"),
            "concepts" to Schema.array(Schema.string(), description = "Key technical concepts, topics, or terms"),
            "keyTakeaways" to Schema.array(Schema.string(), description = "3 to 6 concise key takeaways"),
        ),
    )

    private fun entityConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = entitySchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryEntityModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, generationConfig = entityConfig(ThinkingLevel.LOW))
    }

    private val fallbackEntityModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, generationConfig = entityConfig(ThinkingLevel.MINIMAL))
    }

    private val qaSchema = Schema.obj(
        properties = mapOf(
            "answer" to Schema.string(description = "Direct, accurate answer strictly grounded in the provided document sections."),
            "citations" to Schema.array(Schema.string(), description = "List of cited section labels such as 'Section 2' or 'Section 5'."),
        ),
    )

    private fun qaConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = qaSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryQaModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, generationConfig = qaConfig(ThinkingLevel.LOW))
    }

    private val fallbackQaModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, generationConfig = qaConfig(ThinkingLevel.MINIMAL))
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryTextModel,
        fallback: GenerativeModel = fallbackTextModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun summarizeStream(documentTitle: String, text: String, length: SummaryLength): Flow<String> = flow {
        val clipped = text.take(MAX_CONTEXT_CHARS)
        val prompt = """
            You are an expert editorial analyst. Summarize the document "$documentTitle".
            ${length.instruction}
            Use clear, crisp Markdown with short headings or bullets when helpful. Stay strictly faithful to the source text.

            DOCUMENT CONTENT:
            $clipped
        """.trimIndent()

        try {
            var lastEmitted = ""
            runWithFallback { model ->
                val acc = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        lastEmitted = acc.toString()
                        emit(lastEmitted)
                    }
                }
            }
            if (lastEmitted.isBlank()) throw IllegalStateException("Model returned an empty summary.")
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Summary timed out", e)
            throw IllegalStateException("Summary generation timed out. Please retry.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Summary failed", e)
            throw e
        }
    }

    fun translateStream(documentTitle: String, text: String, targetLanguage: String): Flow<String> = flow {
        val clipped = text.take(MAX_CONTEXT_CHARS)
        val prompt = """
            Translate the following content from "$documentTitle" accurately into $targetLanguage.
            Preserve headings, bullet lists, technical terms, and original tone. Output only the translation.

            TEXT:
            $clipped
        """.trimIndent()

        try {
            var lastEmitted = ""
            runWithFallback { model ->
                val acc = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        lastEmitted = acc.toString()
                        emit(lastEmitted)
                    }
                }
            }
            if (lastEmitted.isBlank()) throw IllegalStateException("Model returned an empty translation.")
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Translation timed out", e)
            throw IllegalStateException("Translation timed out. Please retry.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Translation failed", e)
            throw e
        }
    }

    suspend fun askWithCitations(
        documentTitle: String,
        question: String,
        sections: List<DocumentSection>,
    ): CitationAnswer {
        val indexedContext = buildString {
            var chars = 0
            for (sec in sections) {
                val entry = "[Section ${sec.index + 1} | Page ${sec.pageNumber}] ${sec.text}\n\n"
                if (chars + entry.length > MAX_CONTEXT_CHARS) break
                append(entry)
                chars += entry.length
            }
        }
        val prompt = """
            Answer the user's question about "$documentTitle" strictly using the numbered sections below.
            Include exact section references in the citations array (e.g. "Section 2"). If the answer is not in the text, state that clearly.

            DOCUMENT SECTIONS:
            $indexedContext

            QUESTION:
            $question
        """.trimIndent()

        val rawJson = runWithFallback(primary = primaryQaModel, fallback = fallbackQaModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (rawJson.isBlank()) throw IllegalStateException("Model returned an empty answer.")
        val json = JSONObject(rawJson)
        val answer = json.getString("answer")
        val arr = json.optJSONArray("citations")
        val citations = if (arr != null) {
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        } else {
            emptyList()
        }
        return CitationAnswer(answer = answer, citations = citations)
    }

    suspend fun extractEntities(documentTitle: String, text: String): EntityExtractionResult {
        val clipped = text.take(MAX_CONTEXT_CHARS)
        val prompt = """
            Extract structured named entities and key takeaways from "$documentTitle".
            Limit each array to at most 8 concise, high-signal entries.

            DOCUMENT TEXT:
            $clipped
        """.trimIndent()

        val rawJson = runWithFallback(primary = primaryEntityModel, fallback = fallbackEntityModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (rawJson.isBlank()) throw IllegalStateException("Model returned empty entity JSON.")
        val json = JSONObject(rawJson)
        fun readList(key: String): List<String> {
            val arr = json.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        }
        return EntityExtractionResult(
            people = readList("people"),
            organizations = readList("organizations"),
            dates = readList("dates"),
            concepts = readList("concepts"),
            keyTakeaways = readList("keyTakeaways"),
        )
    }

    suspend fun runOcrOnBitmap(bitmap: Bitmap, contextHint: String = "document"): String {
        val prompt = content {
            image(bitmap)
            text(
                "Transcribe all readable text from this $contextHint faithfully in clean Markdown. " +
                    "Preserve headings (#, ##), bullet lists (-), and tabular data using Markdown tables (| col | col |). " +
                    "Do not invent text that is not visible."
            )
        }
        val result = runWithFallback { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (result.isBlank()) throw IllegalStateException("OCR returned no readable text.")
        return result.trim()
    }

    fun compareDocumentsStream(
        titleA: String,
        textA: String,
        titleB: String,
        textB: String,
    ): Flow<String> = flow {
        val prompt = """
            Compare the following two documents side by side.
            Structure your response with three concise Markdown sections:
            ## Shared Themes & Agreements
            ## Key Differences & Conflicts
            ## Unique Takeaways

            DOCUMENT A — "$titleA":
            ${textA.take(8_500)}

            DOCUMENT B — "$titleB":
            ${textB.take(8_500)}
        """.trimIndent()

        try {
            var lastEmitted = ""
            runWithFallback { model ->
                val acc = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        lastEmitted = acc.toString()
                        emit(lastEmitted)
                    }
                }
            }
            if (lastEmitted.isBlank()) throw IllegalStateException("Comparison returned empty output.")
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Comparison timed out", e)
            throw IllegalStateException("Comparison timed out. Please retry.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Comparison failed", e)
            throw e
        }
    }
}
