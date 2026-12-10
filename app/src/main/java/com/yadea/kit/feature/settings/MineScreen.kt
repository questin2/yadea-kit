package com.yadea.kit.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.Image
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.yadea.kit.BuildConfig
import com.yadea.kit.AppViewModel
import com.yadea.kit.R
import com.yadea.kit.core.auth.YadeaAccount
import com.yadea.kit.core.data.AppState
import com.yadea.kit.core.design.LocalTokens
import com.yadea.kit.core.design.NumberStyle
import com.yadea.kit.core.model.Seed
import com.yadea.kit.ui.Divider
import com.yadea.kit.ui.Glyph
import com.yadea.kit.ui.SectionHeader
import com.yadea.kit.ui.SettingRow
import com.yadea.kit.ui.YCard
import com.yadea.kit.ui.YChip
import com.yadea.kit.ui.YIcon
import com.yadea.kit.ui.YLabel
import com.yadea.kit.ui.YSwitch
import com.yadea.kit.ui.rememberPermissionRequester
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MineScreen(
    vm: AppViewModel,
    state: AppState,
    onOpenGeek: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenHud: () -> Unit,
    onOpenVehicles: () -> Unit
) {
    val t = LocalTokens.current
    val ctx = LocalContext.current
    var notifyOn by remember { mutableStateOf(true) }
    var wallpaperOn by remember { mutableStateOf(true) }
    var showAccount by remember { mutableStateOf(false) }
    val account = state.session
    val vehicle = state.activeVehicle

    val permLauncher = rememberPermissionRequester { result ->
        val granted = result.count { it.value }
        vm.notice("已授权 $granted/${result.size} 项权限")
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("我的", color = t.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("账号 · 车辆 · 数据通道", color = t.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
            }
            YChip("v${BuildConfig.VERSION_NAME}", t.pri)
        }

        // ---- 账号 ----
        YCard(Modifier.fillMaxWidth(), padding = 14.dp, onClick = { showAccount = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(t.priDim),
                    contentAlignment = Alignment.Center
                ) { YIcon(Glyph.USER, 20.dp, t.pri) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        account?.let {
                            "${it.maskedPhone} · " +
                                if (it.channel == "雅迪云端") "云端会话" else "演示数据"
                        } ?: "未登录",
                        color = t.text, fontSize = 13.sp
                    )
                    Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        account?.tags?.take(2)?.forEach { tag ->
                            YChip(tag, if (tag.contains("会员")) t.warm else t.pri)
                        }
                        YChip("${state.vehicles.size} 台车", t.sub)
                    }
                }
                YIcon(Glyph.CHEVRON, 15.dp, t.dim)
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 车辆 ----
        SectionHeader("我的车辆", "${state.vehicles.size} 辆")
        YCard(Modifier.fillMaxWidth(), padding = 12.dp, onClick = onOpenVehicles) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(64.dp, 44.dp).clip(RoundedCornerShape(10.dp)).background(t.card2)
                ) {
                    Image(
                        painter = painterResource(R.drawable.vehicle),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    if (vehicle == null) {
                        Text("账号下还没有车辆", color = t.text, fontSize = 13.sp)
                        Text(
                            "先在官方 App 绑车，再回来同步",
                            color = t.dim, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp)
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(vehicle.displayName, color = t.text, fontSize = 13.sp)
                            Spacer(Modifier.width(6.dp))
                            YChip(if (vehicle.online) "在线" else "离线", if (vehicle.online) t.pri else t.warm)
                        }
                        Text(
                            "${vehicle.modelName} · ${vehicle.plate}",
                            color = t.dim, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp)
                        )
                        Text(
                            "${vehicle.battery} · ${vehicle.screen} · ${vehicle.protocol}",
                            color = t.dim, fontSize = 9.5.sp, modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
                YIcon(Glyph.CHEVRON, 15.dp, t.dim)
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 数据来源 ----
        SectionHeader("数据来源", "双通道兜底")
        YCard(Modifier.fillMaxWidth(), padding = 12.dp) {
            ChannelOption(
                title = "蓝牙 + 云端兜底（推荐）",
                desc = "靠近车自动连蓝牙，电量几乎零延迟；离开后切云端 30 s 轮询，离线也能看最后状态。",
                selected = state.channelMode == "both"
            ) { vm.setChannelMode("both") }
            Spacer(Modifier.height(8.dp))
            ChannelOption(
                title = "仅蓝牙",
                desc = "不登录账号、不发云端请求。离开车辆后数据立即停止更新。",
                selected = state.channelMode == "ble"
            ) { vm.setChannelMode("ble") }
            Spacer(Modifier.height(8.dp))
            ChannelOption(
                title = "仅云端",
                desc = "远程也能看车，但有 1–3 s 延迟且更耗电。",
                selected = state.channelMode == "cloud"
            ) { vm.setChannelMode("cloud") }

            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp))
                    .background(t.warmDim).padding(10.dp)
            ) {
                Text(
                    "云端为单会话：登录本 App 会顶掉官方智行登录，反之亦然。蓝牙为主通道可避免这个问题。",
                    color = t.warm, fontSize = 9.5.sp, lineHeight = 15.sp
                )
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 数据通道 ----
        SectionHeader("数据通道", "三源自适应")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(t.priDim), contentAlignment = Alignment.Center) {
                    YIcon(Glyph.BOLT, 14.dp, t.pri)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (state.live) "实时数据已接入" else "演示数据模式",
                        color = t.text, fontSize = 12.5.sp
                    )
                    Text("通道优先级 蓝牙 > 云端 > 演示", color = t.dim, fontSize = 9.5.sp)
                }
                YChip(if (state.live) "实时" else "演示", t.pri)
            }
            Spacer(Modifier.height(8.dp))
            Divider()
            InfoRow("蓝牙", if (state.link.connected) "已连接 · ${state.link.rssi}dBm" else "待连接")
            InfoRow(
                "云端",
                if (state.link.cloudOnline) "在线 · ${state.link.cloudLatencyMs}ms" else "离线",
                if (state.link.cloudOnline) t.pri else t.dim
            )
            InfoRow("帧率", "${state.link.framesPerSec} fps · MTU ${state.link.mtu}")
            InfoRow("当前通道", state.channel.label, t.pri)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(11.dp))
                        .background(t.priDim).border(1.dp, t.priLine, RoundedCornerShape(11.dp))
                        .clickable { onOpenGeek() },
                    contentAlignment = Alignment.Center
                ) { Text("查看通道日志", color = t.pri, fontSize = 11.5.sp) }
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(11.dp))
                        .background(t.card2).border(1.dp, t.line, RoundedCornerShape(11.dp))
                        .clickable { vm.notice("通道诊断：蓝牙 > 云端 > 演示，前一路不可用时自动降级") },
                    contentAlignment = Alignment.Center
                ) { Text("通道说明", color = t.sub, fontSize = 11.5.sp) }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 地图 ----
        SectionHeader(
            "地图",
            if (state.basemap != null) "真实地图已就绪" else if (state.realMap) "底图未获取" else "自绘底图"
        )
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("HUD 使用真实地图", color = t.text, fontSize = 12.5.sp)
                    Text(
                        "高德 Web 服务 · ${maskKey(vm.amapKey())}",
                        color = t.dim, fontSize = 9.5.sp
                    )
                }
                YSwitch(state.realMap, onChange = { vm.setRealMap(it) })
            }
            Spacer(Modifier.height(8.dp))
            Divider()
            InfoRow(
                "底图状态",
                when {
                    state.basemap != null -> "已获取 ${state.basemap.width}×${state.basemap.height}"
                    !state.realMap -> "已关闭"
                    state.lastParking == null -> "缺停车位置（骑行记录为空）"
                    else -> "等待拉取"
                },
                if (state.basemap != null) t.pri else t.sub
            )
            InfoRow(
                "最后停车点",
                state.lastParking?.let { p ->
                    (p.endAddress ?: p.beginAddress ?: "已定位").take(22)
                } ?: "—",
                if (state.lastParking != null) t.pri else t.dim
            )
            InfoRow("累计里程", state.accountMileage?.let { String.format(java.util.Locale.US, "%.0f km", it.totalKm) } ?: "—")
            InfoRow("累计减碳", state.accountMileage?.let { String.format(java.util.Locale.US, "%.1f kg", it.totalCo2) } ?: "—")
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(11.dp))
                        .background(t.priDim).border(1.dp, t.priLine, RoundedCornerShape(11.dp))
                        .clickable {
                            val err = vm.verifyAmapKey()
                            vm.notice(err?.let { "key 不可用：$it" } ?: "key 可用")
                        },
                    contentAlignment = Alignment.Center
                ) { Text("测试 key", color = t.pri, fontSize = 11.5.sp) }
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(11.dp))
                        .background(t.card2).border(1.dp, t.line, RoundedCornerShape(11.dp))
                        .clickable { vm.loadBasemap(force = true) },
                    contentAlignment = Alignment.Center
                ) { Text("重新拉底图", color = t.sub, fontSize = 11.5.sp) }
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 功能入口 ----
        SectionHeader("车机与语音")
        YCard(Modifier.fillMaxWidth(), padding = 4.dp) {
            SettingRow("车机屏预览与推图", "4 套主题 · 1280×640 · 帧率自适应", Glyph.MAP) {
                YIcon(Glyph.CHEVRON, 15.dp, t.dim, modifier = Modifier.clickable { onOpenHud() })
            }
            Divider()
            SettingRow("语音助手", "唤醒词、音色、指令库", Glyph.MIC) {
                YIcon(Glyph.CHEVRON, 15.dp, t.dim, modifier = Modifier.clickable { onOpenVoice() })
            }
            Divider()
            SettingRow("车型适配", "${Seed.models.size} 台车型库 · 当前基准车", Glyph.GAUGE) {
                YIcon(Glyph.CHEVRON, 15.dp, t.dim, modifier = Modifier.clickable { onOpenModels() })
            }
            Divider()
            SettingRow("极客台", "实时字段 · 广播 · 指令发送器", Glyph.TUNE) {
                YIcon(Glyph.CHEVRON, 15.dp, t.dim, modifier = Modifier.clickable { onOpenGeek() })
            }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 权限 ----
        SectionHeader("权限与兼容", "按需申请")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                listOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.POST_NOTIFICATIONS,
                    Manifest.permission.RECORD_AUDIO
                )
            } else {
                listOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.RECORD_AUDIO
                )
            }
            perms.forEach { p ->
                val granted = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p.substringAfterLast('.'), color = t.sub, fontSize = 10.5.sp, modifier = Modifier.weight(1f))
                    YChip(if (granted) "已授权" else "未授权", if (granted) t.pri else t.warm)
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(11.dp))
                    .background(t.card2).border(1.dp, t.line2, RoundedCornerShape(11.dp))
                    .clickable { permLauncher(perms.toTypedArray()) },
                contentAlignment = Alignment.Center
            ) { Text("申请缺失权限", color = t.text, fontSize = 11.5.sp) }
        }

        Spacer(Modifier.height(15.dp))

        // ---- 小组件 ----
        SectionHeader("桌面小组件", "2 种尺寸")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WidgetPreview(Modifier.weight(1f), "78", "%", "剩余电量")
            WidgetPreview(Modifier.weight(1f), "62", "km", "剩余续航")
        }

        Spacer(Modifier.height(15.dp))

        // ---- 通用 ----
        SectionHeader("通用", "8 项")
        YCard(Modifier.fillMaxWidth(), padding = 4.dp) {
            SettingRow("超速提醒", "按车况里的车速本地判断，不依赖模块", Glyph.BOLT) {
                YSwitch(state.speedAlertOn) {
                    vm.setSpeedAlert(it, state.speedAlertKmh, 30)
                }
            }
            Divider()
            SettingRow(
                "提醒阈值",
                if (state.speedAlertCount > 0) "本次已提醒 ${state.speedAlertCount} 次 · 冷却 30 秒"
                else "超过阈值即提醒 · 冷却 30 秒",
                Glyph.GAUGE
            ) {
                val steps = listOf(20, 25, 30, 35, 40, 50)
                Text(
                    "${state.speedAlertKmh} km/h  ›",
                    color = if (state.speedAlertOn) t.pri else t.dim,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable {
                        val i = steps.indexOf(state.speedAlertKmh).coerceAtLeast(0)
                        val next = steps[(i + 1) % steps.size]
                        vm.setSpeedAlert(state.speedAlertOn, next, 30)
                    }
                )
            }
            Divider()
            SettingRow(
                "续航校正",
                if (state.rangeFactor >= 0.99f) "按云端原值显示"
                else "云端 ${state.telemetry.rangeRawKm.toInt()} km → ${state.telemetry.rangeKm.toInt()} km",
                Glyph.CHART
            ) {
                val factors = listOf(1.0f, 0.85f, 0.7f, 0.55f, 0.45f)
                Text(
                    if (state.rangeFactor >= 0.99f) "原值  ›" else "×${"%.2f".format(state.rangeFactor)}  ›",
                    color = if (state.rangeFactor >= 0.99f) t.dim else t.warm,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable {
                        val i = factors.indexOfFirst { kotlin.math.abs(it - state.rangeFactor) < 0.01f }
                        vm.setRangeFactor(factors[((if (i < 0) 0 else i) + 1) % factors.size])
                    }
                )
            }
            Divider()
            SettingRow("单位与格式", "公里 / 24 小时制", Glyph.TUNE) {
                YIcon(Glyph.CHEVRON, 15.dp, t.dim)
            }
            Divider()
            SettingRow("消息通知", "震动报警、低电量、OTA", Glyph.BELL) {
                YSwitch(notifyOn) { notifyOn = it; vm.notice(if (it) "通知已开启" else "通知已关闭") }
            }
            Divider()
            SettingRow("动态壁纸", "车机屏支持 MP4 背景", Glyph.MAP) {
                YSwitch(wallpaperOn) { wallpaperOn = it }
            }
            Divider()
            SettingRow("隐私", "数据仅在本机处理，不上传第三方", Glyph.SHIELD) {
                YIcon(Glyph.CHEVRON, 15.dp, t.dim)
            }
            Divider()
            SettingRow("关于与开源许可", "2026.12.09 · 第三方非官方工具", Glyph.INFO) {
                YIcon(Glyph.CHEVRON, 15.dp, t.dim)
            }
        }

        Spacer(Modifier.height(16.dp))
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(t.priDim), contentAlignment = Alignment.Center) {
                    YIcon(Glyph.BOLT, 16.dp, t.pri)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("雅迪车况台", color = t.text, fontSize = 12.5.sp)
                    Text("非雅迪官方产品 · 自用工具", color = t.dim, fontSize = 9.5.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("蓝牙协议解析", color = t.dim, fontSize = 9.sp)
                Text("MIT", color = t.sub, fontSize = 9.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("yadea-dashboard（协议参考）", color = t.dim, fontSize = 9.sp)
                Text("MIT", color = t.sub, fontSize = 9.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("高德地图", color = t.dim, fontSize = 9.sp)
                Text(
                    if (state.basemap != null) "Web 服务 · 已接入" else "Web 服务 · 待拉取",
                    color = if (state.basemap != null) t.pri else t.sub, fontSize = 9.sp
                )
            }
        }

        Spacer(Modifier.height(22.dp))
    }

    if (showAccount && account != null) {
        AccountDialog(
            acc = account,
            vehicles = state.vehicles.size,
            onClose = { showAccount = false },
            onLogout = {
                showAccount = false
                vm.logout()
            }
        )
    }
}

