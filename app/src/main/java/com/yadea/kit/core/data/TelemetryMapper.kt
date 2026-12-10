package com.yadea.kit.core.data

import com.yadea.kit.core.model.Telemetry

/**
 * 一次 STATUS 广播里解析出的、已经归一化的已知字段。
 *
 * null = 这次广播没有这个字段。**绝不填 0** —— 0 是有效值（车速 0、已锁 0），
 * 用默认值会把「没数据」伪装成「真的是 0」。
 */
data class TelemetryPatch(
    val soc: Int? = null,
    val voltage: Double? = null,
    val currentA: Double? = null,
    val powerW: Int? = null,
    val speedKmh: Double? = null,
    val odoKm: Double? = null,
    val rangeKm: Double? = null,
    val parkingStatus: Int? = null,
    val onOffStatus: Int? = null,
    val cruiseOn: Boolean? = null,
    val tempC: Int? = null,
    val gear: Int? = null
)

/** 一次 STATUS 广播的完整内容：归一化结果 + 全量原始字段 */
data class ChannelStatus(
    val patch: TelemetryPatch,
    val raw: Map<String, String>
)

/**
 * 原始字段名 → 归一化字段。
 *
 * 别名顺序照抄上游 VehicleStatusStore.resolve() 的 vararg 顺序：
 * 上游按这个顺序取第一个有效值，我们保持一致，避免两套解析给出不同答案。
 *
 * 没出现在别名表里的字段不会丢，全部留在 [ChannelStatus.raw] 里给极客台展示，
 * 这样实车跑起来能直接看到官方到底吐了哪些字段名，再回来补映射。
 */
object TelemetryMapper {

    /** 上游 resolve() 会跳过这些值，我们同样视为无效 */
    private val INVALID = setOf("", "null", "--", "-1", "-1.0", "车辆未骑行")

    private val NUM = Regex("-?\\d+(?:\\.\\d+)?")

    /**
     * 从字符串里抽第一个数字。
     * 6 个展示槽的值带单位（"74.3V" / "62 %" / "12.4km"），原始字段是纯数字，两种都要能吃。
     */
    fun num(s: String?): Double? {
        val t = s?.trim() ?: return null
        if (t in INVALID) return null
        val v = NUM.find(t)?.value?.toDoubleOrNull() ?: return null
        // 上游把 -1 当作「无数据」的哨兵值
        return if (v == -1.0) null else v
    }

    fun map(raw: Map<String, String>): TelemetryPatch {
        fun pick(vararg keys: String): String? =
            keys.firstNotNullOfOrNull { k -> raw[k]?.trim()?.takeIf { it !in INVALID } }

        val voltage = num(pick("totalBatteryVoltage", "volt", "busbarVoltage", "电压"))
        val current = num(pick("totalBatteryElectricity", "cur", "busbarCurrent", "电流"))
        val powerRaw = num(pick("power", "powerValue", "功率"))

        return TelemetryPatch(
            soc = num(pick("pBElectricitySoc", "soc1", "soc", "电池电量"))?.toInt(),
            voltage = voltage,
            currentA = current,
            // 官方没给功率字段时用 电压×电流 现算，和上游 buildJson() 的算法一致
            powerW = powerRaw?.toInt()
                ?: if (voltage != null && current != null) (voltage * current).toInt() else null,
            speedKmh = num(pick("currentSpeedValue", "车速 当前值", "车速")),
            odoKm = num(pick("currentOdoValue", "totalMileage", "ODO 当前值", "总里程")),
            rangeKm = num(pick("remainingMileage", "remMileage", "剩余里程")),
            parkingStatus = num(pick("parkingStatus", "lockStatus", "锁车状态"))?.toInt(),
            onOffStatus = num(pick("onOffStatus", "powerState", "开机状态"))?.toInt(),
            cruiseOn = num(pick("cruiseControl", "cruise"))?.let { it != 0.0 },
            tempC = num(pick("temperature", "batteryTemperature", "电池温度"))?.toInt(),
            gear = num(pick("gear", "gearValue", "档位"))?.toInt()
        )
    }

    /** 把归一化结果合并进 Telemetry，null 字段保持原值不动 */
    fun apply(t: Telemetry, p: TelemetryPatch): Telemetry = t.copy(
        soc = p.soc ?: t.soc,
        rangeKm = p.rangeKm ?: t.rangeKm,
        voltage = p.voltage ?: t.voltage,
        tempC = p.tempC ?: t.tempC,
        speedKmh = p.speedKmh ?: t.speedKmh,
        gear = p.gear ?: t.gear,
        odoKm = p.odoKm ?: t.odoKm,
        motorW = p.powerW ?: t.motorW,
        currentA = p.currentA ?: t.currentA,
        parkingStatus = p.parkingStatus ?: t.parkingStatus,
        onOffStatus = p.onOffStatus ?: t.onOffStatus,
        cruiseOn = p.cruiseOn ?: t.cruiseOn
    )
}
