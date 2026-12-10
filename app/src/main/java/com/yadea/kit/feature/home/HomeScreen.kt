package com.yadea.kit.feature.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yadea.kit.AppViewModel
import com.yadea.kit.R
import com.yadea.kit.core.data.AppState
import com.yadea.kit.core.design.LocalTokens
import com.yadea.kit.core.design.NumberStyle
import com.yadea.kit.core.model.Channel
import com.yadea.kit.core.model.ControlCommand
import com.yadea.kit.ui.BatteryBar
import com.yadea.kit.ui.Glyph
import com.yadea.kit.ui.MiniMap
import com.yadea.kit.ui.TrackMap
import com.yadea.kit.ui.YCard
import com.yadea.kit.ui.YChip
import com.yadea.kit.ui.YIcon
import com.yadea.kit.ui.YLabel

@Composable
fun HomeScreen(
    vm: AppViewModel,
    state: AppState,
    onOpenGeek: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenHud: () -> Unit,
    onOpenVehicles: () -> Unit
) {
    val t = LocalTokens.current
    val tel = state.telemetry

    // 账号下一台车都没有：不拿假数据糊弄，直接告诉用户去哪里绑车
    val vehicle = state.activeVehicle
    if (vehicle == null) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
        ) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("车况", color = t.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text("账号下暂无车辆", color = t.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
                }
            }
            YCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(46.dp).clip(CircleShape).background(t.card3), contentAlignment = Alignment.Center) {
                        YIcon(Glyph.GAUGE, 21.dp, t.dim)
                    }
                    Spacer(Modifier.height(11.dp))
                    Text("还没有可显示的车", color = t.text, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "车况页只显示账号里已绑定的车。请先在官方 App 绑车，再回来同步。",
                        color = t.dim, fontSize = 10.sp, lineHeight = 16.sp
                    )
                    Spacer(Modifier.height(13.dp))
                    Box(
                        Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp))
                            .background(t.priDim).border(1.dp, t.priLine, RoundedCornerShape(12.dp))
                            .clickable { onOpenVehicles() },
                        contentAlignment = Alignment.Center
                    ) { Text("打开我的车辆", color = t.pri, fontSize = 12.sp) }
                }
            }
            Spacer(Modifier.height(22.dp))
        }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(6.dp))

        // 顶部标题栏（设计稿 01 没有标题，这里补一行入口，保证功能可达）
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("车况", color = t.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "${vehicle.displayName} · ${tel.plate} · " +
                        (if (vehicle.online) channelLabel(state) else "离线快照"),
                    color = t.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp)
                )
            }
            HeaderIcon(Glyph.MIC, onOpenVoice)
            Spacer(Modifier.width(8.dp))
            HeaderIcon(Glyph.MAP, onOpenHud)
            Spacer(Modifier.width(8.dp))
            HeaderIcon(Glyph.TUNE, onOpenGeek)
        }

        HeroCard(state, onBell = { vm.notice("暂无新提醒 · 告警会在这里汇总") }, onSwitch = onOpenVehicles)
        Spacer(Modifier.height(11.dp))
        BatteryCard(state)
        Spacer(Modifier.height(11.dp))
        QuickGrid(vm, state)
        Spacer(Modifier.height(11.dp))
        ParkCard(vm, state)
        Spacer(Modifier.height(11.dp))
        WeatherStrip(state)
        Spacer(Modifier.height(11.dp))
        TodayCard(state)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun HeaderIcon(glyph: Glyph, onClick: () -> Unit) {
    val t = LocalTokens.current
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(t.card)
            .border(1.dp, t.line2, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { YIcon(glyph, 16.dp, t.sub) }
}

@Composable
private fun HeroCard(state: AppState, onBell: () -> Unit, onSwitch: () -> Unit) {
    val t = LocalTokens.current
    val tel = state.telemetry
    val v = state.activeVehicle
    Box(
        Modifier
            .fillMaxWidth()
            .height(204.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(t.card)
    ) {
        Image(
            painter = painterResource(id = R.drawable.vehicle),
            contentDescription = "车辆实拍",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        t.bg.copy(alpha = 0.86f),
                        t.bg.copy(alpha = 0.12f),
                        t.bg.copy(alpha = 0.30f),
                        t.bg.copy(alpha = 0.96f)
                    )
                )
            )
        )

        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(Modifier.weight(1f)) {
                // 车名直接用账号里的名字，点一下可以换车
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onSwitch() }
                ) {
                    Text(
                        v?.displayName ?: "未选车",
                        color = t.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(5.dp))
                    YIcon(Glyph.CHEVRON, 12.dp, t.sub)
                }
                Text(
                    v?.let { "${it.modelName} · ${tel.plate}" } ?: tel.plate,
                    color = t.sub, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp)
                )
            }
            Box(
                Modifier.size(32.dp).clip(CircleShape)
                    .background(t.bg.copy(alpha = 0.62f))
                    .border(1.dp, t.line2, CircleShape)
                    .clickable { onBell() },
                contentAlignment = Alignment.Center
            ) {
                YIcon(Glyph.BELL, 15.dp, t.text)
                Box(
                    Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 7.dp)
                        .size(6.dp).clip(CircleShape).background(t.danger)
                )
            }
        }

        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                val offline = v?.online == false
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (offline) t.warm else t.pri))
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        offline -> "离线 · 云端快照"
                        tel.isPoweredOn -> "已开机 · ${channelLabel(state)}"
                        else -> "已关机 · ${channelLabel(state)}"
                    },
                    color = if (offline) t.warm else t.pri, fontSize = 12.sp
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    String.format("%.1f", tel.odoKm),
                    color = t.text, fontSize = 14.sp, style = NumberStyle
                )
                Text("总里程 km", color = t.sub, fontSize = 9.5.sp)
            }
            Spacer(Modifier.width(16.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text("${tel.gear}", color = t.text, fontSize = 14.sp, style = NumberStyle)
                Text("档位", color = t.sub, fontSize = 9.5.sp)
            }
        }
    }
}

