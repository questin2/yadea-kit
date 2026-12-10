package com.yadea.kit.feature.trips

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yadea.kit.AppViewModel
import com.yadea.kit.core.data.AppState
import com.yadea.kit.core.design.LocalTokens
import com.yadea.kit.core.design.NumberStyle
import com.yadea.kit.ui.BarsWithLine
import com.yadea.kit.ui.Divider
import com.yadea.kit.ui.Glyph
import com.yadea.kit.ui.MiniMap
import com.yadea.kit.ui.ProgressRing
import com.yadea.kit.ui.SectionHeader
import com.yadea.kit.ui.Segmented
import com.yadea.kit.ui.TrackMap
import com.yadea.kit.ui.YCard
import com.yadea.kit.ui.YChip
import com.yadea.kit.ui.YIcon
import com.yadea.kit.ui.YLabel

@Composable
fun TripsScreen(vm: AppViewModel, state: AppState) {
    val t = LocalTokens.current
    var period by remember { mutableIntStateOf(0) }
    val scale = when (period) {
        0 -> 1.0
        1 -> 4.2
        else -> 12.0
    }
    val title = when (period) {
        0 -> "12-03 至 12-09 · 第 49 周"
        1 -> "2026 年 12 月 · 本月"
        else -> "2026 年 · 全年"
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("骑行档案", color = t.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(title, color = t.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
            }
            Segmented(listOf("周", "月", "年"), period, { period = it })
        }

        // ---- 汇总 ----
        YCard(Modifier.fillMaxWidth(), padding = 16.dp) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    String.format("%.1f", 86.4 * scale),
                    color = t.text, fontSize = 40.sp, style = NumberStyle
                )
                Text("km", color = t.sub, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
                Spacer(Modifier.weight(1f))
                YChip("较上期 +12%", t.pri)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SummaryItem("骑行时长", String.format("%.1f h", 4.2 * scale))
                SummaryItem("平均速度", "20.6 km/h")
                SummaryItem("平均能耗", "28.4 Wh/km")
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 趋势 ----
        SectionHeader("能耗与里程趋势", "Wh/km")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(RoundedCornerShape(2.dp)).background(t.pri))
                Spacer(Modifier.width(5.dp))
                Text("里程", color = t.sub, fontSize = 10.sp)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(7.dp).clip(RoundedCornerShape(2.dp)).background(t.warm))
                Spacer(Modifier.width(5.dp))
                Text("Wh/km", color = t.sub, fontSize = 10.sp)
            }
            Spacer(Modifier.height(10.dp))
            BarsWithLine(
                bars = state.week.map { it.km },
                line = state.week.map { it.wh },
                labels = state.week.map { it.label },
                highlightFrom = 4,
                height = 96.dp
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                state.week.forEach { d ->
                    Text(d.label, color = t.dim, fontSize = 9.sp)
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 电池健康 ----
        val tel = state.telemetry
        val avgPerRide = state.rideDays
            .flatMap { it.segments }
            .takeIf { it.isNotEmpty() }
            ?.map { it.km }
            ?.average()
        SectionHeader("电池健康", state.activeVehicle?.battery ?: "云端未下发")
        YCard(Modifier.fillMaxWidth(), padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressRing(
                    if (tel.soh > 0) (tel.soh / 100f).coerceIn(0f, 1f) else 0f,
                    size = 78.dp, stroke = 6.dp
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        YLabel("SOH")
                        Text(
                            if (tel.soh > 0) "${tel.soh}%" else "—",
                            color = if (tel.soh > 0) t.pri else t.dim,
                            fontSize = 17.sp, style = NumberStyle
                        )
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // 云端不下发循环次数/放电深度，留「—」比编一个 128/600 诚实
                    HealthRow("循环次数", "云端未提供", 0f)
                    HealthRow("电池组数", state.activeVehicle?.battery ?: "—", 0f)
                    HealthRow(
                        "平均单程",
                        avgPerRide?.let { String.format(java.util.Locale.US, "%.1f km", it) } ?: "—",
                        (avgPerRide ?: 0.0).coerceAtMost(60.0).toFloat() / 60f
                    )
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 轨迹回放（真实最近一段；没记录就明确说没有）----
        val last = state.lastRide
        SectionHeader(
            "最近一次骑行",
            last?.let { it.startTime.replace('T', ' ').take(16) } ?: "暂无记录"
        )
        YCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            Box(Modifier.fillMaxWidth().height(150.dp)) {
                TrackMap(
                    points = state.lastTrack,
                    modifier = Modifier.fillMaxSize(),
                    basemap = state.basemap,
                    emptyHint = if (state.ridesLoading) "正在拉取骑行记录…" else "还没有骑行轨迹"
                )
                // 渐变只压在文字区域，别糊住整张地图
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(t.bg.copy(alpha = 0.78f), Color.Transparent, t.bg.copy(alpha = 0.9f))
                        )
                    )
                )
                Row(
                    Modifier.align(Alignment.TopStart).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        val from = last?.from ?: state.lastTrack.firstOrNull()?.beginAddress
                        val to = last?.to ?: state.lastParking?.endAddress
                        Text(
                            when {
                                !from.isNullOrBlank() && !to.isNullOrBlank() -> "$from → $to"
                                !to.isNullOrBlank() -> to
                                last != null -> "里程 ${String.format(java.util.Locale.US, "%.1f", last.km)} km"
                                else -> "云端还没有这次骑行的数据"
                            },
                            color = t.text, fontSize = 13.sp, maxLines = 1
                        )
                        Text(
                            if (last != null)
                                "${last.timeRange} · ${String.format(java.util.Locale.US, "%.1f", last.km)} km · ${last.minutes} 分钟"
                            else "在雅迪智行里骑一次后会自动出现",
                            color = t.sub, fontSize = 10.sp
                        )
                    }
                    if (last?.avgSpeed != null) {
                        YChip("均速 ${String.format(java.util.Locale.US, "%.1f", last.avgSpeed)}")
                    }
                }
            }
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                if (last != null) {
                    TrackScrubber(0.42f)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        ReplayStat("极速", last.maxSpeed?.let { "${String.format(java.util.Locale.US, "%.0f", it)} km/h" } ?: "—")
                        ReplayStat("耗电", last.power?.let { String.format(java.util.Locale.US, "%.2f kWh", it) } ?: "—")
                        ReplayStat("减碳", last.co2?.let { String.format(java.util.Locale.US, "%.2f kg", it) } ?: "—")
                    }
                } else {
                    Text(
                        state.ridesError ?: if (state.ridesLoading) "加载中…" else "共享账号看不到车主骑行记录",
                        color = t.dim, fontSize = 10.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 骑行记录 ----
        SectionHeader(
            "骑行记录",
            if (state.trips.isEmpty()) "暂无" else "近 ${state.trips.size} 天 · ${state.trips.size} 条"
        )
        YCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            if (state.trips.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        state.ridesError ?: if (state.ridesLoading) "正在加载…" else "还没有骑行记录",
                        color = t.dim, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "记录来自雅迪云端 track-ride 接口，需要车主账号；共享账号查不到",
                        color = t.sub, fontSize = 9.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier.height(32.dp).clip(RoundedCornerShape(10.dp))
                            .background(t.priDim).border(1.dp, t.priLine, RoundedCornerShape(10.dp))
                            .clickable { vm.loadRides() }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("重新拉取", color = t.pri, fontSize = 11.sp) }
                }
            }
            Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                state.trips.forEachIndexed { i, trip ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.width(38.dp)) {
                            Text(trip.day, color = t.text, fontSize = 16.sp, style = NumberStyle)
                            Text("日", color = t.dim, fontSize = 9.sp)
                        }
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(trip.title, color = t.text, fontSize = 12.sp)
                                if (trip.tag != null) {
                                    Spacer(Modifier.width(6.dp))
                                    YChip(trip.tag, t.warm)
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Row {
                                Text(
                                    String.format("%.1f km · %d min · %.1f 均速", trip.km, trip.minutes, trip.avgSpeed),
                                    color = t.dim, fontSize = 9.5.sp
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                String.format("%.1f", trip.whPerKm),
                                color = t.pri, fontSize = 13.sp, style = NumberStyle
                            )
                            Text("Wh/km", color = t.dim, fontSize = 8.5.sp)
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier.width(52.dp).height(3.dp).clip(CircleShape).background(t.card3)
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth((trip.whPerKm / 40.0).toFloat().coerceIn(0f, 1f))
                                        .height(3.dp)
                                        .background(t.pri)
                                )
                            }
                        }
                    }
                    if (i < state.trips.size - 1) Divider()
                }
            }
        }

        Spacer(Modifier.height(22.dp))
    }
}

