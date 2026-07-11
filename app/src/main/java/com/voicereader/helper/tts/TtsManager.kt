package com.voicereader.helper.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.HashMap
import java.util.Locale

class TtsManager(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var audioManager: AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var isSpeaking = false
    private var onDoneListener: (() -> Unit)? = null
    private var currentSpeechRate = 1.0f

    companion object {
        private const val TAG = "TtsManager"
    }

    fun init(onReady: () -> Unit = {}) {
        if (isInitialized) { onReady(); return }

        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.setLanguage(Locale.CHINESE)
                tts?.setSpeechRate(1.0f)
                tts?.setPitch(1.0f)

                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(uttId: String?) {}
                    override fun onDone(uttId: String?) { isSpeaking = false; onDoneListener?.invoke() }
                    override fun onError(uttId: String?) { isSpeaking = false }
                    override fun onError(uttId: String?, errorCode: Int) { isSpeaking = false }
                })

                isInitialized = true
                onReady()
                Log.d(TAG, "TTS OK")
            }
        }
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        if (text.isBlank()) { onDone?.invoke(); return }
        onDoneListener = onDone
        if (!isInitialized) { init { speakText(text) } } else { speakText(text) }
    }

    private fun speakText(text: String) {
        requestAudioFocus()
        val params = HashMap<String, String>()
        params[TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID] = "utt_" + System.currentTimeMillis()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params)
        isSpeaking = true
    }

    fun stop() { tts?.stop(); isSpeaking = false }
    fun isSpeaking(): Boolean = isSpeaking
    fun setSpeechRate(rate: Float) { tts?.setSpeechRate(rate); currentSpeechRate = rate }
    fun getSpeechRate(): Float = currentSpeechRate

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build())
                .setOnAudioFocusChangeListener { }
                .build()
            audioManager.requestAudioFocus(focusRequest)
        }
    }

    fun shutdown() { stop(); tts?.shutdown(); isInitialized = false }
}