/** key 脱敏：只露前后各 4 位，够认出来但截图发出去不泄露 */
private fun maskKey(k: String): String {
    if (k.isBlank()) return "未配置"
    if (k.length <= 10) return k
    return "${k.take(4)}…${k.takeLast(4)}"
}

@Composable
private fun ChannelOption(title: String, desc: String, selected: Boolean, onClick: () -> Unit) {    val t = LocalTokens.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
            .background(if (selected) t.priDim else t.card2)
            .border(1.dp, if (selected) t.priLine else t.line, RoundedCornerShape(13.dp))
            .clickable { onClick() }
            .padding(11.dp)
    ) {
        Box(
            Modifier.size(16.dp).clip(CircleShape)
                .border(1.4.dp, if (selected) t.pri else t.dim, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Box(Modifier.size(8.dp).clip(CircleShape).background(t.pri))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = if (selected) t.pri else t.text, fontSize = 11.5.sp)
            Spacer(Modifier.height(3.dp))
            Text(desc, color = t.dim, fontSize = 9.5.sp, lineHeight = 14.sp)
        }
    }
}

@Composable
private fun InfoRow(k: String, v: String, color: androidx.compose.ui.graphics.Color? = null) {
    val t = LocalTokens.current
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(k, color = t.dim, fontSize = 10.sp, modifier = Modifier.width(86.dp))
        Text(v, color = color ?: t.sub, fontSize = 10.sp)
    }
}

