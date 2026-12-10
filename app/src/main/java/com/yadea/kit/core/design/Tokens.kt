package com.yadea.kit.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 设计令牌：与 设计稿/src/tokens.css 一一对应。
 * 四套主题只换令牌，不改布局（赛车主题额外带 -8° 斜切，用 skew 表达）。
 */
data class ThemeTokens(
    val id: String,
    val name: String,
    val desc: String,
    val bg: Color,
    val bg2: Color,
    val card: Color,
    val card2: Color,
    val card3: Color,
    val line: Color,
    val line2: Color,
    val pri: Color,
    val priDim: Color,
    val priLine: Color,
    val warm: Color,
    val warmDim: Color,
    val warmLine: Color,
    val danger: Color,
    val dangerDim: Color,
    val dangerLine: Color,
    val text: Color,
    val sub: Color,
    val dim: Color,
    val faint: Color,
    val map: Color,
    val mapRoad: Color,
    val mapRoad2: Color,
    val mapBlock: Color,
    val mapBlock2: Color,
    val mapPark: Color,
    val mapWater: Color,
    val mapPoi: Color,
    val mapCasing: Color,
    val isLight: Boolean = false,
    val skew: Float = 0f,
    /** 数字字体 id，见 NumFonts；自定义主题可换 */
    val fontId: String = "condensed",
    /**
     * 自定义主题的骨架 id（tech/light/race/mech）。
     *
     * 布局分支（拟物双表、赛车斜切）按骨架判，不能按 [id] —— 自定义主题的 id
     * 是 my_xxx，拿 id 判永远走不到 mech 分支，保存后就掉回默认布局了。
     * 内置主题留空，等价于 id。
     */
    val baseId: String = "",
    /** 是否用户自定义主题（UI 上标"我的"） */
    val custom: Boolean = false
)

val TechTheme = ThemeTokens(
    id = "tech",
    name = "深色科技",
    desc = "青绿发光 · 地图全屏",
    bg = Color(0xFF070A0F),
    bg2 = Color(0xFF0B1016),
    card = Color(0xFF0F141B),
    card2 = Color(0xFF141C26),
    card3 = Color(0xFF1A232F),
    line = Color(0x12FFFFFF),
    line2 = Color(0x21FFFFFF),
    pri = Color(0xFF2EE6C5),
    priDim = Color(0x1F2EE6C5),
    priLine = Color(0x4D2EE6C5),
    warm = Color(0xFFFF9F45),
    warmDim = Color(0x1FFF9F45),
    warmLine = Color(0x4DFF9F45),
    danger = Color(0xFFFF5A5F),
    dangerDim = Color(0x1FFF5A5F),
    dangerLine = Color(0x4DFF5A5F),
    text = Color(0xFFE9EFF6),
    sub = Color(0xFF8B98A7),
    dim = Color(0xFF55616E),
    faint = Color(0xFF3E4A56),
    map = Color(0xFF0A1118),
    mapRoad = Color(0xFF1B2530),
    mapRoad2 = Color(0xFF26323F),
    mapBlock = Color(0xFF141E29),
    mapBlock2 = Color(0xFF1A2632),
    mapPark = Color(0x3834C48C),
    mapWater = Color(0xFF103449),
    mapPoi = Color(0xFF75828F),
    mapCasing = Color(0xFF05080C)
)

val LightTheme = ThemeTokens(
    id = "light",
    name = "极简浅色",
    desc = "大留白 · 墨绿点缀",
    bg = Color(0xFFF2F4F7),
    bg2 = Color(0xFFE8ECF1),
    card = Color(0xFFFFFFFF),
    card2 = Color(0xFFF7F9FB),
    card3 = Color(0xFFEDF1F5),
    line = Color(0x14101828),
    line2 = Color(0x24101828),
    pri = Color(0xFF0B9E88),
    priDim = Color(0x1A0B9E88),
    priLine = Color(0x470B9E88),
    warm = Color(0xFFE8821A),
    warmDim = Color(0x1AE8821A),
    warmLine = Color(0x47E8821A),
    danger = Color(0xFFE5484D),
    dangerDim = Color(0x17E5484D),
    dangerLine = Color(0x47E5484D),
    text = Color(0xFF0E1420),
    sub = Color(0xFF5A6676),
    dim = Color(0xFF8A95A3),
    faint = Color(0xFFB4BDC8),
    map = Color(0xFFE9EDF1),
    mapRoad = Color(0xFFFFFFFF),
    mapRoad2 = Color(0xFFF5F7FA),
    mapBlock = Color(0xFFDBE1E8),
    mapBlock2 = Color(0xFFD2D9E1),
    mapPark = Color(0x6B6CC08C),
    mapWater = Color(0xFFC2D9EC),
    mapPoi = Color(0xFF66717F),
    mapCasing = Color(0xFFD3D9E1),
    isLight = true
)

