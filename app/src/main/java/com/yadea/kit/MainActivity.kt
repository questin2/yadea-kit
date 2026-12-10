package com.yadea.kit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.yadea.kit.ui.AppRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 全屏到状态栏，排版用 safeDrawing insets 兜住
        enableEdgeToEdge()
        // 调试 / 演示入口：
        //   adb shell am start -n com.yadea.kit.debug/com.yadea.kit.MainActivity --es auth login --ei tab 0
        //   --es screen models|hud|vehicles|geek|voice  --es theme race  --es auth logout
        val tab = intent?.getIntExtra("tab", 0) ?: 0
        val screen = intent?.getStringExtra("screen")
        val theme = intent?.getStringExtra("theme")
        val auth = intent?.getStringExtra("auth")
        setContent {
            AppRoot(
                initialTab = tab,
                initialOverlay = screen,
                initialTheme = theme,
                initialAuth = auth
            )
        }
    }
}
