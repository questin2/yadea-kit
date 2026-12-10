package com.yadea.kit.core.data

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import com.yadea.kit.core.model.LogEvent
import com.yadea.kit.core.model.LogLevel
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 与外部数据模块之间的广播契约（本仓库不含该模块，未接入时自动退回演示源）。
 *
 * 消息体结构：
 *   - 固定 6 个展示槽 key1..value6（中文名 + 带单位的字符串）
 *   - 顶层 soc / parkingStatus / onOffStatus
 *   - 其余遥测字段以同名字段平铺在同一个 JSON 里
 *     （totalBatteryVoltage、currentOdoValue、remainingMileage、cruiseControl…），
 *     这样「车况只够填 6 个槽位」的旧假设就不用成立，车况在这里就能拿全。
 *
 * 解析交给 [TelemetryMapper]；别名表里没有的字段原样留在 [ChannelStatus.raw] 里，
 * 实车跑起来在极客台能直接看到真实字段名，再回来补映射。
 *
 * 没有外部模块时 receiver 永远收不到消息，available 保持 false，仓库自动退回演示源。
 */
class ChannelBridge(
    private val ctx: Context,
    private val onStatus: (ChannelStatus) -> Unit,
    private val onLog: (LogEvent) -> Unit,
    private val onAccount: (JSONObject) -> Unit = {},
    private val onVehicles: (JSONArray) -> Unit = {},
    private val onApiRaw: (String) -> Unit = {},
    private val onModuleLog: (String) -> Unit = {},
    /** 外部通道下发的 token。只驻留内存，不落盘、不进日志。 */
    private val onToken: (String) -> Unit = {}
) {
    companion object {
        const val ACTION_STATUS = "com.yadea.kit.bridge.STATUS"
        const val ACTION_UPDATE = "com.yadea.kit.bridge.UPDATE"
        const val ACTION_CONTROL = "com.yadea.kit.bridge.CONTROL"
        const val ACTION_SPEED = "com.yadea.kit.bridge.SPEED_ALERT"
        const val ACTION_AUTH = "com.yadea.kit.bridge.AUTH"

        /** 外部模块回执的广播 */
        const val ACTION_KIT_AUTH = "com.yadea.kit.AUTH"
        const val ACTION_KIT_VEHICLES = "com.yadea.kit.VEHICLES"
        const val ACTION_KIT_API_RAW = "com.yadea.kit.API_RAW"
        const val ACTION_KIT_LOG = "com.yadea.kit.BRIDGE_LOG"
        const val ACTION_KIT_TOKEN = "com.yadea.kit.TOKEN"
        const val ACTION_KIT_REQUEST = "com.yadea.kit.AUTH_REQUEST"

        /** 外部数据模块住在官方 App 的进程里，控制广播必须发到它的包名 */
        private const val TARGET_PACKAGE = "com.yadea.smartmoto"

        /** buildJson() 里非数据字段，解析时跳过 */
        private val META_KEYS = setOf("title", "tag", "time") +
            (1..6).flatMap { listOf("key$it", "value$it") }
    }

    private var registered = false

    /** 是否真的收到过任何一条外部通道广播 */
    @Volatile
    var available: Boolean = false
        private set

    private val timeFmt = SimpleDateFormat("HH:mm:ss.S", Locale.CHINA)

    private fun log(level: LogLevel, summary: String): LogEvent =
        LogEvent(timeFmt.format(Date()), level, summary, TARGET_PACKAGE)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val i = intent ?: return
            try {
                available = true
                when (i.action) {
                    ACTION_STATUS -> handleStatus(i)
                    ACTION_AUTH -> onLog(log(LogLevel.AUTH, "init/key/seq 已收到（key 不落盘、不外传）"))
                    ACTION_SPEED -> onLog(
                        log(LogLevel.SPEED, "speed:${i.getFloatExtra("speed", 0f)} km/h")
                    )
                    ACTION_UPDATE -> onLog(log(LogLevel.STATUS, "UPDATE 请求刷新"))

                    // ---- 我们自己的模块发回来的 ----
                    ACTION_KIT_AUTH -> i.getStringExtra("data")?.let { raw ->
                        try {
                            onAccount(JSONObject(raw))
                        } catch (t: Throwable) {
                            onLog(log(LogLevel.AUTH, "账号 JSON 解析失败: ${t.message}"))
                        }
                    }

                    ACTION_KIT_VEHICLES -> i.getStringExtra("data")?.let { raw ->
                        try {
                            onVehicles(JSONArray(raw))
                        } catch (t: Throwable) {
                            onLog(log(LogLevel.CLOUD, "车辆列表 JSON 解析失败: ${t.message}"))
                        }
                    }

                    ACTION_KIT_API_RAW -> i.getStringExtra("data")?.let { onApiRaw(it) }

                    // token 不进日志，只报长度
                    ACTION_KIT_TOKEN -> i.getStringExtra("data")?.let { tk ->
                        onToken(tk)
                        onLog(log(LogLevel.AUTH, "已借到 token（${tk.length} 字符）"))
                    }

                    ACTION_KIT_LOG -> i.getStringExtra("msg")?.let { onModuleLog(it) }

                    else -> onLog(log(LogLevel.STATUS, "未知 action: ${i.action}"))
                }
            } catch (t: Throwable) {
                onLog(log(LogLevel.STATUS, "解析失败: ${t.javaClass.simpleName} ${t.message}"))
            }
        }
    }

    private fun handleStatus(i: Intent) {
        val raw = i.getStringExtra("data") ?: run {
            onLog(log(LogLevel.STATUS, "STATUS 缺少 data extra"))
            return
        }
        val o = JSONObject(raw)

        // 1) 全量原始字段（英文名 + 中文别名），跳过元字段与 6 个槽位本身
        val flat = LinkedHashMap<String, String>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k in META_KEYS || o.isNull(k)) continue
            flat[k] = o.opt(k)?.toString() ?: continue
        }

        // 2) 6 个展示槽作为兜底：key 是中文名，value 带单位
        //    同名原始字段存在时不覆盖 —— 原始字段是纯数字，更好解析
        for (idx in 1..6) {
            val k = o.optString("key$idx", "")
            val v = o.optString("value$idx", "")
            if (k.isBlank() || v.isBlank()) continue
            if (!flat.containsKey(k)) flat[k] = v
        }

        val patch = TelemetryMapper.map(flat)
        onStatus(ChannelStatus(patch, flat))

        val known = buildList {
            patch.soc?.let { add("soc:$it") }
            patch.voltage?.let { add("${it}V") }
            patch.currentA?.let { add("${it}A") }
            patch.powerW?.let { add("${it}W") }
            patch.speedKmh?.let { add("${it}km/h") }
            patch.odoKm?.let { add("odo:${it}km") }
            patch.rangeKm?.let { add("续航:${it}km") }
            patch.parkingStatus?.let { add("park:$it") }
            patch.onOffStatus?.let { add("onOff:$it") }
        }
        onLog(
            log(
                LogLevel.STATUS,
                if (known.isEmpty()) "STATUS 收到 ${flat.size} 个字段，暂无已知字段"
                else known.joinToString(" ") + " · 原始 ${flat.size} 项"
            )
        )
    }

    fun register() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_STATUS)
            addAction(ACTION_UPDATE)
            addAction(ACTION_SPEED)
            addAction(ACTION_AUTH)
            addAction(ACTION_KIT_AUTH)
            addAction(ACTION_KIT_VEHICLES)
            addAction(ACTION_KIT_API_RAW)
            addAction(ACTION_KIT_LOG)
            addAction(ACTION_KIT_TOKEN)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // 广播来自另一个 App（官方智行进程），必须显式声明 EXPORTED
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                ctx.registerReceiver(receiver, filter)
            }
            registered = true
        } catch (t: Throwable) {
            onLog(log(LogLevel.STATUS, "注册广播失败: ${t.message}"))
        }
    }

    fun unregister() {
        if (!registered) return
        try {
            ctx.unregisterReceiver(receiver)
        } catch (_: IllegalArgumentException) {
            // 已注销，忽略
        }
        registered = false
    }

    /**
     * 下发控车指令；返回是否成功把广播抛出去（不代表车收到了）。
     *
     * extra 键名严格对齐上游 VehicleControlReceiver：
     *   command : String  必填，SCOOTER_LOCK / SCOOTER_UNLOCK / SCOOTER_GEAR_1..6 / connect_scooter / disconnect
     *   param   : Int     默认 0
     *   mac     : String  仅 connect_scooter / connect_bicycle 需要
     * 少一个都收不到 —— 上游对 command 为 null 直接 return。
     */
    fun sendControl(command: String, param: Int = 0, mac: String = ""): Boolean {
        return try {
            val intent = Intent(ACTION_CONTROL).apply {
                setPackage(TARGET_PACKAGE)
                putExtra("command", command)
                putExtra("param", param)
                if (mac.isNotBlank()) putExtra("mac", mac)
            }
            ctx.sendBroadcast(intent)
            onLog(log(LogLevel.CONTROL, if (param != 0) "$command param=$param" else command))
            true
        } catch (t: Throwable) {
            onLog(log(LogLevel.CONTROL, "发送失败: ${t.message}"))
            false
        }
    }

    /** 连车。type: scooter / bicycle。mac 空串表示让模块用上次记住的设备。 */
    fun connectVehicle(type: String = "scooter", mac: String = ""): Boolean =
        sendControl(if (type == "bicycle") "connect_bicycle" else "connect_scooter", 0, mac)

    fun cancelScan(): Boolean = sendControl("cancel_scan")

    /** 向模块要一次账号与车辆列表（模块会重发它缓存的最近一次结果） */
    fun requestAuth() {
        try {
            ctx.sendBroadcast(
                Intent(ACTION_KIT_REQUEST)
                    // 告诉模块我们是谁，它回发时定向给我们 —— token 不做全系统广播
                    .putExtra("pkg", ctx.packageName)
                    .setPackage(TARGET_PACKAGE)
            )
            onLog(log(LogLevel.AUTH, "已请求 token / 账号 / 车辆列表"))
        } catch (t: Throwable) {
            onLog(log(LogLevel.AUTH, "取数请求发送失败: ${t.message}"))
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    fun requestUpdate(): Boolean {
        return try {
            val intent = Intent(ACTION_UPDATE).apply { setPackage(TARGET_PACKAGE) }
            ctx.sendBroadcast(intent)
            onLog(log(LogLevel.STATUS, "请求 UPDATE"))
            true
        } catch (t: Throwable) {
            onLog(log(LogLevel.STATUS, "UPDATE 发送失败: ${t.message}"))
            false
        }
    }
}
