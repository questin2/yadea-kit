package com.yadea.kit.core.model

/** 数据来自哪条通道，优先级 BLE > LIVE > CLOUD */
enum class Channel(val label: String, val short: String) {
    BLE("蓝牙直连", "BLE"),
    LIVE("实时通道", "LIVE"),
    CLOUD("云端轮询", "CLOUD"),
    NONE("未连接", "—")
}

/**
 * 车辆遥测快照。
 * 易反语义集中在这里定义一次，全局只此一处：
 *  - parkingStatus 0 = 已锁，1 = 未锁
 *  - onOffStatus   11 = 开机
 */
data class Telemetry(
    val soc: Int = 78,
    val rangeKm: Double = 62.0,
    /**
     * 云端原始续航。部分车型虚标严重（66% 报 170 km，实测约 88 km），
     * 所以展示值走 [rangeKm]（= 原值 × 校正系数），这里留一份原值防止重复相乘。
     */
    val rangeRawKm: Double = 0.0,
    val voltage: Double = 74.3,
    val tempC: Int = 32,
    val soh: Int = 96,
    val cycles: Int = 128,
    val cycleRated: Int = 600,
    val dodPercent: Int = 91,
    val avgTripKm: Double = 71.2,
    val speedKmh: Double = 0.0,
    val gear: Int = 2,
    val odoKm: Double = 1234.5,
    val todayKm: Double = 12.4,
    val todayRides: Int = 3,
    val todayMinutes: Int = 108,
    val motorW: Int = 312,
    val motorTempC: Int = 41,
    val remainingChargeKm: Double = 72.0,
    val currentA: Double = 1.84,
    val mode: String = "通勤",
    val parkingStatus: Int = 0,
    val onOffStatus: Int = 11,
    val cruiseOn: Boolean = false,
    val tcsOn: Boolean = true,
    val hdcOn: Boolean = false,
    val energyRecovery: Int = 2,
    val brakeState: Int = 0,
    val ldwState: Int = 0,
    val batteryFault: Int = 0,
    val chargeState: Int = 0,
    val gpsValid: Boolean = true,
    val plate: String = "赣C·A2F73",
    val vin: String = "LYDCE2F0XPA0008721"
) {
    val isLocked: Boolean get() = parkingStatus == 0
    val isPoweredOn: Boolean get() = onOffStatus == 11
    val socColor: Int get() = when {
        soc <= 15 -> 2
        soc <= 30 -> 1
        else -> 0
    }
}

data class LinkState(
    val channel: Channel = Channel.BLE,
    val connected: Boolean = true,
    val rssi: Int = -58,
    val latencyMs: Int = 42,
    val packets: Int = 1264,
    val mtu: Int = 247,
    val framesPerSec: Int = 12,
    val cloudOnline: Boolean = true,
    val cloudLatencyMs: Int = 120,
    val cloudPackets: Int = 37,
    val cloudLastSyncSec: Int = 25,
    val realtimeReady: Boolean = true,
    val realtimeVersion: String = "v1.4.2",
    val moduleInput: String = "LSPatch / Root",
    val targetAppVersion: String = "v3.4.1"
)

enum class ReceiptStatus(val label: String) {
    PENDING("下发中"),
    OK("已执行"),
    FAIL("失败")
}

data class Receipt(
    val id: Long,
    val time: String,
    val command: String,
    val status: ReceiptStatus,
    val costMs: Long = 0,
    val note: String = ""
)

enum class LogLevel(val tag: String) {
    STATUS("STATUS"),
    CONTROL("CONTROL"),
    AUTH("AUTH"),
    CLOUD("CLOUD"),
    SPEED("SPEED"),
    BLE("BLE")
}

data class LogEvent(
    val time: String,
    val level: LogLevel,
    val summary: String,
    val source: String
)

data class Trip(
    val day: String,
    val title: String,
    val tag: String?,
    val km: Double,
    val minutes: Int,
    val avgSpeed: Double,
    val whPerKm: Double
)

data class DayStat(val label: String, val km: Float, val wh: Float)

data class VehicleModelCfg(
    val id: String,
    val name: String,
    val screen: String,
    val protocol: String,
    val adapt: Int,
    val total: Int,
    val note: String,
    val verified: Boolean,
    val base: Boolean = false
)

/**
 * CONTROL 广播指令。
 *
 * [verified] 的含义很关键：上游外部模块已经实现并跑通过的标 true，
 * 其余是我按命名规律推的，官方 `t()` 映射表认不认是未知数 —— 发出去可能被
 * 当作未知命令丢掉。UI 必须把未确证的标出来，不能让用户以为按了就一定生效。
 *
 * 已确证范围（实测跑通的指令集）：
 *   SCOOTER_LOCK / SCOOTER_UNLOCK
 *   SCOOTER_GEAR_1 ~ 6      （param 对应 0–5）
 *   SCOOTER_OPEN_CRUISE_CONTROL / SCOOTER_CLOSE_CRUISE_CONTROL
 *   SCOOTER_ENERGY_RECOVERY_1 ~ 3   **只有三档，没有第 4 档**
 *   disconnect
 *   connect_scooter / connect_bicycle   （extra `mac`）
 *
 * 相对上一版修正了三处：
 *   1. 巡航从「未确证」改为确证（README 明确列出）
 *   2. 能量回收从 1~4 改为 1~3（第 4 档上游不存在，之前那个是我加的）
 *   3. 档位补上 param（0–5），之前只发 command 不带 param，模块拿到的是默认 0
 */
