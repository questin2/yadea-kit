package com.yadea.kit.feature.control

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yadea.kit.AppViewModel
import com.yadea.kit.core.data.AppState
import com.yadea.kit.core.design.LocalTokens
import com.yadea.kit.core.design.NumberStyle
import com.yadea.kit.core.model.ControlCommand
import com.yadea.kit.core.model.ReceiptStatus
import com.yadea.kit.ui.Divider
import com.yadea.kit.ui.Glyph
import com.yadea.kit.ui.SectionHeader
import com.yadea.kit.ui.SettingRow
import com.yadea.kit.ui.YCard
import com.yadea.kit.ui.YChip
import com.yadea.kit.ui.YIcon
import com.yadea.kit.ui.YLabel
import com.yadea.kit.ui.YPill
import com.yadea.kit.ui.YSwitch

@Composable
fun ControlScreen(vm: AppViewModel, state: AppState, onOpenGeek: () -> Unit) {
    val t = LocalTokens.current
    val tel = state.telemetry

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("控车台", color = t.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "${state.activeVehicle?.displayName ?: "未选车"} · ${tel.plate}",
                    color = t.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp)
                )
            }
            Row(
                Modifier.clip(CircleShape).background(t.priDim)
                    .border(1.dp, t.priLine, CircleShape)
                    .clickable { onOpenGeek() }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(t.pri))
                Spacer(Modifier.width(6.dp))
                Text("蓝牙直连", color = t.pri, fontSize = 11.sp)
            }
        }

        // ---- 锁车大按钮 ----
        YCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(98.dp)
                        .clip(CircleShape)
                        .background(if (tel.isLocked) t.priDim else t.warmDim)
                        .border(1.dp, if (tel.isLocked) t.priLine else t.warmLine, CircleShape)
                        .clickable { vm.control(if (tel.isLocked) ControlCommand.UNLOCK else ControlCommand.LOCK) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.size(74.dp).clip(CircleShape)
                            .border(1.dp, if (tel.isLocked) t.priLine else t.warmLine, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        YIcon(
                            if (tel.isLocked) Glyph.LOCK else Glyph.UNLOCK,
                            34.dp,
                            if (tel.isLocked) t.pri else t.warm,
                            1.7.dp
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (tel.isLocked) "已锁车" else "未锁车",
                        color = t.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "边撑已收起 · 电机已断电，\n最后操作 14:32 · 手机蓝牙",
                        color = t.sub, fontSize = 11.sp, lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        YChip("设防中")
                        YChip("震动报警 开", t.warm)
                    }
                }
            }
        }

        Spacer(Modifier.height(11.dp))

        // ---- 指令四宫格 ----
        Row(Modifier.fillMaxWidth().height(76.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            QuickAction("开关机", Glyph.POWER, tel.isPoweredOn, Modifier.weight(1f)) {
                vm.control(if (tel.isPoweredOn) ControlCommand.POWER_OFF else ControlCommand.POWER_ON)
            }
            QuickAction("座桶锁", Glyph.SEAT, false, Modifier.weight(1f)) { vm.control(ControlCommand.SEAT_OPEN) }
            QuickAction("寻车响铃", Glyph.VOLUME, false, Modifier.weight(1f)) { vm.control(ControlCommand.FIND) }
            QuickAction("设防", Glyph.SHIELD, true, Modifier.weight(1f)) { vm.control(ControlCommand.ARM) }
        }
        Text(
            "开关机 / 座桶 / 寻车 / 设防 的命令名上游未公开，下发后以车辆状态变化为准；" +
                "锁车、档位、巡航、能量回收是与上游一致的已验证命令。",
            color = t.dim, fontSize = 9.sp, lineHeight = 14.sp,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp)
        )

        Spacer(Modifier.height(15.dp))

        // ---- 指令回执 ----
        SectionHeader("指令回执", "最近 ${state.receipts.size} 条 · 蓝牙优先")
        YCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                state.receipts.take(5).forEachIndexed { i, r ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(r.time, color = t.dim, fontSize = 10.5.sp, style = NumberStyle, modifier = Modifier.width(42.dp))
                        Text(r.command, color = t.text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        when (r.status) {
                            ReceiptStatus.OK -> {
                                Box(Modifier.size(5.dp).clip(CircleShape).background(t.pri))
                                Spacer(Modifier.width(5.dp))
                                Text("已执行", color = t.pri, fontSize = 10.5.sp)
                                Spacer(Modifier.width(5.dp))
                                Text("${r.costMs / 1000.0}s", color = t.dim, fontSize = 10.sp, style = NumberStyle)
                            }

                            ReceiptStatus.PENDING -> {
                                Box(Modifier.size(5.dp).clip(CircleShape).background(t.warm))
                                Spacer(Modifier.width(5.dp))
                                Text(r.note.ifBlank { "云端下发中" }, color = t.warm, fontSize = 10.5.sp)
                            }

                            ReceiptStatus.FAIL -> {
                                Box(Modifier.size(5.dp).clip(CircleShape).background(t.danger))
                                Spacer(Modifier.width(5.dp))
                                Text(r.note.ifBlank { "失败，请重试" }, color = t.danger, fontSize = 10.5.sp)
                            }
                        }
                    }
                    if (i < 4) Divider()
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 骑行设置 ----
        SectionHeader("骑行设置", "组 8 项")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            // 档位
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                YIcon(Glyph.GAUGE, 17.dp, t.sub)
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("档位", color = t.text, fontSize = 12.5.sp)
                    Text("运动模式 T 动力输出 53 km/h", color = t.dim, fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                (1..6).forEach { g ->
                    val on = tel.gear == g
                    Box(
                        Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (on) t.priDim else t.card2)
                            .border(1.dp, if (on) t.priLine else t.line, RoundedCornerShape(10.dp))
                            .clickable { vm.setGear(g) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "$g", color = if (on) t.pri else t.dim,
                            fontSize = 13.sp, style = NumberStyle
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Divider()
            SettingRow("定速巡航", "车速稳定后 3 秒激活", Glyph.CYCLE) {
                YSwitch(tel.cruiseOn) { on ->
                    vm.control(if (on) ControlCommand.CRUISE_ON else ControlCommand.CRUISE_OFF)
                }
            }
            Divider()
            SettingRow("能量回收", "松开转把时回收反向充电", Glyph.BOLT) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("关", "弱", "中", "强").forEachIndexed { i, label ->
                        val on = tel.energyRecovery == i
                        Box(
                            Modifier.clip(RoundedCornerShape(8.dp))
                                .background(if (on) t.priDim else t.card2)
                                .border(1.dp, if (on) t.priLine else t.line, RoundedCornerShape(8.dp))
                                .clickable { vm.setRecovery(i) }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(label, color = if (on) t.pri else t.dim, fontSize = 10.5.sp)
                        }
                    }
                }
            }
            Divider()
            SettingRow("TCS 防侧滑", "湿滑路面抑制后轮打滑", Glyph.TCS) {
                YSwitch(tel.tcsOn) { vm.setTcs(it) }
            }
            Divider()
            SettingRow("HDC 陡坡缓降", "下坡自动限制车速", Glyph.HDC) {
                YSwitch(tel.hdcOn) { vm.setHdc(it) }
            }
            Divider()
            SettingRow("提示音效", "默认 / 和弦 / 静音", Glyph.VOLUME) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("默认 / 和弦", color = t.sub, fontSize = 11.sp)
                    Spacer(Modifier.width(4.dp))
                    YIcon(Glyph.CHEVRON, 14.dp, t.dim)
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 安防 ----
        SectionHeader("安防", "3 项防护中")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Box(Modifier.fillMaxWidth().height(118.dp).clip(RoundedCornerShape(14.dp)).background(t.bg2)) {
                FenceCanvas(Modifier.fillMaxSize())
                Column(Modifier.align(Alignment.CenterStart).padding(start = 14.dp)) {
                    YLabel("电子围栏")
                    Text("半径 300 m", color = t.text, fontSize = 15.sp)
                    Text("驶出后推提醒 · 已停留 2 小时 18 分", color = t.sub, fontSize = 10.sp)
                }
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    SmallButton("围栏开", t.pri) { vm.notice("电子围栏已开启 · 半径 300 m") }
                    SmallButton("震动报警开", t.warm) { vm.notice("震动报警已开启") }
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 一键车检 ----
        SectionHeader("一键车检", "上次 12-08 · 1 项异常")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            val result = state.diagResult
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (0 until 2).forEach { rowIdx ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        (0 until 4).forEach { col ->
                            val idx = rowIdx * 4 + col
                            val names = listOf("电池", "电机", "控制器", "BMS", "胎压", "制动", "灯光", "传感器")
                            val item = result.getOrNull(idx)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier.size(30.dp).clip(CircleShape)
                                        .background(
                                            when {
                                                item == null -> t.card2
                                                item.ok -> t.priDim
                                                else -> t.dangerDim
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    YIcon(
                                        if (item == null) Glyph.INFO else if (item.ok) Glyph.CHECK else Glyph.CLOSE,
                                        14.dp,
                                        when {
                                            item == null -> t.dim
                                            item.ok -> t.pri
                                            else -> t.danger
                                        },
                                        2.dp
                                    )
                                }
                                Text(
                                    names[idx],
                                    color = if (item != null && !item.ok) t.danger else t.sub,
                                    fontSize = 9.5.sp,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }
                Box(
                    Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (state.diagRunning) t.card2 else t.priDim)
                        .border(1.dp, if (state.diagRunning) t.line else t.priLine, RoundedCornerShape(12.dp))
                        .clickable(enabled = !state.diagRunning) { vm.runDiagnostics() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (state.diagRunning) "车检中…" else "开始车检",
                        color = if (state.diagRunning) t.dim else t.pri,
                        fontSize = 12.5.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- OTA ----
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(t.priDim),
                    contentAlignment = Alignment.Center
                ) { YIcon(Glyph.UPDATE, 17.dp, t.pri) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("固件更新可用", color = t.text, fontSize = 12.5.sp)
                    Text("中控 v2.4.1 → v2.5.0 · 18.6 MB", color = t.dim, fontSize = 10.sp)
                }
                YPill("升级", t.pri, dot = false)
            }
        }

        Spacer(Modifier.height(11.dp))
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            SettingRow("密码解锁", "6 位数字，停车后输入即走", Glyph.KEY) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("已设置", color = t.sub, fontSize = 11.sp)
                    Spacer(Modifier.width(4.dp))
                    YIcon(Glyph.CHEVRON, 14.dp, t.dim)
                }
            }
            Divider()
            SettingRow("车辆共享", "2 位家庭成员 · 仅控车权限", Glyph.SHARE) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("2 人", color = t.text, fontSize = 11.sp)
                    Spacer(Modifier.width(4.dp))
                    YIcon(Glyph.CHEVRON, 14.dp, t.dim)
                }
            }
        }

        Spacer(Modifier.height(22.dp))
    }
}