@Composable
private fun BatteryCard(state: AppState) {
    val t = LocalTokens.current
    val tel = state.telemetry
    YCard(Modifier.fillMaxWidth(), padding = 0.dp) {
        Row(
            Modifier.fillMaxWidth().height(142.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.width(112.dp)) {
                YLabel("剩余电量")
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "${tel.soc}",
                        color = t.text,
                        fontSize = 52.sp,
                        lineHeight = 46.sp,
                        style = NumberStyle
                    )
                    Text("%", color = t.sub, fontSize = 17.sp, modifier = Modifier.padding(bottom = 4.dp))
                }
                Spacer(Modifier.height(6.dp))
                BatteryBar(tel.soc)
            }
            Box(Modifier.width(1.dp).fillMaxHeight(0.78f).background(t.line))
            Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                YLabel("剩余续航")
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "${tel.rangeKm.toInt()}",
                        color = t.text, fontSize = 26.sp, style = NumberStyle
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("km · 已按实测校正", color = t.sub, fontSize = 10.5.sp, modifier = Modifier.padding(bottom = 3.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    YIcon(Glyph.NAV, 11.dp, t.pri, 2.dp)
                    Spacer(Modifier.width(5.dp))
                    // 不猜目的地：只说云端给的剩余续航，没有就明说没有
                    Text(
                        if (tel.rangeKm > 0)
                            "剩余续航 ${String.format(java.util.Locale.US, "%.0f", tel.rangeKm)} km · 云端折算"
                        else "剩余续航待同步",
                        color = if (tel.rangeKm > 0) t.pri else t.dim,
                        fontSize = 11.5.sp
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    InlineKv("电压", "${String.format("%.1f", tel.voltage)}V")
                    InlineKv("温度", "${tel.tempC}℃")
                    InlineKv("SOH", if (tel.soh > 0) "${tel.soh}%" else "—", t.pri)
                }
            }
        }
    }
}

