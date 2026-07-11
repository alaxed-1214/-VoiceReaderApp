package com.voicereader.helper

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityManager
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.switchmaterial.SwitchMaterial
import com.voicereader.helper.accessibility.VoiceAccessibilityService
import com.voicereader.helper.overlay.FloatingButtonService
import com.voicereader.helper.tts.TtsManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 主界面 - 简洁大按钮设计
 * 专为不识字用户/家属代设使用
 */
class MainActivity : AppCompatActivity() {

    private var ttsManager: TtsManager? = null
    private var isFloatingRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        ttsManager = TtsManager(this)
        ttsManager?.init()

        setupButtons()
        checkPermissions()
        setupAutoReadSwitch()
        setupSpeedSlider()

        // 朗读使用说明
        lifecycleScope.launch {
            delay(500)
            readGuide("欢迎使用语音阅读助手，请按照以下步骤完成设置")
        }
    }

    override fun onResume() {
        super.onResume()
        checkPermissions()
    }

    override fun onDestroy() {
        super.onDestroy()
        ttsManager?.shutdown()
    }

    private fun setupButtons() {
        // 开关悬浮球按钮
        findViewById<com.google.android.material.button.MaterialButton>(R.id.toggleFloatingBtn).setOnClickListener {
            if (hasOverlayPermission()) {
                toggleFloatingButton()
            } else {
                // 请求悬浮窗权限
                requestOverlayPermission()
            }
        }

        // 打开无障碍设置
        findViewById<com.google.android.material.button.MaterialButton>(R.id.openAccessibilityBtn).setOnClickListener {
            openAccessibilitySettings()
        }
    }

    private fun checkPermissions() {
        // 检查悬浮窗权限
        val floatingBtn = findViewById<com.google.android.material.button.MaterialButton>(R.id.toggleFloatingBtn)
        val floatingStatus = findViewById<android.widget.TextView>(R.id.floatingStatus)
        val accessibilityStatus = findViewById<android.widget.TextView>(R.id.accessibilityStatus)

        if (hasOverlayPermission()) {
            floatingBtn.text = getString(R.string.btn_open_floating)
            if (FloatingButtonService.isRunning) {
                floatingStatus.text = getString(R.string.floating_active)
                floatingStatus.setTextColor(getColor(R.color.success))
                floatingBtn.text = getString(R.string.btn_close_floating)
            } else {
                floatingStatus.text = getString(R.string.floating_inactive)
                floatingStatus.setTextColor(getColor(R.color.error))
            }
        } else {
            floatingStatus.text = getString(R.string.floating_inactive)
            floatingStatus.setTextColor(getColor(R.color.error))
        }

        // 检查无障碍服务
        if (isAccessibilityServiceEnabled()) {
            accessibilityStatus.text = getString(R.string.accessibility_active)
            accessibilityStatus.setTextColor(getColor(R.color.success))
        } else {
            accessibilityStatus.text = getString(R.string.accessibility_inactive)
            accessibilityStatus.setTextColor(getColor(R.color.error))
        }
    }

    private fun hasOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else true
    }

    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${packageName}")
            )
            startActivity(intent)
            Toast.makeText(this, "请允许「显示在其他应用上层」的权限", Toast.LENGTH_LONG).show()
        }
    }

    private fun requestNotifyPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
    }

    private fun toggleFloatingButton() {
        requestNotifyPermission()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
                return
            }
        }
        if (FloatingButtonService.isRunning) {
            // 关闭悬浮球
            stopService(Intent(this, FloatingButtonService::class.java))
            isFloatingRunning = false
            readGuide("悬浮球已关闭")
        } else {
            // 开启悬浮球
            val intent = Intent(this, FloatingButtonService::class.java).apply {
                action = FloatingButtonService.ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            isFloatingRunning = true
            readGuide("悬浮球已开启，现在您可以到任何应用中使用")
        }
        checkPermissions()
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val am = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabledServices = am.getEnabledAccessibilityServiceList(
            android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN
        )
        return enabledServices.any { it.resolveInfo.serviceInfo.packageName == packageName }
    }

    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        startActivity(intent)
        Toast.makeText(
            this,
            "请在「无障碍 > 已安装的服务」中找到「语音阅读助手」并开启",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun setupAutoReadSwitch() {
        val switch = findViewById<SwitchMaterial>(R.id.autoReadSwitch)
        switch.setOnCheckedChangeListener { _, isChecked ->
            VoiceAccessibilityService.instance?.setAutoReadMode(isChecked)
            val msg = if (isChecked) "自动朗读模式已开启，切换页面时会自动朗读" else "自动朗读模式已关闭"
            readGuide(msg)
        }
    }

    private fun setupSpeedSlider() {
        val seekBar = findViewById<SeekBar>(R.id.speedSeekBar)
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    // 将 0-100 映射到 0.3 - 2.0
                    val speed = 0.3f + (progress / 100f) * 1.7f
                    ttsManager?.setSpeechRate(speed)
                    VoiceAccessibilityService.instance?.setSpeechRate(speed)
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun readGuide(text: String) {
        ttsManager?.speak(text)
    }
}