@Composable
private fun QuickAction(
    label: String,
    glyph: Glyph,
    on: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val t = LocalTokens.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(t.card)
            .border(1.dp, t.line, RoundedCornerShape(16.dp))
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(if (on) t.priDim else t.card2)
                .border(1.dp, if (on) t.priLine else t.line2, CircleShape),
            contentAlignment = Alignment.Center
        ) { YIcon(glyph, 15.dp, if (on) t.pri else t.sub, 2.dp) }
        Text(label, color = if (on) t.pri else t.sub, fontSize = 10.5.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun SmallButton(label: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(9.dp))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.3f), RoundedCornerShape(9.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) { Text(label, color = color, fontSize = 10.sp) }
}

@Composable
private fun FenceCanvas(modifier: Modifier = Modifier) {
    val t = LocalTokens.current
    Canvas(modifier) {
        val cx = size.width * 0.72f
        val cy = size.height * 0.46f
        val r = size.minDimension * 0.30f
        drawCircle(
            t.pri.copy(alpha = 0.06f), r, Offset(cx, cy)
        )
        drawCircle(
            t.pri.copy(alpha = 0.45f), r, Offset(cx, cy),
            style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        )
        drawCircle(t.pri, 5.dp.toPx() / 2, Offset(cx, cy))
        // 网格
        for (i in 1..3) {
            val y = size.height * (i / 4f)
            drawLine(t.line, Offset(0f, y), Offset(size.width, y), 1f)
        }
        for (i in 1..4) {
            val x = size.width * (i / 5f)
            drawLine(t.line, Offset(x, 0f), Offset(x, size.height), 1f)
        }
        // 位移轨迹
        drawLine(
            t.pri.copy(alpha = 0.6f),
            Offset(size.width * 0.2f, size.height * 0.8f),
            Offset(cx, cy),
            1.4.dp.toPx(),
            StrokeCap.Round
        )
    }
}
