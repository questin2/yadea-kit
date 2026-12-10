package com.yadea.kit.feature.theme

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.yadea.kit.AppViewModel
import com.yadea.kit.R
import com.yadea.kit.core.data.AppState
import com.yadea.kit.core.design.AllThemes
import com.yadea.kit.core.design.LocalTokens
import com.yadea.kit.core.design.NumFonts
import com.yadea.kit.core.design.PresetBg
import com.yadea.kit.core.design.PresetPrimary
import com.yadea.kit.core.design.PresetWarn
import com.yadea.kit.core.design.ThemeOverride
import com.yadea.kit.core.design.resolveTheme
import com.yadea.kit.core.design.withOverride
import com.yadea.kit.core.model.HudWidget
import com.yadea.kit.hud.HudRenderer
import com.yadea.kit.ui.Divider
import com.yadea.kit.ui.Glyph
import com.yadea.kit.ui.SectionHeader
import com.yadea.kit.ui.Segmented
import com.yadea.kit.ui.YCard
import com.yadea.kit.ui.YIcon
import com.yadea.kit.ui.YSwitch
import java.io.File

/**
 * 主题工坊。
 *
 * 编辑模型：先在草稿（[draft]）上改，预览直接吃草稿，点「保存」才落成
 * 「我的主题」并应用。这样调坏了退出就行，不会把当前主题弄脏。
 *
 * 草稿只存三组颜色 + 字体，其余令牌在 ThemeOverride.withOverride 里派生 ——
 * 和保存出去的主题完全同构，所以预览所见即导出所得。
 */
