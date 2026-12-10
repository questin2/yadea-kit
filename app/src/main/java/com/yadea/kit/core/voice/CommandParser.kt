package com.yadea.kit.core.voice

import com.yadea.kit.core.model.ControlCommand

enum class VoiceIntent(val label: String) {
    NAVIGATE("导航"),
    CONTROL("控车"),
    QUERY("车况"),
    SYSTEM("系统"),
    UNKNOWN("未识别")
}

enum class QueryKind { SOC, RANGE, PARK, TODAY }

data class ParsedCommand(
    val intent: VoiceIntent,
    val query: QueryKind? = null,
    val command: ControlCommand? = null,
    val target: String? = null,
    val system: String? = null,
    val confidence: Float = 0f,
    val raw: String = ""
)

/**
 * 本地指令解析：纯规则 + 词典，不联网、不吃电、结果确定。
 * 文法见《技术方案 v1.0》§4.1。
 * confidence < 0.6 时由上层反问一次，绝不瞎执行（骑行中误执行比不执行危险）。
 */
object CommandParser {

    private val navPrefix = listOf("导航到", "导航去", "导航", "带我", "我要去", "去")

    fun parse(input: String): ParsedCommand {
        val raw = input.trim()
        if (raw.isBlank()) return ParsedCommand(VoiceIntent.UNKNOWN, raw = raw)
        // 去掉标点，保留中文与字母数字
        val text = raw.replace(Regex("[\\s，。！？、,.!?]"), "")

        // ---- 系统 ----
        when {
            text.contains("静音") -> return ParsedCommand(VoiceIntent.SYSTEM, system = "mute", confidence = 0.92f, raw = raw)
            text.contains("大声") || text.contains("大点声") ->
                return ParsedCommand(VoiceIntent.SYSTEM, system = "louder", confidence = 0.9f, raw = raw)
            text.contains("小声") || text.contains("小点声") ->
                return ParsedCommand(VoiceIntent.SYSTEM, system = "quieter", confidence = 0.9f, raw = raw)
            text == "取消" || text.contains("结束导航") || text.contains("退出导航") ->
                return ParsedCommand(VoiceIntent.SYSTEM, system = "cancel", confidence = 0.9f, raw = raw)
        }

        // ---- 车况问答（问句优先于控车，避免「还剩多少电」被当成控车）----
        when {
            text.contains("多少电") || text.contains("剩多少电量") || text.contains("电量") ->
                return ParsedCommand(VoiceIntent.QUERY, query = QueryKind.SOC, confidence = 0.93f, raw = raw)
            text.contains("能骑多远") || text.contains("续航") || text.contains("能跑多远") ->
                return ParsedCommand(VoiceIntent.QUERY, query = QueryKind.RANGE, confidence = 0.92f, raw = raw)
            text.contains("停哪") || text.contains("车在哪") || text.contains("在哪儿") ->
                return ParsedCommand(VoiceIntent.QUERY, query = QueryKind.PARK, confidence = 0.9f, raw = raw)
            text.contains("今天骑") || text.contains("今天里程") || text.contains("今日里程") ->
                return ParsedCommand(VoiceIntent.QUERY, query = QueryKind.TODAY, confidence = 0.9f, raw = raw)
        }

        // ---- 控车 ----
        val open = text.startsWith("打开") || text.startsWith("开") || text.startsWith("开启")
        val close = text.startsWith("关上") || text.startsWith("关") || text.startsWith("关闭")

        if (text.contains("定速巡航") || text.contains("巡航")) {
            val cmd = if (close) ControlCommand.CRUISE_OFF else ControlCommand.CRUISE_ON
            return ParsedCommand(VoiceIntent.CONTROL, command = cmd, confidence = 0.9f, raw = raw)
        }
        if (text.contains("座桶") || text.contains("座垫")) {
            return ParsedCommand(VoiceIntent.CONTROL, command = ControlCommand.SEAT_OPEN, confidence = 0.94f, raw = raw)
        }
        if (text.contains("锁车") || text.contains("上锁")) {
            return ParsedCommand(VoiceIntent.CONTROL, command = ControlCommand.LOCK, confidence = 0.95f, raw = raw)
        }
        if (text.contains("解锁") || text.contains("开锁")) {
            return ParsedCommand(VoiceIntent.CONTROL, command = ControlCommand.UNLOCK, confidence = 0.95f, raw = raw)
        }
        if (text.contains("寻车") || text.contains("找车") || text.contains("响铃")) {
            return ParsedCommand(VoiceIntent.CONTROL, command = ControlCommand.FIND, confidence = 0.93f, raw = raw)
        }
        if (text.contains("设防") || text.contains("布防")) {
            return ParsedCommand(VoiceIntent.CONTROL, command = ControlCommand.ARM, confidence = 0.9f, raw = raw)
        }
        if (open && (text.contains("大灯") || text.contains("车灯"))) {
            // 文档未给大灯控制指令，标记为低置信度，由上层提示「暂不支持」
            return ParsedCommand(VoiceIntent.CONTROL, target = "大灯", confidence = 0.4f, raw = raw)
        }
        if (text.contains("开机") || text.contains("启动")) {
            return ParsedCommand(VoiceIntent.CONTROL, command = ControlCommand.POWER_ON, confidence = 0.88f, raw = raw)
        }
        if (text.contains("关机") || text.contains("熄火")) {
            return ParsedCommand(VoiceIntent.CONTROL, command = ControlCommand.POWER_OFF, confidence = 0.85f, raw = raw)
        }

        // ---- 导航 ----
        for (p in navPrefix) {
            if (text.startsWith(p) && text.length > p.length) {
                val target = text.removePrefix(p)
                if (target.isNotBlank()) {
                    val conf = if (p.length >= 2) 0.92f else 0.72f
                    return ParsedCommand(VoiceIntent.NAVIGATE, target = target, confidence = conf, raw = raw)
                }
            }
        }
        if (text.contains("回家")) {
            return ParsedCommand(VoiceIntent.NAVIGATE, target = "家", confidence = 0.9f, raw = raw)
        }
        if (text.contains("导航")) {
            return ParsedCommand(VoiceIntent.NAVIGATE, target = text.replace("导航", ""), confidence = 0.6f, raw = raw)
        }

        return ParsedCommand(VoiceIntent.UNKNOWN, confidence = 0.2f, raw = raw)
    }
}
