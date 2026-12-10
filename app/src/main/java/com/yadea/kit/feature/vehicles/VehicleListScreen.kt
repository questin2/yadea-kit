package com.yadea.kit.feature.vehicles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yadea.kit.AppViewModel
import com.yadea.kit.core.auth.BoundVehicle
import com.yadea.kit.core.data.AppState
import com.yadea.kit.core.design.LocalTokens
import com.yadea.kit.core.design.NumberStyle
import com.yadea.kit.ui.Divider
import com.yadea.kit.ui.Glyph
import com.yadea.kit.ui.SectionHeader
import com.yadea.kit.ui.YCard
import com.yadea.kit.ui.YChip
import com.yadea.kit.ui.YIcon
import com.yadea.kit.ui.YLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 我的车辆。列表只有一个来源：账号。
 * 这里不做「添加车辆」——绑车要走官方接口，本工具只读，避免造出账号里不存在的车。
 */
@Composable
fun VehicleListScreen(vm: AppViewModel, state: AppState, onBack: () -> Unit) {
    val t = LocalTokens.current
    val active = state.activeVehicle
    var confirmDrop by remember { mutableStateOf<BoundVehicle?>(null) }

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
                Text("我的车辆", color = t.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    state.session?.maskedPhone ?: "未登录",
                    color = t.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp)
                )
            }
            YChip("${state.vehicles.size} 台", t.pri)
        }

        // ---- 来源说明 ----
        YCard(Modifier.fillMaxWidth(), padding = 13.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(t.priDim), contentAlignment = Alignment.Center) {
                    YIcon(Glyph.CLOUD, 13.dp, t.pri)
                }
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text("列表来自雅迪账号", color = t.text, fontSize = 12.sp)
                    Text(
                        "绑车、解绑、改名都在官方 App 里做，这里只读，改完点同步即可。",
                        color = t.dim, fontSize = 9.5.sp, lineHeight = 14.sp,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
            if (state.session != null) {
                Spacer(Modifier.height(9.dp))
                Divider()
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("UID ${state.session.shortUid}", color = t.dim, fontSize = 9.sp)
                    Text("最后同步 ${hhmm(state.vehiclesSyncedAt)}", color = t.dim, fontSize = 9.sp)
                }
            }
        }

        Spacer(Modifier.height(15.dp))
        SectionHeader("账号下车辆", if (state.vehicles.isEmpty()) "0 台" else "点一台设为当前")

        if (state.vehicles.isEmpty()) {
            YCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(t.card3), contentAlignment = Alignment.Center) {
                        YIcon(Glyph.GAUGE, 20.dp, t.dim)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("账号下还没有车辆", color = t.text, fontSize = 13.sp)
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "先在官方 App 完成绑车，再回到这里同步。\n本工具不会替你伪造一台车。",
                        color = t.dim, fontSize = 9.5.sp, lineHeight = 15.sp
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                state.vehicles.forEach { v ->
                    VehicleRow(
                        v = v,
                        selected = v.deviceId == active?.deviceId,
                        onSelect = { vm.selectVehicle(v.deviceId) },
                        onDrop = { confirmDrop = v }
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(13.dp))
                .background(t.priDim).border(1.dp, t.priLine, RoundedCornerShape(13.dp))
                .clickable(enabled = !state.vehiclesRefreshing) { vm.refreshVehicles() },
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.vehiclesRefreshing) {
                    CircularProgressIndicator(Modifier.size(13.dp), color = t.pri, strokeWidth = 1.6.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    if (state.vehiclesRefreshing) "正在同步…" else "同步账号车辆",
                    color = t.pri, fontSize = 12.sp
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        YCard(Modifier.fillMaxWidth(), padding = 13.dp) {
            Text("为什么会有一台离线的车", color = t.text, fontSize = 11.5.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                "账号里的车不一定都还带在身边。离线车显示的是最后一次云端同步的电量与里程，" +
                    "标了「离线」就不会冒充实时数据。",
                color = t.dim, fontSize = 9.5.sp, lineHeight = 15.sp
            )
        }

        Spacer(Modifier.height(22.dp))
    }

    val drop = confirmDrop
    if (drop != null) {
        AlertDialog(
            onDismissRequest = { confirmDrop = null },
            containerColor = t.card,
            titleContentColor = t.text,
            textContentColor = t.sub,
            title = { Text("从本机移除 ${drop.displayName}？", fontSize = 15.sp) },
            text = {
                Text(
                    "只清掉这台车在本机的缓存，账号里的绑定关系不会被解除，下次同步还会回来。",
                    fontSize = 11.sp, lineHeight = 16.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.dropLocalVehicle(drop.deviceId)
                    confirmDrop = null
                }) { Text("移除", color = t.danger, fontSize = 12.sp) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDrop = null }) { Text("取消", color = t.sub, fontSize = 12.sp) }
            }
        )
    }
}

