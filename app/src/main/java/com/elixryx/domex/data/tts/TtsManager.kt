package com.elixryx.domex.data.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale
import java.util.UUID

data class TtsState(
    val ready: Boolean = false,
    val speaking: Boolean = false,
    val activeSectionIndex: Int = -1,
    val speed: Float = 1.0f,
    val languageTag: String = "en-US",
    val error: String? = null,
)

class TtsManager(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private val _state = MutableStateFlow(TtsState())
    val state: StateFlow<TtsState> = _state.asStateFlow()

    private var queue: List<Pair<Int, String>> = emptyList()
    private var queuePos = 0

    init {
        try {
            tts = TextToSpeech(appContext, this)
        } catch (e: Exception) {
            _state.value = _state.value.copy(error = e.localizedMessage ?: "Text-to-Speech unavailable")
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.forLanguageTag(_state.value.languageTag)
            tts?.setSpeechRate(_state.value.speed)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    val idx = utteranceId?.substringAfter("sec_")?.toIntOrNull() ?: -1
                    _state.value = _state.value.copy(speaking = true, activeSectionIndex = idx)
                }

                override fun onDone(utteranceId: String?) {
                    advanceQueue()
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _state.value = _state.value.copy(speaking = false, error = "Speech playback interrupted.")
                }
            })
            _state.value = _state.value.copy(ready = true, error = null)
        } else {
            _state.value = _state.value.copy(ready = false, error = "No TTS engine installed on device.")
        }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        tts?.setSpeechRate(clamped)
        _state.value = _state.value.copy(speed = clamped)
    }

    fun setLanguage(languageTag: String) {
        val locale = Locale.forLanguageTag(languageTag)
        val res = tts?.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            _state.value = _state.value.copy(languageTag = languageTag, error = "Voice pack for $languageTag not installed.")
        } else {
            _state.value = _state.value.copy(languageTag = languageTag, error = null)
        }
    }

    fun speakSections(items: List<Pair<Int, String>>, startIndex: Int = 0) {
        val engine = tts ?: return
        if (!_state.value.ready || items.isEmpty()) return
        queue = items
        queuePos = startIndex.coerceIn(0, items.lastIndex)
        speakCurrent(engine)
    }

    private fun speakCurrent(engine: TextToSpeech) {
        val (secIdx, text) = queue.getOrNull(queuePos) ?: run {
            _state.value = _state.value.copy(speaking = false, activeSectionIndex = -1)
            return
        }
        val params = Bundle()
        engine.speak(text.take(3900), TextToSpeech.QUEUE_FLUSH, params, "sec_$secIdx")
        _state.value = _state.value.copy(speaking = true, activeSectionIndex = secIdx, error = null)
    }

    private fun advanceQueue() {
        val engine = tts ?: return
        queuePos++
        if (queuePos < queue.size && _state.value.speaking) {
            speakCurrent(engine)
        } else {
            _state.value = _state.value.copy(speaking = false, activeSectionIndex = -1)
        }
    }

    fun stop() {
        queue = emptyList()
        tts?.stop()
        _state.value = _state.value.copy(speaking = false, activeSectionIndex = -1)
    }

    fun exportToWav(text: String, fileName: String): File? {
        val engine = tts ?: return null
        if (!_state.value.ready) return null
        val outFile = File(appContext.cacheDir, "${fileName}_${UUID.randomUUID().toString().take(6)}.wav")
        val res = engine.synthesizeToFile(text.take(3800), Bundle(), outFile, "export_${System.currentTimeMillis()}")
        return if (res == TextToSpeech.SUCCESS) outFile else null
    }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