@Composable
private fun InlineKv(k: String, v: String, valueColor: Color = LocalTokens.current.text) {
    val t = LocalTokens.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$k ", color = t.sub, fontSize = 11.sp)
        Text(v, color = valueColor, fontSize = 11.sp, style = NumberStyle)
    }
}

@Composable
private fun QuickGrid(vm: AppViewModel, state: AppState) {
    val t = LocalTokens.current
    val tel = state.telemetry
    val items = listOf(
        Triple("开关机", Glyph.POWER, tel.isPoweredOn) to {
            vm.control(if (tel.isPoweredOn) ControlCommand.POWER_OFF else ControlCommand.POWER_ON)
        },
        Triple(if (tel.isLocked) "已锁车" else "未锁车", Glyph.LOCK, tel.isLocked) to {
            vm.control(if (tel.isLocked) ControlCommand.UNLOCK else ControlCommand.LOCK)
        },
        Triple("寻车响铃", Glyph.VOLUME, false) to { vm.control(ControlCommand.FIND) },
        Triple("座桶锁", Glyph.SEAT, false) to { vm.control(ControlCommand.SEAT_OPEN) }
    )

    Row(Modifier.fillMaxWidth().height(82.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        items.forEach { (data, action) ->
            val (label, glyph, on) = data
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(t.card)
                    .border(1.dp, t.line, RoundedCornerShape(18.dp))
                    .clickable { action() },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape)
                        .background(if (on) t.priDim else t.card2)
                        .border(1.dp, if (on) t.priLine else t.line2, CircleShape),
                    contentAlignment = Alignment.Center
                ) { YIcon(glyph, 16.dp, if (on) t.pri else t.sub, 2.dp) }
                Text(
                    label,
                    color = if (on) t.pri else t.sub,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun ParkCard(vm: AppViewModel, state: AppState) {
    val t = LocalTokens.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(104.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, t.line, RoundedCornerShape(20.dp))
    ) {
        TrackMap(
            points = state.lastTrack,
            modifier = Modifier.fillMaxSize(),
            basemap = state.basemap,
            emptyHint = ""
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    listOf(t.bg.copy(alpha = 0.95f), t.bg.copy(alpha = 0.82f), t.bg.copy(alpha = 0.12f))
                )
            )
        )
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            val offline = state.activeVehicle?.online == false
            val park = state.lastParking
            // 云端没有实时定位，只有「最近一次骑行的末点」——标签必须说清楚
            YLabel(
                when {
                    park == null -> "停车位置"
                    offline -> "最后一次停放"
                    else -> "最近停放点"
                }
            )
            Text(
                park?.let { p ->
                    (p.endAddress ?: p.beginAddress)?.take(26) ?: "已定位（无地址）"
                } ?: "云端还没有位置数据",
                color = if (park != null) t.text else t.dim,
                fontSize = 14.sp, maxLines = 1
            )
            Text(
                when {
                    park == null -> "骑一次车后这里会显示停车点"
                    offline -> "车辆离线 · 位置不是实时的"
                    else -> listOfNotNull(
                        park.time?.replace('T', ' ')?.take(16),
                        "来自最近一段轨迹"
                    ).joinToString(" · ")
                },
                color = if (offline) t.warm else t.sub, fontSize = 10.5.sp
            )
        }
        if (state.lastParking != null) {
            Box(
                Modifier.align(Alignment.CenterEnd).padding(end = 70.dp)
                    .size(18.dp).clip(CircleShape).background(t.pri)
            )
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 12.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(t.priDim)
                .border(1.dp, t.priLine, RoundedCornerShape(11.dp))
                .clickable {
                    val p = state.lastParking
                    if (p == null) {
                        vm.notice("还没有停车位置 · 需要一个车主账号骑一次车")
                    } else {
                        // uri.amap.com 装了高德就直接唤起 App，没装走浏览器，不依赖 SDK
                        val url = "https://uri.amap.com/marker?position=${p.lon},${p.lat}" +
                            "&name=${android.net.Uri.encode("我的车 · 停放点")}&src=yadeakit&coordinate=gaode"
                        runCatching {
                            ctx.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(url)
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }.onFailure { vm.notice("没有可用的地图应用") }
                    }
                }
                .padding(horizontal = 13.dp, vertical = 7.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                YIcon(Glyph.NAV, 12.dp, t.pri, 2.2.dp)
                Spacer(Modifier.width(5.dp))
                Text("找车", color = t.pri, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun WeatherStrip(state: AppState) {
    val t = LocalTokens.current
    val w = state.weather
    val tel = state.telemetry

    // 天气 / 充电建议都只在高德给到实况时才说；拿不到就说拿不到
    val main = if (w != null) "${w.temp}℃ ${w.text}" else "天气未知"
    val sub = when {
        w == null && state.lastParking == null -> "缺停车位置"
        w == null -> "天气接口未返回"
        // 温度低 + 电量低才提醒充电，别无条件喊
        tel.soc in 1..30 -> "电量 ${tel.soc}% · 建议充电"
        w.temp <= 5 -> "${w.city} · 低温注意续航衰减"
        else -> "${w.city} · 湿度 ${w.humidity}%"
    }
    val warn = w != null && (tel.soc in 1..30 || w.temp <= 5)

    Row(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(t.warmDim)
            .border(1.dp, t.warmLine, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        YIcon(Glyph.WIND, 17.dp, t.warm, 1.9.dp)
        Spacer(Modifier.width(9.dp))
        Text(main, color = t.text, fontSize = 12.sp)
        Spacer(Modifier.width(8.dp))
        Text(sub, color = if (warn) t.warm else t.sub, fontSize = 11.sp, maxLines = 1)
        Spacer(Modifier.weight(1f))
        if (warn) YChip("注意", t.warm)
        else if (w != null) YChip(w.windDir + w.windPower + "级", t.sub)
    }
}

@Composable
private fun TodayCard(state: AppState) {
    val t = LocalTokens.current
    val tel = state.telemetry
    // 柱状图用真实周里程；没拉到就是一排空柱，不摆一排假高度骗眼睛
    val bars = if (state.week.isEmpty()) List(7) { 0f } else state.week.map { it.km }

    YCard(Modifier.fillMaxWidth(), padding = 0.dp) {
        Row(
            Modifier.fillMaxWidth().height(92.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.width(92.dp)) {
                YLabel("今日里程")
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        String.format("%.1f", tel.todayKm),
                        color = t.text, fontSize = 27.sp, style = NumberStyle
                    )
                    Text("km", color = t.sub, fontSize = 11.sp, modifier = Modifier.padding(bottom = 3.dp, start = 3.dp))
                }
            }
            Box(Modifier.weight(1f).height(56.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val gap = 5.dp.toPx()
                    val w = (size.width - gap * (bars.size - 1)) / bars.size
                    bars.forEachIndexed { i, v ->
                        val h = size.height * v
                        drawRoundRect(
                            // 最后一根是今天，单独高亮
                            color = if (i == bars.lastIndex) t.pri else t.card3,
                            topLeft = Offset(i * (w + gap), size.height - h),
                            size = Size(w, h),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
                        )
                    }
                }
            }
            Column(
                Modifier.width(66.dp).padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column {
                    Text("${tel.todayRides} 次", color = t.text, fontSize = 13.sp, style = NumberStyle)
                    Text("骑行", color = t.dim, fontSize = 9.5.sp)
                }
                Column {
                    Text("${String.format("%.1f", tel.todayMinutes / 60.0)} h", color = t.text, fontSize = 13.sp, style = NumberStyle)
                    Text("时长", color = t.dim, fontSize = 9.5.sp)
                }
            }
        }
    }
}

/** 数据来源的一句话说明，别把演示数据说成蓝牙直连 */
private fun channelLabel(state: AppState): String = when {
    state.live -> "实时数据"
    state.bleBound -> "蓝牙直连"
    state.channel == Channel.CLOUD -> "云端同步"
    state.simulating -> "演示数据"
    else -> state.channel.label
}
