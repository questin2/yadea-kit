package com.yadea.kit.core.cloud

import com.yadea.kit.core.auth.BoundVehicle
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 云端车辆对象 → 界面的 [BoundVehicle]。
 *
 * 原则：云端没有的字段就留空（0 / "—"），不拿设计稿里的假数据顶上。
 * 车名用 bikeNickName 原样显示，用户才能和官方 App 对得上。
 */
internal object CloudMap {

    private val CN = ZoneId.of("Asia/Shanghai")

    private val TIME_FORMATS = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
    )

    /** 超过这个时长没上报，就只当离线快照看 */
    private const val ONLINE_WINDOW_MS = 24 * 60 * 60 * 1000L

    fun toVehicle(
        o: JSONObject,
        today: CloudToday? = null,
        odoKm: Double? = null
    ): BoundVehicle {
        val vin = o.str("vin", "frameNo", "vinCode") ?: ""
        val modelName = o.str("modelName", "bikeModelName", "modelNameCn") ?: "雅迪电动车"
        val displayName = o.str("bikeNickName", "nickName", "bikeName") ?: modelName
        val reportedAt = parseTime(o.str("updateTime", "lastReportTime", "gpsTime"))
        val online = reportedAt != null && System.currentTimeMillis() - reportedAt < ONLINE_WINDOW_MS

        return BoundVehicle(
            deviceId = vin.ifBlank { modelName },
            displayName = displayName,
            modelName = modelName,
            modelId = modelIdOf(modelName),
            plate = o.str("plateNumber", "plateNo", "carPlate", "licensePlate", "plateCode")
                ?: "未绑定车牌",
            vin = vin.ifBlank { "—" },
            battery = batteryOf(o),
            screen = "5″ 1280×640",
            protocol = "云端快照",
            color = o.str("color", "colorName") ?: "—",
            online = online,
            boundAt = o.str("createTime", "bindTime", "bindingTime")?.take(10) ?: "—",
            odoKm = odoKm ?: 0.0,
            soc = (o.num("soc1", "soc", "batterySoc") ?: 0.0).toInt().coerceIn(0, 100),
            // 云端不下发 SOH，留 0 让界面显示「—」，别编一个 96% 出来
            soh = (o.num("soh", "battSoh", "batterySoh", "soh1") ?: 0.0).toInt(),
            rangeKm = o.num("remMileage", "remainMileage", "restMileage") ?: 0.0,
            todayKm = today?.km ?: 0.0,
            todayRides = today?.rides ?: 0,
            lastReportAt = reportedAt ?: 0L
        )
    }

    /** 电量类型 + 电池组数，云端字段各车型命名不一致，取到哪个算哪个。 */
    private fun batteryOf(o: JSONObject): String {
        val type = o.str("battType", "batteryType", "batteryModel")
        val count = o.num("batteryCount")?.toInt()?.takeIf { it > 0 }
        val parts = listOfNotNull(type, count?.let { "${it} 组" })
        return if (parts.isEmpty()) "—" else parts.joinToString(" · ")
    }

    /** 云端只给中文车型名，映射到本工程的字段配置表；匹配不上就用基准车型。 */
    private fun modelIdOf(modelName: String): String {
        val n = modelName.uppercase()
        return when {
            n.contains("白鲨") || n.contains("BS") -> "baisha-90m"
            n.contains("S80") || n.contains("星舰") -> "s80"
            n.contains("S9") || n.contains("冠能") -> "s9-max"
            n.contains("G6") -> "g6"
            n.contains("G5") -> "g5ii-prom"
            else -> "g5ii-prom"
        }
    }

    private fun parseTime(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val text = raw.trim().replace('/', '-')
        for (fmt in TIME_FORMATS) {
            runCatching {
                val dt = LocalDateTime.parse(text.take(19), fmt)
                return dt.atZone(CN).toInstant().toEpochMilli()
            }
        }
        return null
    }
}