@Composable
private fun VehicleRow(
    v: BoundVehicle,
    selected: Boolean,
    onSelect: () -> Unit,
    onDrop: () -> Unit
) {
    val t = LocalTokens.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp))
            .background(if (selected) t.card3 else t.card)
            .border(1.dp, if (selected) t.priLine else t.line, RoundedCornerShape(17.dp))
            .clickable { onSelect() }
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(v.displayName, color = t.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(7.dp))
            YChip(if (v.online) "在线" else "离线", if (v.online) t.pri else t.warm)
            if (selected) {
                Spacer(Modifier.width(6.dp))
                YChip("当前使用", t.pri)
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(18.dp).clip(CircleShape)
                    .border(1.4.dp, if (selected) t.pri else t.dim, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (selected) Box(Modifier.size(9.dp).clip(CircleShape).background(t.pri))
            }
        }

        Spacer(Modifier.height(6.dp))
        Text("${v.modelName} · ${v.plate}", color = t.sub, fontSize = 10.5.sp)
        Text(
            "${v.battery} · ${v.screen} · ${v.protocol}",
            color = t.dim, fontSize = 9.5.sp, modifier = Modifier.padding(top = 3.dp)
        )

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Metric("电量", "${v.soc}%", if (v.soc > 30) t.text else t.warm)
            Metric("续航", "${v.rangeKm.toInt()} km", t.text)
            Metric("总里程", String.format("%.0f km", v.odoKm), t.text)
            Metric("SOH", if (v.soh > 0) "${v.soh}%" else "—", t.text)
        }

        Spacer(Modifier.height(10.dp))
        Divider()
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildString {
                    append("VIN ····${v.vinTail} · ${v.boundAt} 绑定")
                    // 云端给了上报时间就写出来，别让「在线」变成没有依据的绿灯
                    if (v.lastReportAt > 0) append(" · ${reportAgo(v.lastReportAt)}上报")
                },
                color = t.dim, fontSize = 9.sp, modifier = Modifier.weight(1f)
            )
            Text(
                "移除本机缓存",
                color = t.faint, fontSize = 9.sp,
                modifier = Modifier.clickable { onDrop() }
            )
        }
    }
}

@Composable
private fun RowScope.Metric(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color
) {
    Column(Modifier.weight(1f)) {
        Text(value, color = color, fontSize = 12.5.sp, style = NumberStyle)
        YLabel(label, size = 8)
    }
}

private fun hhmm(ts: Long): String =
    if (ts <= 0) "—" else SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ts))

/** 云端上报时间的人话：刚刚 / 12 分钟前 / 3 小时前 / 昨天 / 具体日期 */
private fun reportAgo(ts: Long): String {
    val diff = System.currentTimeMillis() - ts
    return when {
        diff < 0L -> "刚刚"
        diff < 60_000L -> "刚刚"
        diff < 3_600_000L -> "${diff / 60_000L} 分钟前"
        diff < 86_400_000L -> "${diff / 3_600_000L} 小时前"
        diff < 172_800_000L -> "昨天"
        else -> SimpleDateFormat("MM-dd", Locale.CHINA).format(Date(ts))
    }
}