val RaceTheme = ThemeTokens(
    id = "race",
    name = "赛车运动",
    desc = "斜切面板 · 红黄对撞",
    bg = Color(0xFF08080A),
    bg2 = Color(0xFF0E0E12),
    card = Color(0xFF131318),
    card2 = Color(0xFF1B1B22),
    card3 = Color(0xFF24242D),
    line = Color(0x14FFFFFF),
    line2 = Color(0x29FFFFFF),
    pri = Color(0xFFFF3B30),
    priDim = Color(0x24FF3B30),
    priLine = Color(0x61FF3B30),
    warm = Color(0xFFFFD60A),
    warmDim = Color(0x21FFD60A),
    warmLine = Color(0x57FFD60A),
    danger = Color(0xFFFF2D55),
    dangerDim = Color(0x24FF2D55),
    dangerLine = Color(0x5CFF2D55),
    text = Color(0xFFFFFFFF),
    sub = Color(0xFFA0A4AE),
    dim = Color(0xFF6A6E78),
    faint = Color(0xFF434650),
    map = Color(0xFF0C0C10),
    mapRoad = Color(0xFF1E1E25),
    mapRoad2 = Color(0xFF2A2A33),
    mapBlock = Color(0xFF17171D),
    mapBlock2 = Color(0xFF1D1D24),
    mapPark = Color(0x213CC88C),
    mapWater = Color(0xFF0D1620),
    mapPoi = Color(0xFF82868F),
    mapCasing = Color(0xFF050507),
    skew = -8f
)

val MechTheme = ThemeTokens(
    id = "mech",
    name = "拟物机械",
    desc = "双圆表盘 · 金属拉丝",
    bg = Color(0xFF121416),
    bg2 = Color(0xFF191C1F),
    card = Color(0xFF1E2226),
    card2 = Color(0xFF252A2F),
    card3 = Color(0xFF2E343A),
    line = Color(0x17FFFFFF),
    line2 = Color(0x2BFFFFFF),
    pri = Color(0xFFE8B44A),
    priDim = Color(0x21E8B44A),
    priLine = Color(0x57E8B44A),
    warm = Color(0xFFD9753A),
    warmDim = Color(0x21D9753A),
    warmLine = Color(0x52D9753A),
    danger = Color(0xFFE04545),
    dangerDim = Color(0x21E04545),
    dangerLine = Color(0x52E04545),
    text = Color(0xFFEDE6D8),
    sub = Color(0xFFA39A88),
    dim = Color(0xFF6E675A),
    faint = Color(0xFF4A453C),
    map = Color(0xFF16191C),
    mapRoad = Color(0xFF262B30),
    mapRoad2 = Color(0xFF343A41),
    mapBlock = Color(0xFF1E2226),
    mapBlock2 = Color(0xFF242A2F),
    mapPark = Color(0x2B7EB074),
    mapWater = Color(0xFF182229),
    mapPoi = Color(0xFF948B79),
    mapCasing = Color(0xFF0C0F11)
)

val AllThemes = listOf(TechTheme, LightTheme, RaceTheme, MechTheme)

fun themeById(id: String?): ThemeTokens = AllThemes.firstOrNull { it.id == id } ?: TechTheme

val LocalTokens = staticCompositionLocalOf { TechTheme }

@Composable
fun YadeaTheme(tokens: ThemeTokens, content: @Composable () -> Unit) {
    val scheme = if (tokens.isLight) {
        lightColorScheme(
            primary = tokens.pri,
            onPrimary = Color.White,
            background = tokens.bg,
            onBackground = tokens.text,
            surface = tokens.card,
            onSurface = tokens.text,
            surfaceVariant = tokens.card2,
            onSurfaceVariant = tokens.sub,
            outline = tokens.line2
        )
    } else {
        darkColorScheme(
            primary = tokens.pri,
            onPrimary = Color(0xFF04100D),
            background = tokens.bg,
            onBackground = tokens.text,
            surface = tokens.card,
            onSurface = tokens.text,
            surfaceVariant = tokens.card2,
            onSurfaceVariant = tokens.sub,
            outline = tokens.line2
        )
    }
    CompositionLocalProvider(LocalTokens provides tokens) {
        MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
    }
}

/** 数字统一用等宽数字特性，避免跳字 */
val NumberStyle = TextStyle(
    fontFamily = FontFamily.Default,
    fontFeatureSettings = "tnum",
    letterSpacing = (-0.4).sp,
    fontWeight = FontWeight.SemiBold
)
