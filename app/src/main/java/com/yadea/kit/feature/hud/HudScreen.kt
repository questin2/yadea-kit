package com.yadea.kit.feature.hud

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yadea.kit.AppViewModel
import com.yadea.kit.R
import com.yadea.kit.core.data.AppState
import com.yadea.kit.core.design.AllThemes
import com.yadea.kit.core.design.LocalTokens
import com.yadea.kit.core.design.resolveTheme
import com.yadea.kit.core.model.PushStat
import com.yadea.kit.hud.HudRenderer
import com.yadea.kit.ui.Glyph
import com.yadea.kit.ui.SectionHeader
import com.yadea.kit.ui.Segmented
import com.yadea.kit.ui.YCard
import com.yadea.kit.ui.YChip
import com.yadea.kit.ui.YIcon
import com.yadea.kit.ui.YSwitch
import java.io.ByteArrayOutputStream

@Composable
fun HudScreen(vm: AppViewModel, state: AppState, onBack: () -> Unit) {
    val t = LocalTokens.current
    val ctx = LocalContext.current
    val wall: Bitmap? = remember {
        try {
            BitmapFactory.decodeResource(ctx.resources, R.drawable.wall_city)
        } catch (_: Throwable) {
            null
        }
    }

    // 进 HUD 就拉一张真实底座图；没有停车点/没配 key 时内部会直接返回，不影响自绘底图
    LaunchedEffect(Unit) { vm.loadBasemap() }

    // state.basemap 必须在 key 里，否则底图到了画面不重绘
    val bitmap = remember(
        state.themeId, state.hud, state.telemetry,
        state.link.framesPerSec, state.basemap, state.basemapAt
    ) {
        HudRenderer.render(resolveTheme(state.themeId, state.customThemes), state, wall, state.basemap)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(t.card)
                    .border(1.dp, t.line2, CircleShape).clickable { onBack() },
                contentAlignment = Alignment.Center
            ) { YIcon(Glyph.CHEVRON, 16.dp, t.text) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("车机屏", color = t.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("1280×640 · 手机渲染后推图", color = t.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
            }
            YChip("${state.link.framesPerSec} fps", t.pri)
        }

        // ---- 画面 ----
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f)
                .clip(RoundedCornerShape(16.dp))
                .background(t.bg2)
                .border(1.dp, t.line2, RoundedCornerShape(16.dp))
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "车机画面",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Segmented(
                listOf("导航态", "停靠态"),
                if (state.hud.mode == "nav") 0 else 1,
                { vm.updateHud { h -> h.copy(mode = if (it == 0) "nav" else "dock") } }
            )
            Spacer(Modifier.weight(1f))
            Text("主题", color = t.dim, fontSize = 10.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AllThemes.forEach { theme ->
                val on = theme.id == state.themeId
                Box(
                    Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(9.dp))
                        .background(if (on) theme.pri.copy(alpha = 0.16f) else t.card2)
                        .border(1.dp, if (on) theme.pri.copy(alpha = 0.5f) else t.line, RoundedCornerShape(9.dp))
                        .clickable { vm.setTheme(theme.id) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        theme.name,
                        color = if (on) theme.pri else t.dim,
                        fontSize = 9.5.sp,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 推图 ----
        SectionHeader("推图链路", "照官方链路做：View → Bitmap → 压缩 → 下发")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBox(Modifier.weight(1f), "帧率", "${state.link.framesPerSec}", "fps")
                StatBox(
                    Modifier.weight(1f), "压缩后",
                    state.lastPush?.let { "${it.bytes / 1024}" } ?: "—", "KB"
                )
                StatBox(
                    Modifier.weight(1f), "压缩耗时",
                    state.lastPush?.let { "${it.ms}" } ?: "—", "ms"
                )
            }
            Spacer(Modifier.height(12.dp))
            val rgb565 = (1280 * 640 * 2) / 1024
            Text(
                "原始 RGB565 约 ${rgb565} KB/帧；JPEG q75 压后是实际走 BLE 的包体。",
                color = t.dim, fontSize = 9.5.sp, lineHeight = 15.sp
            )
            Spacer(Modifier.height(10.dp))
            // 持续推图开关：开启后由仓库后台按帧率渲染落盘，不依赖本页可见
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("持续推图", color = t.text, fontSize = 12.sp)
                    Text(
                        if (state.pushEnabled) "运行中 · ${state.pushFps}fps · 写 cache/hud/frame.jpg"
                        else "关闭 · 开启后模块才能持续取到新帧",
                        color = t.dim, fontSize = 9.5.sp
                    )
                }
                YSwitch(state.pushEnabled, onChange = { vm.setPush(it, state.pushFps) })
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(2, 8, 15, 20).forEach { fps ->
                    val on = state.pushFps == fps
                    Box(
                        Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(9.dp))
                            .background(if (on) t.priDim else t.card2)
                            .border(1.dp, if (on) t.priLine else t.line, RoundedCornerShape(9.dp))
                            .clickable { vm.setPushFps(fps) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${fps}fps",
                            color = if (on) t.pri else t.sub, fontSize = 10.5.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(13.dp))
                    .background(t.priDim).border(1.dp, t.priLine, RoundedCornerShape(13.dp))
                    .clickable {
                        val stat = vm.pushOnce()
                        if (stat == null) {
                            vm.notice("合成失败")
                        } else {
                            vm.notice(
                                "已落盘 1280×640 · JPEG ${stat.bytes / 1024} KB · ${stat.ms}ms" +
                                    "（缓存 cache/hud/frame.jpg，等模块来取）"
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    YIcon(Glyph.SEND, 15.dp, t.pri, 2.dp)
                    Spacer(Modifier.width(7.dp))
                    Text("合成一帧并落盘", color = t.pri, fontSize = 12.5.sp)
                }
            }
            if (state.lastPush != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "上次：${state.lastPush!!.width}×${state.lastPush!!.height} · ${state.lastPush!!.bytes} B · ${state.lastPush!!.ms} ms",
                    color = t.dim, fontSize = 9.5.sp
                )
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 分级策略 ----
        SectionHeader("自适应帧率", "按车速 + 画面变化量")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            FrameRow("静止 / 红灯", "2 fps", "车速 = 0 且 16×16 网格差分 < 5%", t.dim)
            FrameRow("巡航", "8 fps", "车速 > 0，转向距离 > 300 m", t.pri)
            FrameRow("路口 / 转弯", "15–20 fps", "距转向点 < 300 m 或在放大图区域", t.warm)
            Spacer(Modifier.height(4.dp))
            Text(
                "当前 ${if (state.riding) "模拟骑行中" else "停靠态"} → ${state.link.framesPerSec} fps，由数据仓库按状态计算。",
                color = t.dim, fontSize = 9.5.sp
            )
        }

        Spacer(Modifier.height(15.dp))

        // ---- 传图参数 ----
        SectionHeader("传输参数", "BLE 通道")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            ParamRow("分辨率", "1280 × 640（已确认）")
            ParamRow("MTU", "协商 517，分片按 MTU-3 切")
            ParamRow("格式", "优先 RGB565，画质不足再 JPEG q75")
            ParamRow("增量", "8×8 分块 hash，只传变化区块")
            ParamRow("背压", "队列 > 2 帧丢最旧，宁掉帧不延迟")
            ParamRow("WiFi 通道", "wifi.a.L / wifi.a.P（官方整图通道）")
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(t.warmDim).padding(10.dp)
            ) {
                Text(
                    "真发还需要实车验证 P0：外部 App 能否直接调官方传图通道。没验通之前，这里只做压缩与体积统计，不伪造发送成功。",
                    color = t.warm, fontSize = 9.5.sp, lineHeight = 15.sp
                )
            }
        }

        Spacer(Modifier.height(22.dp))
    }
}

@Composable
private fun StatBox(modifier: Modifier, label: String, value: String, unit: String) {
    val t = LocalTokens.current
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(t.card2).padding(10.dp)
    ) {
        Text(label, color = t.dim, fontSize = 9.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = t.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(unit, color = t.sub, fontSize = 9.sp, modifier = Modifier.padding(start = 2.dp, bottom = 2.dp))
        }
    }
}

@Composable
private fun FrameRow(label: String, fps: String, desc: String, color: androidx.compose.ui.graphics.Color) {
    val t = LocalTokens.current
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = t.text, fontSize = 11.5.sp)
            Text(desc, color = t.dim, fontSize = 9.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Text(fps, color = color, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ParamRow(k: String, v: String) {
    val t = LocalTokens.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(k, color = t.dim, fontSize = 10.sp, modifier = Modifier.width(72.dp))
        Text(v, color = t.sub, fontSize = 10.sp)
    }
}
