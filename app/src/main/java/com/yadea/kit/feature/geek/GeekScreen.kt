package com.yadea.kit.feature.geek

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yadea.kit.AppViewModel
import com.yadea.kit.core.data.AppState
import com.yadea.kit.core.design.LocalTokens
import com.yadea.kit.core.design.NumberStyle
import com.yadea.kit.core.model.ControlCommand
import com.yadea.kit.core.model.LogLevel
import com.yadea.kit.core.model.SenderCommands
import com.yadea.kit.ui.Divider
import com.yadea.kit.ui.Glyph
import com.yadea.kit.ui.SectionHeader
import com.yadea.kit.ui.YCard
import com.yadea.kit.ui.YChip
import com.yadea.kit.ui.YIcon
import com.yadea.kit.ui.YLabel

@Composable
fun GeekScreen(vm: AppViewModel, state: AppState, onBack: () -> Unit) {
    val t = LocalTokens.current
    val tel = state.telemetry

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
                Text("极客台", color = t.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("端口日志 · 实时字段 · 指令下发", color = t.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
            }
            Row(
                Modifier.clip(CircleShape).background(t.card2).border(1.dp, t.line, CircleShape)
                    .clickable { vm.requestRefresh() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                YIcon(Glyph.REFRESH, 13.dp, t.sub)
                Spacer(Modifier.width(5.dp))
                Text("刷新", color = t.sub, fontSize = 11.sp)
            }
        }

        // ---- 双通道 ----
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ChannelCard(
                Modifier.weight(1f),
                title = "蓝牙",
                connected = state.link.connected,
                metrics = listOf(
                    "RSSI" to "${state.link.rssi} dBm",
                    "延迟" to "${state.link.latencyMs} ms",
                    "已传帧" to "${state.link.packets}",
                    "MTU" to "${state.link.mtu}"
                ),
                onClick = {
                    if (state.bleBound) vm.disconnectBle() else vm.connectBle()
                }
            )
            ChannelCard(
                Modifier.weight(1f),
                title = "云端",
                connected = state.link.cloudOnline,
                metrics = listOf(
                    "会话" to "已轮询",
                    "延迟" to "${state.link.cloudLatencyMs} ms",
                    "上次同步" to "${state.link.cloudLastSyncSec}s 前",
                    "包数" to "${state.link.cloudPackets}"
                ),
                onClick = { vm.notice("云端通道：30 s 轮询 · 会顶掉官方 App 登录") }
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallToggle("模拟骑行（验证帧率）", state.riding) { vm.toggleRide() }
            SmallToggle("强制 20 fps", state.link.framesPerSec > 15) { vm.notice("帧率由车速与画面变化量决定，不能强制") }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 实时字段 ----
        SectionHeader("实时字段", "Typicode · 18 项 · 6 Hz")
        YCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text("字段", color = t.dim, fontSize = 9.5.sp, modifier = Modifier.weight(1.3f))
                    Text("值", color = t.dim, fontSize = 9.5.sp, modifier = Modifier.weight(0.9f))
                    Text("单位", color = t.dim, fontSize = 9.5.sp, modifier = Modifier.width(44.dp))
                    Text("来源", color = t.dim, fontSize = 9.5.sp, modifier = Modifier.width(44.dp))
                }
                Divider()
                val source = if (state.realtimeDelivered) "实时" else "蓝牙"
                val fields = listOf(
                    Field("currentSpeed×10", "${(tel.speedKmh * 10).toInt()}", "0.1km/h", source),
                    Field("packElectricitySoc", "${tel.soc}", "%", source),
                    Field("totalBatteryVoltage", String.format("%.1f", tel.voltage), "V", source),
                    Field("totalBatteryElectricity", String.format("%.2f", tel.currentA), "A", source),
                    Field("remainingMileage", "${tel.rangeKm.toInt()}", "km", source),
                    Field("currentOdoValue", String.format("%.1f", tel.odoKm), "km", source),
                    Field("maxMileagePerCurrentMoment", "${tel.rangeKm.toInt()}", "km", "云端"),
                    Field("parkingStatus", "${tel.parkingStatus}", "0/1", source),
                    Field("onOffStatus", "${tel.onOffStatus}", "11=开", source),
                    Field("cruiseControl", if (tel.cruiseOn) "1" else "0", "布尔", source),
                    Field("drivingHistory", "${tel.todayRides}", "次", "云端"),
                    Field("batteryTemp", "${tel.tempC}", "℃", source),
                    Field("gpsTime", "27.8047", "时间", "云端"),
                    Field("gpsTxt", "114.4163", "坐标", "云端")
                )
                fields.forEachIndexed { i, f ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            f.name,
                            color = t.text,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.weight(1.3f)
                        )
                        Text(
                            f.value,
                            color = t.pri,
                            fontSize = 11.sp,
                            style = NumberStyle,
                            modifier = Modifier.weight(0.9f)
                        )
                        Text(f.unit, color = t.dim, fontSize = 9.sp, modifier = Modifier.width(44.dp))
                        Box(Modifier.width(44.dp)) {
                            YChip(f.source, if (f.source == "云端") t.warm else t.pri)
                        }
                    }
                    if (i < fields.size - 1) Divider()
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 广播监听 ----
        SectionHeader("广播监听", "最近 ${state.logs.size} 条 · 自动滚动")
        YCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                state.logs.take(12).forEachIndexed { i, log ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            log.time, color = t.dim, fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace, modifier = Modifier.width(70.dp)
                        )
                        Box(Modifier.width(58.dp)) {
                            YChip(
                                log.level.tag,
                                when (log.level) {
                                    LogLevel.AUTH -> t.warm
                                    LogLevel.CONTROL -> t.pri
                                    LogLevel.CLOUD -> t.sub
                                    LogLevel.SPEED -> t.warm
                                    LogLevel.BLE -> t.pri
                                    else -> t.sub
                                }
                            )
                        }
                        Text(
                            log.summary, color = t.text, fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (i < minOf(11, state.logs.size - 1)) Divider()
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 指令发送器 ----
        SectionHeader("指令发送器", "需 CONTROL 广播权限")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            var selected by remember { mutableStateOf(ControlCommand.LOCK) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SenderCommands.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        row.forEach { cmd ->
                            val on = cmd == selected
                            Box(
                                Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(9.dp))
                                    .background(if (on) t.priDim else t.card2)
                                    .border(1.dp, if (on) t.priLine else t.line, RoundedCornerShape(9.dp))
                                    .clickable { selected = cmd },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    cmd.wire.removePrefix("SCOOTER_"),
                                    color = if (on) t.pri else t.dim,
                                    fontSize = 8.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1
                                )
                            }
                        }
                        if (row.size < 3) {
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Box(
                    Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(13.dp))
                        .background(t.priDim)
                        .border(1.dp, t.priLine, RoundedCornerShape(13.dp))
                        .clickable { vm.control(selected) },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        YIcon(Glyph.SEND, 15.dp, t.pri, 2.dp)
                        Spacer(Modifier.width(7.dp))
                        Text("发送指令 · ${selected.wire}", color = t.pri, fontSize = 12.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- BLE 详情 ----
        SectionHeader("BLE 详情", state.activeVehicle?.displayName ?: "未选车")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                DetailLine("设备名称", "YADEA_G5II_PROM")
                DetailLine("MAC", "D3:8B:6E:5D:A7:1C")
                DetailLine("广播服务", "0000ffe0-0000-1000-8000-00805f9b34fb")
                DetailLine("HUD 特征", "0000ffe3-0000-1000-8000-00805f9b34fb")
                DetailLine("固件版本", "iRide v2.4.1 · 中控 v2.4.1")
                DetailLine("协议状态", if (state.realtimeDelivered) "实时数据 · 字段可信" else "仅原始帧 · 字段待解")
            }
        }

        Spacer(Modifier.height(22.dp))
    }
}