@Composable
fun ThemeStudioScreen(vm: AppViewModel, state: AppState, onPreviewHud: () -> Unit) {
    val t = LocalTokens.current
    val ctx = LocalContext.current
    val wall: Bitmap? = remember {
        try {
            BitmapFactory.decodeResource(ctx.resources, R.drawable.wall_city)
        } catch (_: Throwable) {
            null
        }
    }

    val applied = remember(state.themeId, state.customThemes) {
        resolveTheme(state.themeId, state.customThemes)
    }
    val appliedOverride = state.customThemes.firstOrNull { it.id == state.themeId }

    // 草稿：换主题时重建，平时自己改自己的
    var draft by remember(state.themeId, state.customThemes) {
        mutableStateOf(
            ThemeOverride(
                id = "draft",
                name = applied.name,
                baseId = appliedOverride?.baseId ?: state.themeId,
                pri = applied.pri.toArgb(),
                warm = applied.warm.toArgb(),
                bg = applied.bg.toArgb(),
                fontId = applied.fontId
            )
        )
    }

    val previewTheme = remember(draft, applied) { applied.withOverride(draft.copy(id = applied.id)) }
    val preview = remember(previewTheme, state.hud, state.telemetry.soc, state.telemetry.speedKmh) {
        HudRenderer.render(previewTheme, state, wall, state.basemap)
    }

    // 删除要点两次 —— 刚才自己就误触过一次，主题直接没了
    var pendingDelete by remember { mutableStateOf<String?>(null) }

    // ---- 选图 / 选视频 / 导入主题包 ----
    var wantVideo by remember { mutableStateOf(false) }
    val pickBg = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importBackground(uri, wantVideo)
    }
    val pickPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importTheme(uri)
    }

    fun sharePack(file: File) {
        try {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(send, "分享主题包"))
        } catch (e: Throwable) {
            vm.notice("分享失败：${e.message}")
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("主题工坊", color = t.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "实时预览 · 4 套内置 + 我的主题 · 四层自定义",
                    color = t.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp)
                )
            }
            Box(
                Modifier.clip(CircleShape).background(t.card2).border(1.dp, t.line, CircleShape)
                    .clickable { onPreviewHud() }
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) { Text("全屏预览", color = t.sub, fontSize = 11.sp) }
        }

        // ---- 实时预览 ----
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, t.line, RoundedCornerShape(18.dp))
        ) {
            Image(
                bitmap = preview.asImageBitmap(),
                contentDescription = "车机预览",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("1280×640 · 车机比例 2:1", color = t.dim, fontSize = 9.5.sp)
            Text(
                if (previewTheme.custom) "草稿预览 · 未保存" else "改动即时生效",
                color = if (previewTheme.custom) t.warm else t.pri,
                fontSize = 9.5.sp
            )
        }

        Spacer(Modifier.height(15.dp))

        // ---- 内置主题 ----
        SectionHeader("内置主题", "结构不同，不只是换色")
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            AllThemes.forEach { theme ->
                val on = theme.id == state.themeId
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (on) t.card3 else t.card)
                        .border(1.dp, if (on) theme.pri.copy(alpha = 0.5f) else t.line, RoundedCornerShape(16.dp))
                        .clickable { vm.setTheme(theme.id) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(Modifier.clip(RoundedCornerShape(9.dp)).width(52.dp).height(34.dp)) {
                        Box(Modifier.weight(1f).fillMaxSize().background(theme.bg))
                        Box(Modifier.weight(1f).fillMaxSize().background(theme.pri))
                        Box(Modifier.weight(1f).fillMaxSize().background(theme.warm))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(theme.name, color = t.text, fontSize = 12.5.sp)
                        Text(theme.desc, color = t.dim, fontSize = 9.5.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    SelectionMark(on, theme.pri)
                }
            }
        }

        // ---- 我的主题 ----
        if (state.customThemes.isNotEmpty()) {
            Spacer(Modifier.height(15.dp))
            SectionHeader("我的主题", "${state.customThemes.size} 套 · 可导出分享")
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                state.customThemes.forEach { o ->
                    val on = o.id == state.themeId
                    val tok = remember(o, state.customThemes) { resolveTheme(o.id, state.customThemes) }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(if (on) t.card3 else t.card)
                            .border(1.dp, if (on) tok.pri.copy(alpha = 0.5f) else t.line, RoundedCornerShape(16.dp))
                            .clickable { vm.setTheme(o.id) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(Modifier.clip(RoundedCornerShape(9.dp)).width(42.dp).height(30.dp)) {
                            Box(Modifier.weight(1f).fillMaxSize().background(tok.bg))
                            Box(Modifier.weight(1f).fillMaxSize().background(tok.pri))
                            Box(Modifier.weight(1f).fillMaxSize().background(tok.warm))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(o.name, color = t.text, fontSize = 12.sp)
                            Text(
                                "基底 ${AllThemes.firstOrNull { it.id == o.baseId }?.name ?: o.baseId} · " +
                                    (NumFonts.firstOrNull { it.first == o.fontId }?.second ?: ""),
                                color = t.dim, fontSize = 9.sp,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        MiniAction("导出") { vm.exportTheme(o.id)?.let { f -> sharePack(f) } }
                        Spacer(Modifier.width(6.dp))
                        val confirming = pendingDelete == o.id
                        MiniAction(if (confirming) "确认删除" else "删除", danger = true) {
                            if (confirming) {
                                pendingDelete = null
                                vm.deleteTheme(o.id)
                            } else {
                                pendingDelete = o.id
                                vm.notice("再点一次「确认删除」")
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 第一层：背景 ----
        SectionHeader("背景层", "停靠态生效 · 自动裁到 1280×640")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackgroundThumb(
                    label = "城市夜景", id = "city", current = state.hud.background,
                    modifier = Modifier.weight(1f),
                    drawable = R.drawable.wall_city
                ) { vm.updateHud { h -> h.copy(background = "city") } }
                BackgroundThumb(
                    label = "纯色", id = "none", current = state.hud.background,
                    modifier = Modifier.weight(1f)
                ) { vm.updateHud { h -> h.copy(background = "none") } }
                BackgroundThumb(
                    label = if (state.hud.bgImage != null) "我的图" else "自选",
                    id = "image", current = state.hud.background,
                    modifier = Modifier.weight(1f),
                    bitmap = state.hud.bgImage?.let { p ->
                        runCatching { BitmapFactory.decodeFile(p) }.getOrNull()
                    }
                ) {
                    wantVideo = false
                    pickBg.launch(arrayOf("image/*"))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton("选图片") {
                    wantVideo = false
                    pickBg.launch(arrayOf("image/*"))
                }
                SmallButton("视频取首帧") {
                    wantVideo = true
                    pickBg.launch(arrayOf("video/*"))
                }
                if (state.hud.bgImage != null) {
                    SmallButton("清除", danger = true) { vm.clearBackgroundImage() }
                }
            }
            Text(
                "车机画面是一张位图，播不了视频，所以视频只取第一帧。",
                color = t.dim, fontSize = 9.sp, modifier = Modifier.padding(top = 8.dp)
            )

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("遮罩强度", color = t.sub, fontSize = 11.sp, modifier = Modifier.width(70.dp))
                StepButton("-") {
                    vm.updateHud { h -> h.copy(dim = (h.dim - 0.1f).coerceIn(0f, 1f)) }
                }
                Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(t.card3)) {
                    Box(
                        Modifier.fillMaxWidth(state.hud.dim.coerceIn(0f, 1f)).height(5.dp)
                            .clip(CircleShape).background(t.pri)
                    )
                }
                StepButton("+") {
                    vm.updateHud { h -> h.copy(dim = (h.dim + 0.1f).coerceIn(0f, 1f)) }
                }
                Text(
                    "${(state.hud.dim * 100).toInt()}%",
                    color = t.text, fontSize = 10.5.sp, modifier = Modifier.width(38.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("字号缩放", color = t.sub, fontSize = 11.sp, modifier = Modifier.width(70.dp))
                StepButton("-") {
                    vm.updateHud { h -> h.copy(fontScale = (h.fontScale - 0.1f).coerceIn(0.8f, 1.4f)) }
                }
                Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(t.card3)) {
                    Box(
                        Modifier.fillMaxWidth(((state.hud.fontScale - 0.8f) / 0.6f)).height(5.dp)
                            .clip(CircleShape).background(t.pri)
                    )
                }
                StepButton("+") {
                    vm.updateHud { h -> h.copy(fontScale = (h.fontScale + 0.1f).coerceIn(0.8f, 1.4f)) }
                }
                Text(
                    "${(state.hud.fontScale * 100).toInt()}%",
                    color = t.text, fontSize = 10.5.sp, modifier = Modifier.width(38.dp)
                )
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 第二层：布局与组件 ----
        SectionHeader("布局与组件", "${HudWidget.entries.size} 个组件独立开关")
        YCard(Modifier.fillMaxWidth(), padding = 4.dp) {
            Column(Modifier.padding(horizontal = 12.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("画面模式", color = t.text, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                    Segmented(
                        listOf("导航", "停靠"),
                        if (state.hud.mode == "nav") 0 else 1,
                        { vm.updateHud { h -> h.copy(mode = if (it == 0) "nav" else "dock") } }
                    )
                }
                HudWidget.entries.forEach { w ->
                    Divider()
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(w.label, color = t.text, fontSize = 12.sp)
                            Text(
                                w.hint, color = t.dim, fontSize = 9.sp,
                                modifier = Modifier.padding(top = 1.dp)
                            )
                        }
                        YSwitch(state.hud.isOn(w), onChange = { v -> vm.updateHud { h -> h.with(w, v) } })
                    }
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 第三层：配色与字体 ----
        SectionHeader("配色与字体", "选色板 · 其余令牌自动派生")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            SwatchRow(
                label = "主题色",
                selected = if (draft.pri == 0) null else Color(draft.pri),
                presets = PresetPrimary,
                onPick = { draft = draft.copy(pri = it) },
                onFollow = { draft = draft.copy(pri = 0) }
            )
            Spacer(Modifier.height(10.dp))
            SwatchRow(
                label = "警示色",
                selected = if (draft.warm == 0) null else Color(draft.warm),
                presets = PresetWarn,
                onPick = { draft = draft.copy(warm = it) },
                onFollow = { draft = draft.copy(warm = 0) }
            )
            Spacer(Modifier.height(10.dp))
            SwatchRow(
                label = "底色",
                selected = if (draft.bg == 0) null else Color(draft.bg),
                presets = PresetBg,
                onPick = { draft = draft.copy(bg = it) },
                onFollow = { draft = draft.copy(bg = 0) }
            )

            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("数字字体", color = t.sub, fontSize = 11.sp, modifier = Modifier.width(70.dp))
                Segmented(
                    NumFonts.map { it.second },
                    NumFonts.indexOfFirst { it.first == draft.fontId }.coerceAtLeast(0),
                    { idx -> draft = draft.copy(fontId = NumFonts[idx].first) }
                )
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton("保存为我的主题") {
                    vm.saveTheme(
                        draft.copy(
                            id = "my_" + System.currentTimeMillis(),
                            name = "我的主题 ${state.customThemes.size + 1}"
                        )
                    )
                }
                if (draft.pri != 0 || draft.warm != 0 || draft.bg != 0) {
                    SmallButton("还原跟随基底", danger = true) {
                        draft = draft.copy(pri = 0, warm = 0, bg = 0)
                    }
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 第四层：主题包 ----
        SectionHeader("主题包", ".yadea-theme · zip（theme.json + 背景图）")
        YCard(Modifier.fillMaxWidth(), padding = 4.dp) {
            Column(Modifier.padding(horizontal = 12.dp)) {
                PackRow(
                    title = "导入主题包",
                    sub = "从文件管理器选 .yadea-theme",
                    icon = Glyph.SHARE
                ) { pickPack.launch(arrayOf("*/*")) }
                Divider()
                PackRow(
                    title = "导出当前主题",
                    sub = if (appliedOverride == null) "内置主题不能直接导出，先保存为我的主题" else "分享给同车型车主",
                    icon = Glyph.SEND,
                    enabled = appliedOverride != null
                ) {
                    appliedOverride?.let { o -> vm.exportTheme(o.id)?.let { f -> sharePack(f) } }
                }
            }
        }

        Spacer(Modifier.height(22.dp))
    }
}

// ---------------- 局部组件 ----------------

@Composable
private fun SelectionMark(on: Boolean, color: Color) {
    val t = LocalTokens.current
    if (on) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            YIcon(Glyph.CHECK, 12.dp, Color(0xFF070A0F), 2.4.dp)
        }
    } else {
        Box(Modifier.size(20.dp).clip(CircleShape).border(1.dp, t.line2, CircleShape))
    }
}

@Composable
private fun MiniAction(label: String, danger: Boolean = false, onClick: () -> Unit) {
    val t = LocalTokens.current
    Box(
        Modifier.clip(RoundedCornerShape(9.dp))
            .background(if (danger) t.card2 else t.card3)
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(label, color = if (danger) t.danger else t.sub, fontSize = 9.5.sp)
    }
}

@Composable
private fun SmallButton(label: String, danger: Boolean = false, onClick: () -> Unit) {
    val t = LocalTokens.current
    Box(
        Modifier.clip(RoundedCornerShape(11.dp))
            .background(if (danger) t.card2 else t.priDim)
            .border(1.dp, if (danger) t.line2 else t.priLine, RoundedCornerShape(11.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, color = if (danger) t.sub else t.pri, fontSize = 10.5.sp)
    }
}

@Composable
private fun PackRow(
    title: String,
    sub: String,
    icon: Glyph,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val t = LocalTokens.current
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(if (enabled) t.priDim else t.card2),
            contentAlignment = Alignment.Center
        ) {
            YIcon(icon, 15.dp, if (enabled) t.pri else t.dim)
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) t.text else t.dim, fontSize = 12.5.sp)
            Text(sub, color = t.dim, fontSize = 9.5.sp, modifier = Modifier.padding(top = 2.dp))
        }
        YIcon(Glyph.CHEVRON, 15.dp, t.dim)
    }
}

@Composable
private fun SwatchRow(
    label: String,
    selected: Color?,
    presets: List<Int>,
    onPick: (Int) -> Unit,
    onFollow: () -> Unit
) {
    val t = LocalTokens.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = t.sub, fontSize = 11.sp, modifier = Modifier.width(70.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                presets.forEach { argb ->
                    val c = Color(argb)
                    val on = selected != null && selected.toArgb() == argb
                    Box(
                        Modifier.size(22.dp).clip(CircleShape).background(c)
                            .border(if (on) 2.dp else 1.dp, if (on) t.text else t.line2, CircleShape)
                            .clickable { onPick(argb) }
                    )
                }
            }
        }
        if (selected != null) {
            Box(
                Modifier.padding(top = 4.dp, start = 70.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onFollow() }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text("跟随基底", color = t.dim, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    val t = LocalTokens.current
    Box(
        Modifier.size(26.dp).clip(CircleShape).background(t.card2)
            .border(1.dp, t.line2, CircleShape).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { Text(label, color = t.text, fontSize = 13.sp) }
}

/** 背景缩略图：内置图走 drawable，用户导入的图走 bitmap */
@Composable
private fun BackgroundThumb(
    label: String,
    id: String,
    current: String,
    modifier: Modifier = Modifier,
    drawable: Int? = null,
    bitmap: Bitmap? = null,
    onClick: () -> Unit
) {
    val t = LocalTokens.current
    val on = current == id
    Box(
        modifier.height(62.dp).clip(RoundedCornerShape(12.dp))
            .border(if (on) 1.5.dp else 1.dp, if (on) t.pri else t.line, RoundedCornerShape(12.dp))
            .clickable { onClick() }
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            drawable != null -> Image(
                painter = painterResource(drawable),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            else -> Box(Modifier.fillMaxSize().background(t.bg2))
        }
        if (bitmap != null || drawable != null) {
            Box(Modifier.fillMaxSize().background(t.bg.copy(alpha = 0.32f)))
        }
        Text(
            label,
            color = t.text,
            fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(7.dp)
        )
        if (on) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(6.dp)
                    .clip(CircleShape).background(t.pri)
            )
        }
    }
}
