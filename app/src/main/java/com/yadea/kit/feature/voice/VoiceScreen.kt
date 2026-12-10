package com.yadea.kit.feature.voice

import android.Manifest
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yadea.kit.AppViewModel
import com.yadea.kit.core.data.AppState
import com.yadea.kit.core.design.LocalTokens
import com.yadea.kit.core.model.ControlCommand
import com.yadea.kit.core.voice.CommandParser
import com.yadea.kit.core.voice.ParsedCommand
import com.yadea.kit.core.voice.QueryKind
import com.yadea.kit.core.voice.SpeechInput
import com.yadea.kit.core.voice.VoiceEngine
import com.yadea.kit.core.voice.VoiceIntent
import com.yadea.kit.core.voice.VoiceTimbre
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

@Composable
fun VoiceScreen(
    vm: AppViewModel,
    state: AppState,
    prefill: String?,
    onBack: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenHud: () -> Unit
) {
    val t = LocalTokens.current
    val ctx = LocalContext.current

    val engine = remember { VoiceEngine(ctx) }
    DisposableEffect(Unit) {
        engine.init()
        onDispose { engine.release() }
    }

    var input by remember { mutableStateOf(prefill ?: "") }
    var lastParsed by remember { mutableStateOf<ParsedCommand?>(null) }
    var lastReply by remember { mutableStateOf<String?>(null) }
    var listening by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var pendingConfirm by remember { mutableStateOf<ControlCommand?>(null) }
    var timbre by remember { mutableStateOf(VoiceTimbre.DEFAULT) }
    var navSpeak by remember { mutableStateOf(true) }
    var speedAlert by remember { mutableStateOf(true) }
    var dnd by remember { mutableStateOf(false) }

    val currentState by rememberUpdatedState(state)
    val currentTimbre by rememberUpdatedState(timbre)

    val permission = rememberPermissionRequester { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true) {
            vm.notice("麦克风已授权，可以说话")
        } else {
            vm.notice("未授权麦克风，只能用文字输入")
        }
    }

    val speech = remember {
        SpeechInput(
            ctx = ctx,
            onPartial = { partial = it },
            onFinal = { text ->
                listening = false
                partial = ""
                input = text
                handleCommand(
                    text = text,
                    state = currentState,
                    onControl = { cmd, confirm -> if (confirm) pendingConfirm = cmd else vm.control(cmd) },
                    onNotice = { vm.notice(it) },
                    onParsed = { lastParsed = it },
                    onReply = { reply ->
                        lastReply = reply
                        engine.speak(reply, currentTimbre)
                    },
                    onNavigate = { target -> vm.notice("开始导航到 $target（高德 key 未接入，先用自绘底图演示）") }
                )
            },
            onError = { msg ->
                listening = false
                partial = ""
                vm.notice(msg)
            }
        )
    }

    DisposableEffect(Unit) { onDispose { speech.release() } }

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
                Text("语音助手", color = t.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("唤醒词：你好小迪 · 指令本地解析", color = t.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
            }
            YChip(if (engine.ready) "TTS 就绪" else "TTS 初始化", if (engine.ready) t.pri else t.warm)
        }

        // ---- 唤醒区 ----
        YCard(Modifier.fillMaxWidth(), padding = 18.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(96.dp).clip(CircleShape)
                        .background(if (listening) t.warmDim else t.priDim)
                        .border(1.dp, if (listening) t.warmLine else t.priLine, CircleShape)
                        .clickable {
                            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                                ctx, Manifest.permission.RECORD_AUDIO
                            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                permission(arrayOf(Manifest.permission.RECORD_AUDIO))
                            } else if (!speech.available) {
                                vm.notice("本机无语音识别引擎，请用下方文字输入")
                            } else {
                                listening = true
                                speech.start()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.size(70.dp).clip(CircleShape)
                            .border(1.dp, if (listening) t.warmLine else t.priLine, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        YIcon(Glyph.MIC, 30.dp, if (listening) t.warm else t.pri, 1.7.dp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    when {
                        listening -> partial.ifBlank { "在听…" }
                        engine.speaking -> "正在播报"
                        else -> "你好小迪"
                    },
                    color = t.text, fontSize = 16.sp, fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (partial.isNotBlank()) "松开即执行" else "点一下说话，或直接输入文字指令",
                    color = t.sub, fontSize = 10.5.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    YChip("免提优先")
                    YChip("半双工", t.warm)
                    YChip("25 km/h 以下识别")
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ---- 输入框 ----
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(13.dp))
                    .background(t.card2).border(1.dp, t.line, RoundedCornerShape(13.dp))
                    .padding(horizontal = 13.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (input.isBlank()) {
                    Text("说点什么，例如「导航回家」", color = t.dim, fontSize = 11.5.sp)
                }
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    textStyle = TextStyle(color = t.text, fontSize = 12.sp),
                    cursorBrush = SolidColor(t.pri),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.height(44.dp).clip(RoundedCornerShape(13.dp))
                    .background(t.priDim).border(1.dp, t.priLine, RoundedCornerShape(13.dp))
                    .clickable {
                        val text = input.ifBlank { return@clickable }
                        handleCommand(
                            text = text,
                            state = currentState,
                            onControl = { cmd, confirm -> if (confirm) pendingConfirm = cmd else vm.control(cmd) },
                            onNotice = { vm.notice(it) },
                            onParsed = { lastParsed = it },
                            onReply = { reply ->
                                lastReply = reply
                                engine.speak(reply, currentTimbre)
                            },
                            onNavigate = { target -> vm.notice("开始导航到 $target（高德 key 未接入，先用自绘底图演示）") }
                        )
                    }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) { Text("执行", color = t.pri, fontSize = 12.5.sp) }
        }

        // 二次确认
        pendingConfirm?.let { cmd ->
            Spacer(Modifier.height(9.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                    .background(t.dangerDim).border(1.dp, t.dangerLine, RoundedCornerShape(13.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${cmd.label} 需要二次确认", color = t.danger, fontSize = 11.5.sp)
                    Text("骑行中涉及安全的指令不直接执行", color = t.dim, fontSize = 9.5.sp)
                }
                Box(
                    Modifier.clip(RoundedCornerShape(9.dp)).background(t.card2)
                        .clickable { pendingConfirm = null }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) { Text("取消", color = t.sub, fontSize = 10.5.sp) }
                Spacer(Modifier.width(7.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(9.dp)).background(t.danger.copy(alpha = 0.2f))
                        .clickable { vm.control(cmd); pendingConfirm = null }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) { Text("确认${cmd.label}", color = t.danger, fontSize = 10.5.sp) }
            }
        }

        // 解析结果
        if (lastParsed != null || lastReply != null) {
            Spacer(Modifier.height(10.dp))
            YCard(Modifier.fillMaxWidth(), padding = 13.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    YLabel("解析结果")
                    Spacer(Modifier.weight(1f))
                    lastParsed?.let {
                        YChip(
                            it.intent.label,
                            if (it.confidence >= 0.6f) t.pri else t.warm
                        )
                    }
                }
                Spacer(Modifier.height(7.dp))
                val p = lastParsed
                if (p != null) {
                    Text(
                        "intent=${p.intent.name}  query=${p.query ?: "-"}  slots=${p.target ?: p.command?.wire ?: "-"}",
                        color = t.sub, fontSize = 9.5.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("confidence = ${String.format("%.2f", p.confidence)}", color = t.dim, fontSize = 9.5.sp)
                    Spacer(Modifier.height(8.dp))
                }
                if (lastReply != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(t.pri))
                        Spacer(Modifier.width(7.dp))
                        Text(lastReply!!, color = t.text, fontSize = 12.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ---- 快捷指令 ----
        SectionHeader("快捷指令", "点一下就走")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("导航回家", "还剩多少电", "打开座桶", "锁车").forEach { cmd ->
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(t.card).border(1.dp, t.line, RoundedCornerShape(10.dp))
                        .clickable {
                            input = cmd
                            handleCommand(
                                text = cmd,
                                state = currentState,
                                onControl = { c, confirm -> if (confirm) pendingConfirm = c else vm.control(c) },
                                onNotice = { vm.notice(it) },
                                onParsed = { lastParsed = it },
                                onReply = { reply ->
                                    lastReply = reply
                                    engine.speak(reply, currentTimbre)
                                },
                                onNavigate = { target -> vm.notice("开始导航到 $target（高德 key 未接入）") }
                            )
                        }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) { Text(cmd, color = t.sub, fontSize = 10.sp) }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ---- 音色 ----
        SectionHeader("音色", "系统 TTS + 本地变调")
        YCard(Modifier.fillMaxWidth(), padding = 12.dp) {
            VoiceTimbre.entries.forEachIndexed { i, v ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp))
                        .background(if (timbre == v) t.card3 else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { timbre = v }
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(16.dp).clip(CircleShape)
                            .border(1.4.dp, if (timbre == v) t.pri else t.dim, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (timbre == v) Box(Modifier.size(8.dp).clip(CircleShape).background(t.pri))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(v.label, color = if (timbre == v) t.text else t.sub, fontSize = 11.5.sp)
                        Text(v.desc, color = t.dim, fontSize = 9.sp)
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp)).background(t.card2)
                            .border(1.dp, t.line2, RoundedCornerShape(8.dp))
                            .clickable { engine.init(); engine.speak("你好，我是小迪，这是${v.label}的音色", v) }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) { Text("试听", color = t.sub, fontSize = 9.5.sp) }
                }
                if (i < VoiceTimbre.entries.size - 1) Divider()
            }
            if (engine.lastError != null) {
                Spacer(Modifier.height(8.dp))
                Text(engine.lastError!!, color = t.warm, fontSize = 9.5.sp)
            }
        }

        Spacer(Modifier.height(14.dp))

        // ---- 播报设置 ----
        SectionHeader("播报设置", "骑行场景")
        YCard(Modifier.fillMaxWidth(), padding = 4.dp) {
            Column(Modifier.padding(horizontal = 12.dp)) {
                SettingRow("导航语音播报", "转弯提前 300 / 150 / 50 m", Glyph.NAV) {
                    YSwitch(navSpeak) { navSpeak = it }
                }
                Divider()
                SettingRow("超速提醒", "按当前路段限速播报", Glyph.GAUGE) {
                    YSwitch(speedAlert) { speedAlert = it }
                }
                Divider()
                SettingRow("骑行中免打扰", "导航时静音微信 / 短信", Glyph.BELL) {
                    YSwitch(dnd) { dnd = it }
                }
                Divider()
                SettingRow("车机端字幕", "播报词同步显示在车机底部", Glyph.MAP) {
                    YChip("已开", t.pri)
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ---- 指令库 ----
        SectionHeader("指令库", "三类，够用")
        YCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            CommandGroup("导航", listOf("导航回家 / 去公司 / 导航到 <地点>"))
            Spacer(Modifier.height(9.dp))
            CommandGroup("控车", listOf("打开座桶 / 锁车 / 解锁 / 寻车 / 开定速巡航"))
            Spacer(Modifier.height(9.dp))
            CommandGroup("车况", listOf("还剩多少电 / 还能骑多远 / 车停哪了 / 今天骑了多远"))
            Spacer(Modifier.height(9.dp))
            CommandGroup("系统", listOf("静音 / 大声点 / 小点声 / 取消 / 结束导航"))
            Spacer(Modifier.height(10.dp))
            Text(
                "置信度 < 0.6 时只反问一次，绝不瞎执行 —— 骑行中误执行比不执行危险。",
                color = t.dim, fontSize = 9.5.sp, lineHeight = 15.sp
            )
        }

        Spacer(Modifier.height(22.dp))
    }
}

private fun handleCommand(
    text: String,
    state: AppState,
    onControl: (ControlCommand, Boolean) -> Unit,
    onNotice: (String) -> Unit,
    onParsed: (ParsedCommand) -> Unit,
    onReply: (String) -> Unit,
    onNavigate: (String) -> Unit
) {
    val p = CommandParser.parse(text)
    onParsed(p)
    val tel = state.telemetry

    if (p.confidence < 0.6f) {
        onReply("没太听清，你可以说：导航回家、还剩多少电、打开座桶")
        return
    }

    when (p.intent) {
        VoiceIntent.QUERY -> {
            val reply = when (p.query) {
                QueryKind.SOC -> "还剩 ${tel.soc}%，大概能骑 ${tel.rangeKm.toInt()} 公里"
                QueryKind.RANGE -> "按你最近的骑行习惯，还能骑 ${tel.rangeKm.toInt()} 公里"
                QueryKind.PARK -> "车停在 B 区 3 栋南门，离你 320 米，已停 2 小时 18 分"
                QueryKind.TODAY -> "今天骑了 ${String.format("%.1f", tel.todayKm)} 公里，${tel.todayRides} 次"
                else -> "暂时查不到这项数据"
            }
            onReply(reply)
        }

        VoiceIntent.NAVIGATE -> {
            val target = p.target ?: "目的地"
            onNavigate(target)
            onReply("开始导航到 $target，全程 8.4 公里，约 22 分钟")
        }

        VoiceIntent.CONTROL -> {
            val cmd = p.command
            if (cmd == null) {
                onReply("这个功能还没开放，我先记下了")
            } else {
                val needConfirm = cmd in listOf(
                    ControlCommand.UNLOCK, ControlCommand.SEAT_OPEN, ControlCommand.POWER_OFF
                )
                onControl(cmd, needConfirm)
                onReply(
                    if (needConfirm) "${cmd.label}需要你在屏幕上再确认一次"
                    else "好的，${cmd.label}"
                )
            }
        }

        VoiceIntent.SYSTEM -> {
            when (p.system) {
                "mute" -> {
                    onNotice("已静音播报")
                    onReply("已静音")
                }

                "louder" -> onReply("音量已调大")
                "quieter" -> onReply("音量已调小")
                "cancel" -> {
                    onNotice("已取消当前导航")
                    onReply("已结束导航")
                }

                else -> onReply("好的")
            }
        }

        VoiceIntent.UNKNOWN -> onReply("这个我还没学会，试试：打开座桶、导航回家")
    }
}

@Composable
private fun CommandGroup(title: String, lines: List<String>) {
    val t = LocalTokens.current
    Column {
        Text(title, color = t.pri, fontSize = 10.5.sp)
        lines.forEach { line ->
            Text(
                line, color = t.sub, fontSize = 10.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}