private data class Field(val name: String, val value: String, val unit: String, val source: String)

@Composable
private fun ChannelCard(
    modifier: Modifier,
    title: String,
    connected: Boolean,
    metrics: List<Pair<String, String>>,
    onClick: () -> Unit
) {
    val t = LocalTokens.current
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(t.card)
            .border(1.dp, if (connected) t.priLine else t.line, RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = t.text, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.clip(CircleShape)
                    .background(if (connected) t.priDim else t.card3)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    if (connected) "已连接" else "未连接",
                    color = if (connected) t.pri else t.dim,
                    fontSize = 9.sp
                )
            }
        }
        Spacer(Modifier.height(9.dp))
        metrics.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(k, color = t.dim, fontSize = 9.5.sp, modifier = Modifier.weight(1f))
                Text(v, color = t.text, fontSize = 9.5.sp, style = NumberStyle)
            }
        }
    }
}

@Composable
private fun SmallToggle(label: String, on: Boolean, onClick: () -> Unit) {
    val t = LocalTokens.current
    Box(
        Modifier.clip(CircleShape)
            .background(if (on) t.priDim else t.card2)
            .border(1.dp, if (on) t.priLine else t.line, CircleShape)
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(label, color = if (on) t.pri else t.sub, fontSize = 10.sp)
    }
}

@Composable
private fun DetailLine(k: String, v: String) {
    val t = LocalTokens.current
    Row(Modifier.fillMaxWidth()) {
        Text(k, color = t.dim, fontSize = 10.sp, modifier = Modifier.width(74.dp))
        Text(v, color = t.sub, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
    }
}
