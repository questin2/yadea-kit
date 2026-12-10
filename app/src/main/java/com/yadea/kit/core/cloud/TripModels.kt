package com.yadea.kit.core.cloud

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * 云端骑行记录模型。
 *
 * 字段名来自 ha-yadea 的实测（docs/API.md + api.py），服务端结构固定：
 *
 *   track-ride-detail/page-list  → records[].createDate / totalMileage / trackRideQueryVOList[]
 *   trackRideQueryVOList[]       → 一个「分段」，起止时间 + 里程 + 均速/极速 + 耗电 + 减碳
 *   track-ride/summary           → startDate / totalMileage / totalTrackTime / rideCount / maxSpeed
 *   track-ride-detail/lon-lat    → latitude / longitude / beginAddress / endAddress
 *
 * 原则同 CloudMap：云端没有的字段留空，不拿设计稿的数字顶上。
 */

/** 一段骑行。同一天可能有多段（早上去公司、晚上回家）。 */
data class RideSegment(
    val id: String,
    /** 出发时间，原样保留云端字符串（"2026-12-09 08:12:05"） */
    val startTime: String,
    val endTime: String,
    /** 里程 km */
    val km: Double,
    /** 骑行时长，秒 */
    val seconds: Int,
    val avgSpeed: Double?,
    val maxSpeed: Double?,
    /** 耗电 kWh（云端字段 consumePower） */
    val power: Double?,
    /** 减碳 kg */
    val co2: Double?,
    val from: String? = null,
    val to: String? = null,
    val points: Int = 0
) {
    /** "08:12 – 08:47" */
    val timeRange: String
        get() {
            val a = clock(startTime)
            val b = clock(endTime)
            return if (a.isBlank() || b.isBlank()) "—" else "$a – $b"
        }

    val minutes: Int get() = (seconds / 60).coerceAtLeast(0)

    private fun clock(raw: String): String {
        // "2026-12-09 08:12:05" / "2026-12-09T08:12:05"
        val t = raw.replace('T', ' ')
        return if (t.length >= 16) t.substring(11, 16) else ""
    }
}

/** 云端按天分组的记录（一天的多个分段）。 */
data class RideDay(
    val date: String,           // yyyy-MM-dd
    val km: Double,
    val seconds: Int,
    val segments: List<RideSegment>
) {
    val minutes: Int get() = seconds / 60
    val rides: Int get() = segments.size
    val label: String get() = date.takeLast(5).replace("-", "/")
}

/** summary 聚合行。type=1 日 / 2 周 / 3 月，结构相同。 */
data class RideSummaryRow(
    val startDate: String,
    val km: Double,
    val seconds: Int,
    val rides: Int,
    val maxSpeed: Double?
)

/** 轨迹上的一个 GPS 点。 */
data class TrackPoint(
    val lat: Double,
    val lon: Double,
    val beginAddress: String? = null,
    val endAddress: String? = null,
    val time: String? = null
)

/** 累计里程与减碳（App 首页「累计总里程 / 减碳」同源）。 */
data class AccountMileage(
    val totalKm: Double,
    val totalCo2: Double,
    val kgPerKm: Double?
)

/** 车的实时状态（getVehRealStatus，比 queryBindingBike 的列表快照更细）。 */
data class VehicleRealStatus(
    val soc: Int?,
    val rangeKm: Double?,
    val odoKm: Double?,
    val voltage: Double?,
    val chargeState: Int?,
    val lockState: Int?,
    val updateTime: String?,
    /** 云端原样保留，界面不认识的字段在极客台能直接看到 */
    val raw: Map<String, String> = emptyMap()
)

/** 电池详情（queryBattInfo）。 */
data class BattInfo(
    val soc: Int?,
    val soh: Int?,
    val cycles: Int?,
    val voltage: Double?,
    val temperature: Double?,
    val count: Int?,
    val raw: Map<String, String> = emptyMap()
)

// ---------------- 解析 ----------------

internal object TripParser {

    /**
     * page-list 响应 → 按天去重后的列表。
     * 服务端翻页边界会重复返回同一天，保留分段最多的那条（与 ha-yadea 一致）。
     */
    fun days(data: Any?): List<RideDay> {
        val records = recordsOf(data)
        val byDate = LinkedHashMap<String, JSONObject>()
        for (i in 0 until records.length()) {
            val rec = records.optJSONObject(i) ?: continue
            val date = rec.str("createDate", "date")?.take(10) ?: continue
            val segCount = rec.optJSONArray("trackRideQueryVOList")?.length() ?: 0
            val old = byDate[date]
            val oldCount = old?.optJSONArray("trackRideQueryVOList")?.length() ?: -1
            if (old == null || segCount > oldCount) byDate[date] = rec
        }
        return byDate.entries
            .sortedByDescending { it.key }
            .map { (date, rec) ->
                val segs = segments(rec.optJSONArray("trackRideQueryVOList"))
                RideDay(
                    date = date,
                    km = rec.num("totalMileage") ?: segs.sumOf { it.km },
                    seconds = (rec.num("totalTrackTime") ?: (segs.sumOf { it.seconds }.toDouble())).toInt(),
                    segments = segs
                )
            }
    }