enum class ControlCommand(
    val wire: String,
    val label: String,
    val dangerous: Boolean = false,
    /** 上游已实现并验证；false = 推测值，可能被丢弃 */
    val verified: Boolean = true,
    /** 需要额外参数的说明，UI 用来提示 */
    val note: String? = null,
    /** 随广播发出的 param 整数；-1 表示不带 */
    val param: Int = -1
) {
    LOCK("SCOOTER_LOCK", "锁车"),
    UNLOCK("SCOOTER_UNLOCK", "解锁", dangerous = true),

    // ---- 以下 5 条上游 README 没有列出，命令名仍是按 SCOOTER_ 前缀推的 ----
    POWER_ON("SCOOTER_POWER_ON", "开机", verified = false, note = "模块未提供该命令，可能被丢弃"),
    POWER_OFF("SCOOTER_POWER_OFF", "关机", dangerous = true, verified = false, note = "模块未提供该命令，可能被丢弃"),
    SEAT_OPEN("SCOOTER_OPEN_SEAT", "打开座桶", verified = false, note = "模块未提供该命令，可能被丢弃"),
    FIND("SCOOTER_FIND", "寻车响铃", verified = false, note = "模块未提供该命令，可能被丢弃"),
    ARM("SCOOTER_ARM", "设防", verified = false, note = "模块未提供；BLE 层可用 5944…03 帧替代"),

    CRUISE_ON("SCOOTER_OPEN_CRUISE_CONTROL", "开定速巡航"),
    CRUISE_OFF("SCOOTER_CLOSE_CRUISE_CONTROL", "关定速巡航"),

    // 六档已确证，param 0–5
    GEAR_1("SCOOTER_GEAR_1", "档位 1", param = 0),
    GEAR_2("SCOOTER_GEAR_2", "档位 2", param = 1),
    GEAR_3("SCOOTER_GEAR_3", "档位 3", param = 2),
    GEAR_4("SCOOTER_GEAR_4", "档位 4", param = 3),
    GEAR_5("SCOOTER_GEAR_5", "档位 5", param = 4),
    GEAR_6("SCOOTER_GEAR_6", "档位 6", param = 5),

    // 能量回收只到三档
    RECOVERY_1("SCOOTER_ENERGY_RECOVERY_1", "能量回收 关", param = 1),
    RECOVERY_2("SCOOTER_ENERGY_RECOVERY_2", "能量回收 弱", param = 2),
    RECOVERY_3("SCOOTER_ENERGY_RECOVERY_3", "能量回收 中", param = 3),

    /** 连车：需要 mac，走 connectVehicle() 而不是直接发 */
    CONNECT_SCOOTER("connect_scooter", "连接滑板车", note = "需要 mac"),
    CONNECT_BICYCLE("connect_bicycle", "连接自行车", note = "需要 mac"),

    /** 不是控制命令：走独立的 UPDATE 广播让模块重播一次状态 */
    UPDATE("SCOOTER_UPDATE_STATUS", "请求刷新"),
    /** 确证：VehicleControlReceiver 里 disconnect 分支 */
    DISCONNECT("disconnect", "断开连接")
}

/** 极客台指令发送器里的下拉项（不含档位/回收，避免列表过长） */
val SenderCommands = listOf(
    ControlCommand.LOCK,
    ControlCommand.UNLOCK,
    ControlCommand.CRUISE_ON,
    ControlCommand.CRUISE_OFF,
    ControlCommand.POWER_ON,
    ControlCommand.POWER_OFF,
    ControlCommand.SEAT_OPEN,
    ControlCommand.FIND,
    ControlCommand.ARM,
    ControlCommand.UPDATE,
    ControlCommand.DISCONNECT
)

/** 8 个可独立开关的车机组件，顺序即设置页顺序 */
enum class HudWidget(val key: String, val label: String, val hint: String) {
    SPEED("speed", "车速卡", "大数字 / 双圆表"),
    TURN("turn", "转向卡", "下一步动作与距离"),
    ETA("eta", "到达卡", "预计到达 / 剩余 / 用时"),
    BATTERY("battery", "电量卡", "电量、续航、电机电压"),
    ZOOM("zoom", "路口放大图", "交叉口示意"),
    TRAFFIC("traffic", "红绿灯", "读秒倒计时"),
    TELEMETRY("telemetry", "底部遥测条", "本次里程 / 时长 / 均速"),
    MUSIC("music", "音乐条", "车机媒体信息")
}

