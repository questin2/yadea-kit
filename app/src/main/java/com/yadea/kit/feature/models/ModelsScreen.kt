package com.yadea.kit.feature.models

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yadea.kit.AppViewModel
import com.yadea.kit.core.data.AppState
import com.yadea.kit.core.design.LocalTokens
import com.yadea.kit.core.design.NumberStyle
import com.yadea.kit.core.model.Seed
import com.yadea.kit.core.model.VehicleModelCfg
import com.yadea.kit.ui.Divider
import com.yadea.kit.ui.Glyph
import com.yadea.kit.ui.ProgressRing
import com.yadea.kit.ui.SectionHeader
import com.yadea.kit.ui.YCard
import com.yadea.kit.ui.YChip
import com.yadea.kit.ui.YIcon
import com.yadea.kit.ui.YLabel

@Composable
fun ModelsScreen(vm: AppViewModel, state: AppState, onBack: () -> Unit) {
    val t = LocalTokens.current
    val current = Seed.models.firstOrNull { it.id == state.modelId } ?: Seed.models.first()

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
                Text("车型适配", color = t.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("配置驱动 · 新增车型只加一条数据", color = t.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
            }
            YChip("${Seed.models.size} 台", t.pri)
        }

        // ---- 当前车型 ----
        YCard(Modifier.fillMaxWidth(), padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressRing(
                    progress = current.adapt / current.total.toFloat(),
                    size = 66.dp,
                    stroke = 6.dp
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${current.adapt}", color = t.pri, fontSize = 16.sp, style = NumberStyle)
                        Text("/${current.total}", color = t.dim, fontSize = 8.5.sp)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(current.name, color = t.text, fontSize = 15.sp)
                        if (current.base) {
                            Spacer(Modifier.width(6.dp))
                            YChip("基准车", t.pri)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("车机屏 ${current.screen}", color = t.sub, fontSize = 10.5.sp)
                    Text("协议 ${current.protocol} · ${current.note}", color = t.dim, fontSize = 9.5.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Divider()
            Spacer(Modifier.height(10.dp))
            Text(
                "适配度 = 已确认字段 / 全量 24 项。未确认字段会在极客台标「待验证」，不会硬编成默认值。",
                color = t.dim, fontSize = 9.5.sp, lineHeight = 15.sp
            )
            state.activeVehicle?.let { v ->
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(t.card2).padding(10.dp)
                ) {
                    Text(
                        "账号车辆 ${v.displayName} 已自动匹配 ${v.modelName} 的字段映射；手动换车型只影响本机界面。",
                        color = t.sub, fontSize = 9.5.sp, lineHeight = 15.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 分辨率 ----
        SectionHeader("车机分辨率", "排版按分辨率算")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Seed.resolutions.forEach { r ->
                val on = state.resolution == r
                Box(
                    Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (on) t.priDim else t.card2)
                        .border(1.dp, if (on) t.priLine else t.line, RoundedCornerShape(10.dp))
                        .clickable { vm.setResolution(r) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(r, color = if (on) t.pri else t.dim, fontSize = 9.5.sp, maxLines = 1)
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 车型库 ----
        SectionHeader("车型库", "同平台雅迪电摩")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Seed.models.forEach { m ->
                ModelRow(
                    m = m,
                    selected = m.id == state.modelId,
                    onClick = { vm.setModel(m.id) }
                )
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 说明 ----
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Text("未知车型怎么办", color = t.text, fontSize = 12.5.sp)
            Spacer(Modifier.height(7.dp))
            Text(
                "极客台开「协议日志」→ 连一次车 → 导出日志 → 按日志补字段映射。\n" +
                    "字段映射集中在 core/model 里，新增车型不用改界面代码。",
                color = t.sub, fontSize = 10.sp, lineHeight = 16.sp
            )
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp))
                    .background(t.card2).border(1.dp, t.line2, RoundedCornerShape(12.dp))
                    .clickable { vm.notice("日志导出：跑一次连接后，把 geek 日志导出成 json（待实现文件导出）") },
                contentAlignment = Alignment.Center
            ) { Text("导出协议日志", color = t.text, fontSize = 11.5.sp) }
        }

        Spacer(Modifier.height(15.dp))

        YCard(Modifier.fillMaxWidth(), padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(t.priDim), contentAlignment = Alignment.Center) {
                    YIcon(Glyph.PLUS, 16.dp, t.pri)
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("提交你的车型", color = t.text, fontSize = 12.5.sp)
                    Text("有同平台车？连一次导日志，我把它加进车型库", color = t.dim, fontSize = 9.5.sp)
                }
            }
        }

        Spacer(Modifier.height(22.dp))
    }
}

@Composable
private fun ModelRow(m: VehicleModelCfg, selected: Boolean, onClick: () -> Unit) {
    val t = LocalTokens.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
            .background(if (selected) t.card3 else t.card)
            .border(1.dp, if (selected) t.priLine else t.line, RoundedCornerShape(15.dp))
            .clickable { onClick() }
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.name, color = t.text, fontSize = 12.5.sp)
                if (!m.verified) {
                    Spacer(Modifier.width(6.dp))
                    YChip("未验证", t.warm)
                }
            }
            Text(
                "${m.screen} · ${m.protocol} · ${m.note}",
                color = t.dim, fontSize = 9.5.sp, modifier = Modifier.padding(top = 3.dp)
            )
            Spacer(Modifier.height(7.dp))
            Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(t.card3)) {
                Box(
                    Modifier.fillMaxWidth(m.adapt / m.total.toFloat()).height(3.dp)
                        .clip(CircleShape).background(if (selected) t.pri else t.sub)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text("${m.adapt}/${m.total}", color = if (selected) t.pri else t.sub, fontSize = 11.5.sp, style = NumberStyle)
            Text("适配", color = t.dim, fontSize = 8.5.sp)
        }
    }
}