    fun segments(arr: JSONArray?): List<RideSegment> {
        if (arr == null) return emptyList()
        val out = ArrayList<RideSegment>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val km = o.num("mileage") ?: 0.0
            if (km <= 0.0) continue          // 空段（推车/挪车）不占行程位
            out += RideSegment(
                id = o.str("id") ?: "$i",
                startTime = o.str("startTime") ?: "",
                endTime = o.str("endTime") ?: "",
                km = km,
                seconds = (o.num("trackTime") ?: 0.0).toInt(),
                avgSpeed = o.num("averageSpeed"),
                maxSpeed = o.num("maxSpeed"),
                power = o.num("consumePower"),
                co2 = o.num("co2Reduce")
            )
        }
        return out
    }

    fun summary(data: Any?): List<RideSummaryRow> {
        val rows = data as? JSONArray ?: return emptyList()
        val out = ArrayList<RideSummaryRow>(rows.length())
        for (i in 0 until rows.length()) {
            val o = rows.optJSONObject(i) ?: continue
            val date = o.str("startDate", "date")?.take(10) ?: continue
            out += RideSummaryRow(
                startDate = date,
                km = o.num("totalMileage") ?: 0.0,
                seconds = (o.num("totalTrackTime") ?: 0.0).toInt(),
                rides = (o.num("rideCount") ?: 0.0).toInt(),
                maxSpeed = o.num("maxSpeed")
            )
        }
        return out
    }

    fun trackPoints(data: Any?): List<TrackPoint> {
        val arr = data as? JSONArray ?: return emptyList()
        val out = ArrayList<TrackPoint>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val lat = o.num("latitude", "lat") ?: continue
            val lon = o.num("longitude", "lon", "lng") ?: continue
            out += TrackPoint(
                lat = lat,
                lon = lon,
                beginAddress = o.str("beginAddress"),
                endAddress = o.str("endAddress"),
                time = o.str("sortTime", "createTime")
            )
        }
        // 云端顺序不保证，按时间排一次，末点才是真正的停车位置
        return out.sortedBy { it.time ?: "" }
    }

    fun accountMileage(data: Any?): AccountMileage? {
        val o = data as? JSONObject ?: return null
        val km = o.num("accountMileage", "vehicleTotalMileage") ?: return null
        return AccountMileage(
            totalKm = km,
            totalCo2 = o.num("totalCO2") ?: 0.0,
            kgPerKm = o.num("kgPerKm")
        )
    }

    fun realStatus(data: Any?): VehicleRealStatus? {
        val o = data as? JSONObject ?: return null
        val raw = LinkedHashMap<String, String>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = o.opt(k)
            if (v != null && v != JSONObject.NULL) raw[k] = v.toString()
        }
        return VehicleRealStatus(
            soc = o.num("soc1", "soc", "batterySoc")?.toInt(),
            rangeKm = o.num("remMileage", "remainMileage"),
            odoKm = o.num("totalMileage", "odo"),
            voltage = o.num("voltage", "totalVoltage", "busbarVoltage"),
            chargeState = o.num("chargeState", "chargeStatus")?.toInt(),
            lockState = o.num("lockStatus", "parkingStatus")?.toInt(),
            updateTime = o.str("updateTime", "lastReportTime"),
            raw = raw
        )
    }

    fun battInfo(data: Any?): BattInfo? {
        val o = data as? JSONObject ?: return null
        val raw = LinkedHashMap<String, String>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = o.opt(k)
            if (v != null && v != JSONObject.NULL) raw[k] = v.toString()
        }
        return BattInfo(
            soc = o.num("soc", "soc1", "batterySoc")?.toInt(),
            soh = o.num("soh", "battSoh", "batterySoh")?.toInt(),
            cycles = o.num("cycleCount", "chargeTimes", "cycles")?.toInt(),
            voltage = o.num("voltage", "totalVoltage"),
            temperature = o.num("temperature", "temp"),
            count = o.num("batteryCount")?.toInt(),
            raw = raw
        )
    }

    /** data 可能是 {"records":[...]} 也可能是裸数组 */
    private fun recordsOf(data: Any?): JSONArray = when (data) {
        is JSONArray -> data
        is JSONObject -> data.optJSONArray("records")
            ?: data.optJSONArray("list")
            ?: JSONArray()
        else -> JSONArray()
    }

    /** 近 N 天窗口，给 summary 用 */
    fun window(days: Int): Pair<String, String> {
        val end = LocalDate.now()
        val start = end.minusDays(days.toLong() - 1)
        return start.toString() to end.toString()
    }
}
