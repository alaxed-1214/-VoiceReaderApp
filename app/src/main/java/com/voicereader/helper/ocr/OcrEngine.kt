package com.voicereader.helper.ocr

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions

/**
 * OCR 文字识别引擎 - 使用 Google ML Kit 离线识别中文
 * 可以识别图片中的文字，包括聊天截图、商品图等
 */
class OcrEngine {

    private val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())

    companion object {
        private const val TAG = "OcrEngine"
    }

    /**
     * 识别 Bitmap 图片中的文字
     * @param bitmap 要识别的图片
     * @param onResult 识别结果回调（文字内容）
     * @param onError 错误回调
     */
    fun recognizeText(
        bitmap: Bitmap,
        onResult: (String) -> Unit,
        onError: ((Exception) -> Unit)? = null
    ) {
        val image = InputImage.fromBitmap(bitmap, 0)

        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                val recognizedText = visionText.text
                Log.d(TAG, "OCR识别结果: $recognizedText")

                if (recognizedText.isBlank()) {
                    onResult("")
                } else {
                    onResult(recognizedText)
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "OCR识别失败", e)
                onError?.invoke(e) ?: onResult("")
            }
    }

    /**
     * 关闭识别器释放资源
     */
    fun close() {
        recognizer.close()
    }
}
