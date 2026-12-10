package com.yadea.kit.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yadea.kit.AppViewModel
import com.yadea.kit.core.auth.LoginMode
import com.yadea.kit.core.design.LocalTokens
import com.yadea.kit.core.design.YadeaTheme
import com.yadea.kit.core.design.resolveTheme
import com.yadea.kit.feature.control.ControlScreen
import com.yadea.kit.feature.auth.LoginScreen
import com.yadea.kit.feature.geek.GeekScreen
import com.yadea.kit.feature.home.HomeScreen
import com.yadea.kit.feature.hud.HudScreen
import com.yadea.kit.feature.models.ModelsScreen
import com.yadea.kit.feature.settings.MineScreen
import com.yadea.kit.feature.theme.ThemeStudioScreen
import com.yadea.kit.feature.trips.TripsScreen
import com.yadea.kit.feature.vehicles.VehicleListScreen
import com.yadea.kit.feature.voice.VoiceScreen
import kotlinx.coroutines.delay

private enum class Tab(val label: String, val glyph: Glyph) {
    HOME("车况", Glyph.GAUGE),
    CONTROL("控车", Glyph.LOCK),
    TRIPS("档案", Glyph.CHART),
    THEME("主题", Glyph.THEME),
    MINE("我的", Glyph.USER)
}

@Composable
fun AppRoot(
    vm: AppViewModel = viewModel(),
    initialTab: Int = 0,
    initialOverlay: String? = null,
    initialTheme: String? = null,
    initialAuth: String? = null
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val tokens = resolveTheme(state.themeId, state.customThemes)
    val view = LocalView.current

    // 状态栏图标跟随主题明暗
    LaunchedEffect(tokens.isLight) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = tokens.isLight
        WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = tokens.isLight
    }

    YadeaTheme(tokens) {
        LaunchedEffect(initialTheme) {
            if (initialTheme != null) vm.setTheme(initialTheme)
        }
        // 调试：--es auth login 向模块要一次登录态；demo 走本地演示账号（不联网）；
        //       logout 清会话
        LaunchedEffect(initialAuth) {
            when (initialAuth) {
                "login" -> vm.requestToken()
                "demo" -> if (state.session == null && !state.tokenReady) {
                    vm.login("13800138000", "123456", LoginMode.DEMO)
                }
                "logout" -> if (state.session != null) vm.logout()
            }
        }

        // 没登录态就没有账号，也就没有车辆列表可看，直接停在引导页。
        // 判据是 tokenReady 而不只是 session —— 账号对象我们未必认得出，
        // 但借到 token 就够调云端了，卡在引导页是错的。
        if (state.session == null && !state.tokenReady) {
            Box(Modifier.fillMaxSize().background(tokens.bg)) {
                LoginScreen(vm, state)
                NoticeHost(
                    text = state.notice,
                    onDismiss = vm::clearNotice,
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp)
                )
            }
            return@YadeaTheme
        }

        var tab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, Tab.entries.size - 1)) }
        var overlay by rememberSaveable { mutableStateOf(initialOverlay) }
        var voicePrefill by remember { mutableStateOf<String?>(null) }

        BackHandler(enabled = overlay != null) { overlay = null }

        Box(Modifier.fillMaxSize().background(tokens.bg)) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Box(Modifier.weight(1f)) {
                    when (overlay) {
                        "geek" -> GeekScreen(vm, state, onBack = { overlay = null })
                        "voice" -> VoiceScreen(
                            vm, state,
                            prefill = voicePrefill,
                            onBack = { overlay = null },
                            onOpenModels = { overlay = "models" },
                            onOpenHud = { overlay = "hud" }
                        )

                        "models" -> ModelsScreen(vm, state, onBack = { overlay = null })
                        "hud" -> HudScreen(vm, state, onBack = { overlay = null })
                        "vehicles" -> VehicleListScreen(vm, state, onBack = { overlay = null })
                        else -> when (Tab.entries[tab]) {
                            Tab.HOME -> HomeScreen(
                                vm, state,
                                onOpenGeek = { overlay = "geek" },
                                onOpenVoice = { voicePrefill = null; overlay = "voice" },
                                onOpenHud = { overlay = "hud" },
                                onOpenVehicles = { overlay = "vehicles" }
                            )

                            Tab.CONTROL -> ControlScreen(vm, state, onOpenGeek = { overlay = "geek" })
                            Tab.TRIPS -> TripsScreen(vm, state)
                            Tab.THEME -> ThemeStudioScreen(vm, state, onPreviewHud = { overlay = "hud" })
                            Tab.MINE -> MineScreen(
                                vm, state,
                                onOpenGeek = { overlay = "geek" },
                                onOpenVoice = { overlay = "voice" },
                                onOpenModels = { overlay = "models" },
                                onOpenHud = { overlay = "hud" },
                                onOpenVehicles = { overlay = "vehicles" }
                            )
                        }
                    }
                }
                if (overlay == null) {
                    BottomBar(current = tab, onSelect = { tab = it })
                }
            }

            NoticeHost(
                text = state.notice,
                onDismiss = vm::clearNotice,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 92.dp)
            )
        }
    }
}

@Composable
private fun BottomBar(current: Int, onSelect: (Int) -> Unit) {
    val t = LocalTokens.current
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(t.line))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(t.bg)
                .padding(top = 10.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Tab.entries.forEachIndexed { i, tab ->
                val on = i == current
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(i) }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    YIcon(tab.glyph, 21.dp, if (on) t.pri else t.dim, 1.8.dp)
                    Text(
                        tab.label,
                        color = if (on) t.pri else t.dim,
                        fontSize = 10.5.sp,
                        modifier = Modifier.padding(top = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun NoticeHost(text: String?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val t = LocalTokens.current
    LaunchedEffect(text) {
        if (text != null) {
            delay(2400)
            onDismiss()
        }
    }
    AnimatedVisibility(
        visible = text != null,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(t.card3)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(text ?: "", color = t.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/**
 * 权限申请封装。
 * 申请时机：进极客台连蓝牙、进语音页开麦时按需触发，不在启动时弹一堆。
 */
@Composable
fun rememberPermissionRequester(onResult: (Map<String, Boolean>) -> Unit = {}): (Array<String>) -> Unit {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result -> onResult(result) }
    return { perms -> launcher.launch(perms) }
}
