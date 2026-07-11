package com.voicereader.helper.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.voicereader.helper.ocr.OcrEngine
import com.voicereader.helper.tts.TtsManager
import kotlinx.coroutines.*

class VoiceAccessibilityService : AccessibilityService() {

    private lateinit var ttsManager: TtsManager
    private var ocrEngine: OcrEngine? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile private var isReading = false
    private var autoReadMode = false
    private var lastReadTime = 0L

    companion object {
        private const val TAG = "VoiceAccessibility"
        private const val DEBOUNCE_MS = 2000L
        var instance: VoiceAccessibilityService? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        ttsManager = TtsManager(this)
        ttsManager.init()
        ocrEngine = OcrEngine()
        Log.d(TAG, "无障碍服务已创建")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (autoReadMode) {
                    val now = System.currentTimeMillis()
                    if (now - lastReadTime > DEBOUNCE_MS) {
                        readScreenContent()
                    }
                }
            }
            else -> {}
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        ttsManager.shutdown()
        ocrEngine?.close()
        serviceScope.cancel()
    }

    fun readScreenContent() {
        if (isReading) { ttsManager.stop(); isReading = false; return }

        isReading = true
        val rootNode = rootInActiveWindow

        if (rootNode != null) {
            val text = extractTextFromNode(rootNode)
            rootNode.recycle()

            if (text.isNotBlank()) {
                lastReadTime = System.currentTimeMillis()
                speakText(text)
                return
            }
        }

        // 如果无障碍树没有文字，尝试OCR
        Log.d(TAG, "尝试OCR截图识别")
        takeScreenshotAndOcr()
    }

    private fun extractTextFromNode(node: AccessibilityNodeInfo): String {
        val builder = StringBuilder()
        extractTextRecursive(node, builder)
        return builder.toString().trim()
    }

    private fun extractTextRecursive(node: AccessibilityNodeInfo, result: StringBuilder) {
        if (!node.isVisibleToUser) return

        val text = node.text?.toString()?.trim()
        val contentDesc = node.contentDescription?.toString()?.trim()

        if (!text.isNullOrBlank()) {
            if (result.isNotEmpty()) result.append("，")
            result.append(text)
        }
        if (!contentDesc.isNullOrBlank()) {
            if (result.isNotEmpty() && text.isNullOrBlank()) result.append("，")
            if (text.isNullOrBlank()) result.append(contentDesc)
        }

        if (node.childCount > 0) {
            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) {
                    extractTextRecursive(child, result)
                    child.recycle()
                }
            }
        }
    }

    private fun takeScreenshotAndOcr() {
        speakText("无法读取屏幕文字，请检查无障碍权限设置")
        isReading = false
    }

    private fun speakText(text: String) {
        ttsManager.speak(text) { isReading = false }
    }

    fun stopReading() { ttsManager.stop(); isReading = false }
    fun setAutoReadMode(enabled: Boolean) { autoReadMode = enabled }
    fun setSpeechRate(rate: Float) { ttsManager.setSpeechRate(rate) }
    fun isCurrentlyReading(): Boolean = isReading

    fun clickScreen(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y); lineTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 100))
            .build()
        dispatchGesture(gesture, null, null)
    }
}
