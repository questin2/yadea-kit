package com.yadea.kit.core.design

import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.json.JSONObject

/**
 * 自定义主题 = 在一套内置主题的骨架上做覆盖。
 *
 * 只暴露三组颜色（主题色 / 警示色 / 底色）而不是二十几个令牌，是因为
 * 其余令牌（priDim、priLine、line、card3…）都能从这三组按固定比例派生 ——
 * 让用户逐个调 20 个颜色既没人愿意做，调出来也一定不协调。
 *
 * 颜色字段为 0 表示「继承基底」，不是黑色。
 */
data class ThemeOverride(
    val id: String,
    val name: String,
    /** 骨架：tech / light / race / mech，决定布局结构与斜切 */
    val baseId: String = "tech",
    val pri: Int = 0,
    val warm: Int = 0,
    val bg: Int = 0,
    val fontId: String = "condensed",
    /** 背景图本地路径（filesDir 下），null = 用内置 */
    val bgImage: String? = null
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("base", baseId)
        .put("pri", pri)
        .put("warm", warm)
        .put("bg", bg)
        .put("font", fontId)
        .apply { bgImage?.let { put("bgImage", it) } }

    companion object {
        fun fromJson(o: JSONObject) = ThemeOverride(
            id = o.optString("id").ifBlank { "my_" + System.currentTimeMillis() },
            name = o.optString("name", "未命名主题"),
            baseId = o.optString("base", "tech"),
            pri = o.optInt("pri", 0),
            warm = o.optInt("warm", 0),
            bg = o.optInt("bg", 0),
            fontId = o.optString("font", "condensed"),
            bgImage = o.optString("bgImage").takeIf { it.isNotBlank() }
        )

        fun parse(raw: String?): List<ThemeOverride> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = org.json.JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { fromJson(it) }
                }
            }.getOrDefault(emptyList())
        }

        fun toJsonArray(list: List<ThemeOverride>): String {
            val arr = org.json.JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }
    }
}

/** 4 种数字字体。车机画面用的是 Canvas + Typeface，所以这里给的是系统族名。 */
val NumFonts: List<Pair<String, String>> = listOf(
    "condensed" to "窄体",
    "sans" to "黑体",
    "mono" to "等宽",
    "serif" to "衬线"
)

val DefaultFontId = "condensed"

private val faceCache = HashMap<String, Typeface>()

fun typefaceOf(fontId: String, bold: Boolean = true): Typeface {
    val family = when (fontId) {
        "sans" -> "sans-serif"
        "mono" -> "monospace"
        "serif" -> "serif"
        else -> "sans-serif-condensed"
    }
    val style = if (bold) Typeface.BOLD else Typeface.NORMAL
    return faceCache.getOrPut("$family-$style") { Typeface.create(family, style) }
}

// ---------------- 颜色派生 ----------------

private fun mix(a: Color, b: Color, k: Float): Color = Color(
    red = a.red + (b.red - a.red) * k,
    green = a.green + (b.green - a.green) * k,
    blue = a.blue + (b.blue - a.blue) * k,
    alpha = a.alpha + (b.alpha - a.alpha) * k
)

private val DARK_TEXT = Color(0xFFE9EFF6)
private val DARK_SUB = Color(0xFF8B98A7)
private val DARK_DIM = Color(0xFF55616E)
private val DARK_FAINT = Color(0xFF3E4A56)
private val LIGHT_TEXT = Color(0xFF0E1420)
private val LIGHT_SUB = Color(0xFF5A6676)
private val LIGHT_DIM = Color(0xFF8A95A3)
private val LIGHT_FAINT = Color(0xFFB4BDC8)

/**
 * 把覆盖项套到基底主题上。
 *
 * 底色的影响面最大：卡片、分隔线、文字全得跟着翻浅/翻深，否则深色卡片
 * 压在浅底上会糊成一片。文字色按底色亮度整组切换，不做插值 —— 插值出来的
 * 中灰文字在任何底上都不够清楚。
 */
