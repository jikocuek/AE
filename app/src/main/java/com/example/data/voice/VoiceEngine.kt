package com.example.data.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

sealed interface VoiceListeningState {
    data object Idle : VoiceListeningState
    data class Listening(val partialText: String = "", val rmsNormalized: Float = 0.15f) : VoiceListeningState
    data class Error(val message: String) : VoiceListeningState
}

class VoiceEngine(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsInitialized = false
    private var onRecognizedCallback: ((String) -> Unit)? = null

    private val _listeningState = MutableStateFlow<VoiceListeningState>(VoiceListeningState.Idle)
    val listeningState: StateFlow<VoiceListeningState> = _listeningState.asStateFlow()

    private val _speakingMessageId = MutableStateFlow<Long?>(null)
    val speakingMessageId: StateFlow<Long?> = _speakingMessageId.asStateFlow()

    private val _isTtsReady = MutableStateFlow(false)
    val isTtsReady: StateFlow<Boolean> = _isTtsReady.asStateFlow()

    init {
        initTextToSpeech()
    }

    private fun initTextToSpeech() {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsInitialized = true
                _isTtsReady.value = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        _speakingMessageId.value = null
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _speakingMessageId.value = null
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _speakingMessageId.value = null
                    }
                })
            }
        }
    }

    fun isSpeechRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(languageTag: String, onFinalText: (String) -> Unit) {
        mainHandler.post {
            if (!isSpeechRecognitionAvailable()) {
                _listeningState.value = VoiceListeningState.Error(
                    "Layanan Speech Recognition tidak tersedia di perangkat ini."
                )
                return@post
            }

            onRecognizedCallback = onFinalText
            destroyRecognizerOnly()

            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _listeningState.value = VoiceListeningState.Listening(partialText = "", rmsNormalized = 0.2f)
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    val current = _listeningState.value
                    if (current is VoiceListeningState.Listening) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.1f, 1f)
                        _listeningState.value = current.copy(rmsNormalized = normalized)
                    }
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Gagal merekam audio mikrofon."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Izin mikrofon diperlukan untuk voice input."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Koneksi jaringan dibutuhkan untuk pengenalan suara."
                        SpeechRecognizer.ERROR_NO_MATCH -> "Suara tidak terdeteksi, coba ucapkan lebih jelas."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Waktu tunggu suara habis."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mesin pengenalan suara sedang sibuk."
                        else -> "Pengenalan suara gagal (kode $error)."
                    }
                    _listeningState.value = VoiceListeningState.Error(msg)
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull().orEmpty().trim()
                    _listeningState.value = VoiceListeningState.Idle
                    if (best.isNotEmpty()) {
                        onRecognizedCallback?.invoke(best)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    val current = _listeningState.value
                    if (current is VoiceListeningState.Listening && partial.isNotBlank()) {
                        _listeningState.value = current.copy(partialText = partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            _listeningState.value = VoiceListeningState.Listening()
            recognizer.startListening(intent)
        }
    }

    fun stopListening() {
        mainHandler.post {
            speechRecognizer?.stopListening()
        }
    }

    fun cancelListening() {
        mainHandler.post {
            speechRecognizer?.cancel()
            _listeningState.value = VoiceListeningState.Idle
        }
    }

    fun clearVoiceError() {
        if (_listeningState.value is VoiceListeningState.Error) {
            _listeningState.value = VoiceListeningState.Idle
        }
    }

    fun speak(messageId: Long, rawMarkdownText: String, languageTag: String) {
        if (!ttsInitialized) return
        val cleanText = sanitizeForSpeech(rawMarkdownText)
        if (cleanText.isBlank()) return

        val locale = Locale.forLanguageTag(languageTag)
        val langResult = tts?.setLanguage(locale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.language = Locale.US
        }
        _speakingMessageId.value = messageId
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "msg_$messageId")
    }

    fun stopSpeaking() {
        tts?.stop()
        _speakingMessageId.value = null
    }

    private fun sanitizeForSpeech(text: String): String {
        return text
            .replace(Regex("```[\\s\\S]*?```"), " Blok kode tersedia di layar. ")
            .replace(Regex("`([^`]*)`"), "$1")
            .replace(Regex("[*_#>~]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun destroyRecognizerOnly() {
        speechRecognizer?.destroy()
        speechRecognizer = null
    }

    fun release() {
        mainHandler.post {
            destroyRecognizerOnly()
        }
        tts?.stop()
        tts?.shutdown()
        tts = null
        _speakingMessageId.value = null
    }
}
