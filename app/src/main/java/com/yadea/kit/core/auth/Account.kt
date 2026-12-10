package com.yadea.kit.core.auth

import org.json.JSONArray
import org.json.JSONObject

/**
 * 账号与车辆。真实项目里这两块都来自雅迪云端（OAuth 登录 → 设备列表），
 * 本工程先用 [AuthRepository] 里的本地模拟云顶住，网络层换掉即可，UI 不用改。
 */
data class YadeaAccount(
    val uid: String,
    val phone: String,
    val nickname: String,
    val tags: List<String>,
    val loginAt: Long,
    val token: String,
    val channel: String = "本地模拟"
) {
    /** 138****7306：界面只显示掩码，完整号码留在账号详情里也不再展开 */
    val maskedPhone: String
        get() = if (phone.length == 11) "${phone.take(3)} **** ${phone.takeLast(4)}" else phone

    val shortUid: String
        get() = if (uid.length > 8) "${uid.take(4)}…${uid.takeLast(4)}" else uid

    val tokenHead: String
        get() = if (token.length > 10) token.take(10) + "…" else token

    fun toJson(): String = JSONObject()
        .put("uid", uid)
        .put("phone", phone)
        .put("nickname", nickname)
        .put("tags", JSONArray(tags))
        .put("loginAt", loginAt)
        .put("token", token)
        .put("channel", channel)
        .toString()

    companion object {
        fun fromJson(raw: String): YadeaAccount? = try {
            val o = JSONObject(raw)
            val tags = o.optJSONArray("tags")?.let { arr ->
                (0 until arr.length()).map { arr.optString(it) }
            } ?: emptyList()
            YadeaAccount(
                uid = o.optString("uid"),
                phone = o.optString("phone"),
                nickname = o.optString("nickname", "车主"),
                tags = tags,
                loginAt = o.optLong("loginAt"),
                token = o.optString("token"),
                channel = o.optString("channel", "本地模拟")
            )
        } catch (_: Throwable) {
            null
        }
    }
}

/**
 * 账号下的一台车。
 * displayName 是「账号里那台车叫什么」，必须原样显示（如 G52PRO-M），
 * 不要在界面里另起名字，否则用户对不上官方 App。
 */
data class BoundVehicle(
    val deviceId: String,
    val displayName: String,
    val modelName: String,
    val modelId: String,
    val plate: String,
    val vin: String,
    val battery: String,
    val screen: String,
    val protocol: String,
    val color: String,
    val online: Boolean,
    val boundAt: String,
    val odoKm: Double,
    val soc: Int,
    val soh: Int,
    val rangeKm: Double,
    /** 今日里程跟随车辆，切车时不能把上一台车的今日数据带过来 */
    val todayKm: Double = 0.0,
    val todayRides: Int = 0,
    /** 云端最后一次上报的毫秒时间戳，0 表示未知 */
    val lastReportAt: Long = 0L,
    /** 本机缓存里没有官方设备记录时的占位，需要云端确认 */
    val placeholder: Boolean = false
) {
    val vinTail: String get() = if (vin.length >= 6) vin.takeLast(6) else vin

    /** "5″ 1280×640" → "1280×640"，用来预置车机分辨率 */
    val resolutionHint: String get() = screen.substringAfterLast(' ').trim()

    fun toJson(): String = JSONObject()
        .put("deviceId", deviceId)
        .put("displayName", displayName)
        .put("modelName", modelName)
        .put("modelId", modelId)
        .put("plate", plate)
        .put("vin", vin)
        .put("battery", battery)
        .put("screen", screen)
        .put("protocol", protocol)
        .put("color", color)
        .put("online", online)
        .put("boundAt", boundAt)
        .put("odoKm", odoKm)
        .put("soc", soc)
        .put("soh", soh)
        .put("rangeKm", rangeKm)
        .put("todayKm", todayKm)
        .put("todayRides", todayRides)
        .put("lastReportAt", lastReportAt)
        .put("placeholder", placeholder)
        .toString()

    companion object {
        fun fromJson(o: JSONObject): BoundVehicle = BoundVehicle(
            deviceId = o.optString("deviceId"),
            displayName = o.optString("displayName", "未命名车辆"),
            modelName = o.optString("modelName", "未知车型"),
            modelId = o.optString("modelId", "g5ii-prom"),
            plate = o.optString("plate", "—"),
            vin = o.optString("vin", "—"),
            battery = o.optString("battery", "—"),
            screen = o.optString("screen", "1280×640"),
            protocol = o.optString("protocol", "未知"),
            color = o.optString("color", "—"),
            online = o.optBoolean("online", false),
            boundAt = o.optString("boundAt", "—"),
            odoKm = o.optDouble("odoKm", 0.0),
            soc = o.optInt("soc", 0),
            soh = o.optInt("soh", 0),
            rangeKm = o.optDouble("rangeKm", 0.0),
            todayKm = o.optDouble("todayKm", 0.0),
            todayRides = o.optInt("todayRides", 0),
            lastReportAt = o.optLong("lastReportAt", 0L),
            placeholder = o.optBoolean("placeholder", false)
        )

        fun listFromJson(raw: String): List<BoundVehicle>? = try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { fromJson(it) }
            }
        } catch (_: Throwable) {
            null
        }

        fun listToJson(list: List<BoundVehicle>): String {
            val arr = JSONArray()
            list.forEach { arr.put(JSONObject(it.toJson())) }
            return arr.toString()
        }
    }
}

class AuthException(message: String) : Exception(message)
