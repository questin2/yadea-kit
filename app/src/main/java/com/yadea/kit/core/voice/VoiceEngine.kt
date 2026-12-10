package com.yadea.kit.core.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import java.util.UUID

/** 四种音色 = 系统 TTS + 本地变调，不联网（策划稿 §10 已拍板） */
enum class VoiceTimbre(val label: String, val pitch: Float, val rate: Float, val desc: String) {
    DEFAULT("系统默认", 1.0f, 1.0f, "手机自带引擎原声"),
    LOW("低沉 −2", 0.89f, 0.95f, "音高降 2 个半音"),
    BRIGHT("明亮 +2", 1.12f, 1.05f, "音高升 2 个半音"),
    ROBOT("机械变调", 0.72f, 0.92f, "音高压低 + 降速，接近电子音")
}

class VoiceEngine(private val ctx: Context) {

    private var tts: TextToSpeech? = null

    var ready by mutableStateOf(false)
        private set

    var speaking by mutableStateOf(false)
        private set

    var lastError by mutableStateOf<String?>(null)
        private set

    var lastSpoken by mutableStateOf<String?>(null)
        private set

    fun init() {
        if (tts != null) return
        tts = TextToSpeech(ctx) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                val res = tts?.setLanguage(Locale.SIMPLIFIED_CHINESE)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    lastError = "系统 TTS 缺少中文语音包，播报可能无声"
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        speaking = true
                    }

                    override fun onDone(utteranceId: String?) {
                        speaking = false
                    }

                    @Deprecated("旧回调，仍需实现")
                    override fun onError(utteranceId: String?) {
                        speaking = false
                        lastError = "播报失败"
                    }
                })
            } else {
                lastError = "TTS 初始化失败，本机可能没有可用的语音引擎"
            }
        }
    }

    fun speak(text: String, timbre: VoiceTimbre) {
        val engine = tts
        if (engine == null) {
            lastError = "TTS 尚未初始化"
            return
        }
        if (!ready) {
            lastError = "TTS 不可用"
            return
        }
        lastSpoken = text
        try {
            engine.setPitch(timbre.pitch)
            engine.setSpeechRate(timbre.rate)
            val r = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
            if (r != TextToSpeech.SUCCESS) lastError = "播报被引擎拒绝"
            speaking = true
        } catch (t: Throwable) {
            lastError = "播报异常：${t.message}"
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
        speaking = false
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        ready = false
        speaking = false
    }
}