@Composable
private fun SummaryItem(label: String, value: String) {
    val t = LocalTokens.current
    Column {
        Text(value, color = t.text, fontSize = 14.sp, style = NumberStyle)
        Text(label, color = t.dim, fontSize = 9.5.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun HealthRow(label: String, value: String, progress: Float) {
    val t = LocalTokens.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = t.sub, fontSize = 10.5.sp, modifier = Modifier.width(58.dp))
        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(t.card3)) {
            Box(
                Modifier.fillMaxWidth(progress).height(4.dp).clip(CircleShape).background(t.pri)
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(value, color = t.text, fontSize = 11.sp, style = NumberStyle, modifier = Modifier.width(58.dp))
    }
}

@Composable
private fun TrackScrubber(progress: Float) {
    val t = LocalTokens.current
    Box(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(t.card3))
        Box(Modifier.fillMaxWidth(progress).height(4.dp).clip(CircleShape).background(t.pri))
        Box(
            Modifier
                .padding(start = 0.dp)
                .fillMaxWidth(progress)
                .height(18.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(t.pri))
        }
    }
}

@Composable
private fun ReplayStat(label: String, value: String) {
    val t = LocalTokens.current
    Column {
        Text(label, color = t.dim, fontSize = 9.sp)
        Text(value, color = t.text, fontSize = 11.5.sp, style = NumberStyle, modifier = Modifier.padding(top = 2.dp))
    }
}