@Composable
private fun WidgetPreview(modifier: Modifier, value: String, unit: String, label: String) {
    val t = LocalTokens.current
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(t.card2)
            .border(1.dp, t.line, RoundedCornerShape(18.dp)).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = t.text, fontSize = 26.sp, style = NumberStyle)
            Text(unit, color = t.sub, fontSize = 10.sp, modifier = Modifier.padding(bottom = 3.dp, start = 2.dp))
        }
        Text(label, color = t.dim, fontSize = 9.5.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

/** 账号详情：会话信息 + 退出登录。退出后整 App 回到登录页，车况不再显示 */
@Composable
private fun AccountDialog(
    acc: YadeaAccount,
    vehicles: Int,
    onClose: () -> Unit,
    onLogout: () -> Unit
) {
    val t = LocalTokens.current
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = t.card,
        titleContentColor = t.text,
        textContentColor = t.sub,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(t.priDim), contentAlignment = Alignment.Center) {
                    YIcon(Glyph.USER, 18.dp, t.pri)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(acc.nickname, fontSize = 15.sp, color = t.text)
                    Text(acc.maskedPhone, fontSize = 10.sp, color = t.dim)
                }
            }
        },
        text = {
            Column {
                InfoRow("UID", acc.shortUid)
                InfoRow("登录方式", if (acc.channel == "本地模拟") "手机号 + 验证码（演示）" else "密码登录 · 雅迪云端")
                InfoRow("登录时间", SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(acc.loginAt)))
                InfoRow("会话", acc.tokenHead)
                InfoRow("账号车辆", "$vehicles 台")
                Spacer(Modifier.height(6.dp))
                Text(
                    "退出后本机不再保留会话，车况页会回到登录页；账号里的车辆不会受影响。",
                    fontSize = 9.5.sp, color = t.warm, lineHeight = 15.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onLogout) { Text("退出登录", color = t.danger, fontSize = 12.sp) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text("关闭", color = t.sub, fontSize = 12.sp) }
        }
    )
}

@Composable
private fun InfoRow(k: String, v: String) {
    val t = LocalTokens.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(k, color = t.dim, fontSize = 10.sp, modifier = Modifier.width(76.dp))
        Text(v, color = t.sub, fontSize = 10.sp)
    }
}