data class HudSettings(
    val mode: String = "nav",              // nav / dock
    /** city = 内置城市夜景；none = 纯色；image = 用户自选背景图 */
    val background: String = "city",
    /** 用户背景图的本地路径（filesDir 下），background == "image" 时生效 */
    val bgImage: String? = null,
    val dim: Float = 0.34f,
    val fontScale: Float = 1f,
    val showTurn: Boolean = true,
    val showBattery: Boolean = true,
    val showZoom: Boolean = true,
    val showTelemetry: Boolean = true,
    val showTraffic: Boolean = true,
    val showSpeed: Boolean = true,
    val showEta: Boolean = true,
    val showMusic: Boolean = false
) {
    fun isOn(w: HudWidget): Boolean = when (w) {
        HudWidget.SPEED -> showSpeed
        HudWidget.TURN -> showTurn
        HudWidget.ETA -> showEta
        HudWidget.BATTERY -> showBattery
        HudWidget.ZOOM -> showZoom
        HudWidget.TRAFFIC -> showTraffic
        HudWidget.TELEMETRY -> showTelemetry
        HudWidget.MUSIC -> showMusic
    }

    fun with(w: HudWidget, on: Boolean): HudSettings = when (w) {
        HudWidget.SPEED -> copy(showSpeed = on)
        HudWidget.TURN -> copy(showTurn = on)
        HudWidget.ETA -> copy(showEta = on)
        HudWidget.BATTERY -> copy(showBattery = on)
        HudWidget.ZOOM -> copy(showZoom = on)
        HudWidget.TRAFFIC -> copy(showTraffic = on)
        HudWidget.TELEMETRY -> copy(showTelemetry = on)
        HudWidget.MUSIC -> copy(showMusic = on)
    }
}

data class PushStat(
    val bytes: Int,
    val ms: Long,
    val width: Int,
    val height: Int,
    val fps: Int
)

object Seed {
    val trips = listOf(
        Trip("09", "通勤 · 3 段", null, 12.4, 38, 21.2, 28.1),
        Trip("08", "通勤 + 买菜", null, 15.8, 51, 18.6, 30.4),
        Trip("07", "通勤 · 2 段", null, 11.2, 34, 19.8, 27.2),
        Trip("06", "环湖长跑", "长距离", 34.6, 96, 21.6, 26.4),
        Trip("05", "市区闲逛", null, 8.4, 42, 12.0, 33.8)
    )

    val week = listOf(
        DayStat("周一", 0.26f, 0.62f),
        DayStat("周二", 0.52f, 0.70f),
        DayStat("周三", 0.18f, 0.38f),
        DayStat("周四", 0.70f, 0.80f),
        DayStat("周五", 0.40f, 0.66f),
        DayStat("周六", 0.08f, 0.44f),
        DayStat("周日", 0.86f, 0.92f)
    )

    val receipts = listOf(
        Receipt(5, "14:32", "锁车", ReceiptStatus.OK, 400),
        Receipt(4, "14:30", "打开座桶锁", ReceiptStatus.OK, 600),
        Receipt(3, "12:08", "寻车响铃", ReceiptStatus.OK, 350),
        Receipt(2, "12:05", "设防开启", ReceiptStatus.PENDING, 0, "云端下发中"),
        Receipt(1, "09:15", "密码解锁", ReceiptStatus.FAIL, 0, "车辆离线")
    )

    val logs = listOf(
        LogEvent("09:41:07.1", LogLevel.STATUS, "soc:78 park:0 onOff:11", "com.yadea.smartmoto"),
        LogEvent("09:41:07.1", LogLevel.AUTH, "seq:9 push:true", "com.yadea.smartmoto"),
        LogEvent("09:41:05.4", LogLevel.CONTROL, "SCOOTER_LOCK", "com.yadea.smartmoto"),
        LogEvent("09:41:03.0", LogLevel.CLOUD, "route:3 nodes / 8.4 km", "云端"),
        LogEvent("09:41:01.5", LogLevel.SPEED, "speed:0.0 km/h", "com.yadea.smartmoto")
    )

    val models = listOf(
        VehicleModelCfg("g5ii-prom", "雅迪 G5Ⅱ Pro-M", "5″ 1280×640", "iRide v2", 24, 24, "基准车型", true, true),
        VehicleModelCfg("g5-pro", "雅迪 G5 Pro", "5″ 1280×640", "iRide v1", 20, 24, "无 TCS", true),
        VehicleModelCfg("g6", "雅迪 G6", "6″ 1024×600", "iRide v2", 21, 24, "无 HDC", true),
        VehicleModelCfg("baisha-90m", "白鲨 90-M", "6″ 1280×640", "iRide v2", 18, 24, "电池字段不同", true),
        VehicleModelCfg("s9-max", "冠能 S9 Max", "7″ 1024×600", "iRide v3", 10, 24, "未验证", false),
        VehicleModelCfg("s80", "冠能 S80 星舰", "7″ 1280×640", "iRide v3", 8, 24, "多主题", false)
    )

    val resolutions = listOf("1280×640", "1024×600", "800×480", "480×800")
}