fun ThemeTokens.withOverride(o: ThemeOverride): ThemeTokens {
    if (o.pri == 0 && o.warm == 0 && o.bg == 0 && o.fontId == fontId) {
        // 没有实际覆盖，别白算一遍
        return copy(id = o.id, name = o.name, baseId = baseId.ifEmpty { id }, custom = true)
    }
    val priC = if (o.pri != 0) Color(o.pri) else pri
    val warmC = if (o.warm != 0) Color(o.warm) else warm
    val bgC = if (o.bg != 0) Color(o.bg) else bg
    val dark = bgC.luminance() < 0.45f

    val base = this
    val bg2C = if (o.bg != 0) mix(bgC, if (dark) Color.White else Color.Black, 0.045f) else base.bg2
    val cardC = if (o.bg != 0) mix(bgC, if (dark) Color.White else Color.Black, 0.075f) else base.card
    val card2C = if (o.bg != 0) mix(bgC, if (dark) Color.White else Color.Black, 0.115f) else base.card2
    val card3C = if (o.bg != 0) mix(bgC, if (dark) Color.White else Color.Black, 0.16f) else base.card3

    val textC = if (o.bg != 0) (if (dark) DARK_TEXT else LIGHT_TEXT) else base.text
    val subC = if (o.bg != 0) (if (dark) DARK_SUB else LIGHT_SUB) else base.sub
    val dimC = if (o.bg != 0) (if (dark) DARK_DIM else LIGHT_DIM) else base.dim
    val faintC = if (o.bg != 0) (if (dark) DARK_FAINT else LIGHT_FAINT) else base.faint
    val lineC = if (o.bg != 0) {
        if (dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.08f)
    } else base.line
    val line2C = if (o.bg != 0) {
        if (dark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.14f)
    } else base.line2

    // 地图只在自绘底图时用得到；换了底色就跟着走，免得深色调色板上贴一张浅地图
    val mapC = if (o.bg != 0) bgC else base.map
    val mapRoadC = if (o.bg != 0) mix(bgC, if (dark) Color.White else Color.Black, 0.14f) else base.mapRoad
    val mapRoad2C = if (o.bg != 0) mix(bgC, if (dark) Color.White else Color.Black, 0.21f) else base.mapRoad2
    val mapBlockC = if (o.bg != 0) mix(bgC, if (dark) Color.White else Color.Black, 0.07f) else base.mapBlock
    val mapBlock2C = if (o.bg != 0) mix(bgC, if (dark) Color.White else Color.Black, 0.11f) else base.mapBlock2

    return copy(
        id = o.id,
        name = o.name,
        desc = "自定义 · 基底 ${base.name}",
        bg = bgC,
        bg2 = bg2C,
        card = cardC,
        card2 = card2C,
        card3 = card3C,
        line = lineC,
        line2 = line2C,
        pri = priC,
        priDim = priC.copy(alpha = 0.13f),
        priLine = priC.copy(alpha = 0.32f),
        warm = warmC,
        warmDim = warmC.copy(alpha = 0.13f),
        warmLine = warmC.copy(alpha = 0.34f),
        text = textC,
        sub = subC,
        dim = dimC,
        faint = faintC,
        map = mapC,
        mapRoad = mapRoadC,
        mapRoad2 = mapRoad2C,
        mapBlock = mapBlockC,
        mapBlock2 = mapBlock2C,
        isLight = !dark,
        fontId = o.fontId,
        // 二次覆盖时 base.id 已经是 my_xxx 了，得取骨架 id 本身
        baseId = base.baseId.ifEmpty { base.id },
        custom = true
    )
}

/**
 * 主题 id → 令牌。
 *
 * 先看是不是自定义主题（列表里按 id 找），找不到再当内置 id 解。
 * 内置和自定义走同一个入口，界面里不用到处判断。
 */
fun resolveTheme(id: String?, customs: List<ThemeOverride>): ThemeTokens {
    val hit = customs.firstOrNull { it.id == id }
    if (hit != null) {
        val base = AllThemes.firstOrNull { it.id == hit.baseId } ?: TechTheme
        return base.withOverride(hit)
    }
    return themeById(id)
}

/** 预设色板：点一下就换，省得做取色器 */
val PresetPrimary = listOf(
    0xFF2EE6C5.toInt(), // 青绿
    0xFF4C8DFF.toInt(), // 电蓝
    0xFFFF3B30.toInt(), // 赛车红
    0xFFE8B44A.toInt(), // 机械金
    0xFF0B9E88.toInt(), // 墨绿
    0xFFA855F7.toInt(), // 紫
    0xFFFF6B35.toInt(), // 橙
    0xFFFFFFFF.toInt()  // 纯白
)

val PresetWarn = listOf(
    0xFFFF9F45.toInt(),
    0xFFFFD60A.toInt(),
    0xFFFF2D55.toInt(),
    0xFFD9753A.toInt(),
    0xFF00C2FF.toInt()
)

val PresetBg = listOf(
    0xFF070A0F.toInt(), // 深空
    0xFF121416.toInt(), // 石墨
    0xFF0C1220.toInt(), // 藏蓝
    0xFF1A1020.toInt(), // 暗紫
    0xFFF2F4F7.toInt(), // 浅灰
    0xFFEDE6D8.toInt()  // 米白
)

/** 供 UI 显示色值用 */
fun Int.toHex(): String = String.format("#%06X", this and 0xFFFFFF)

fun Color.toHex(): String = toArgb().toHex()
