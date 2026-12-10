package com.yadea.kit.core.data

import android.content.Context
import com.yadea.kit.core.model.HudSettings
import org.json.JSONObject

/** 极简持久化：主题 / 车型 / HUD 设置 / 通道模式。字段少，SharedPreferences 够用。 */
class Prefs(ctx: Context) {

    companion object {
        /**
         * 默认高德 Web 服务 key（restapi 用，不绑包名和 SHA1）。
         *
         * 仓库里留空：密钥不入库。需要真实地图时在「我的 → 设置 → 高德 Web 服务」里填自己的 key，
         * 或者构建时用 -Pamap.key=xxx 注入到 BuildConfig.AMAP_KEY。
         * 没有 key 时地图自动回退到自绘底图，其余功能不受影响。
         */
        val DEFAULT_AMAP_KEY: String = com.yadea.kit.BuildConfig.AMAP_KEY
    }

    private val sp = ctx.getSharedPreferences("yadea_kit", Context.MODE_PRIVATE)

    var themeId: String
        get() = sp.getString("theme", "tech") ?: "tech"
        set(v) = sp.edit().putString("theme", v).apply()

    /** 自定义主题（"我的主题"）列表，JSON 数组 */
    var themeOverridesJson: String?
        get() = sp.getString("themes_custom", null)
        set(v) = sp.edit().putString("themes_custom", v).apply()

    var modelId: String
        get() = sp.getString("model", "g5ii-prom") ?: "g5ii-prom"
        set(v) = sp.edit().putString("model", v).apply()

    var channelMode: String
        get() = sp.getString("channel_mode", "both") ?: "both"
        set(v) = sp.edit().putString("channel_mode", v).apply()

    /** 没连上真车时是否跑演示源。关掉后界面会显示真源状态（无数据即空值） */
    var simulate: Boolean
        get() = sp.getBoolean("simulate", true)
        set(v) = sp.edit().putBoolean("simulate", v).apply()

    var hudJson: String?
        get() = sp.getString("hud", null)
        set(v) = sp.edit().putString("hud", v).apply()

    /** 超速提醒：本地按车速判断，不依赖模块实现 SPEED_ALERT */
    var speedAlertOn: Boolean
        get() = sp.getBoolean("speed_alert_on", true)
        set(v) = sp.edit().putBoolean("speed_alert_on", v).apply()

    var speedAlertKmh: Int
        get() = sp.getInt("speed_alert_kmh", 25)
        set(v) = sp.edit().putInt("speed_alert_kmh", v).apply()

    /** 两次提醒的最小间隔，避免一路响 */
    var speedAlertCooldownS: Int
        get() = sp.getInt("speed_alert_cd", 30)
        set(v) = sp.edit().putInt("speed_alert_cd", v).apply()

    /**
     * 续航校正系数。1.0 = 直接用云端值。
     * 部分车型云端续航虚高，实测打折后填 0.5~0.7 更接近真实。
     */
    var rangeFactor: Float
        get() = sp.getFloat("range_factor", 1.0f)
        set(v) = sp.edit().putFloat("range_factor", v.coerceIn(0.3f, 1.2f)).apply()

    /**
     * 高德 Web 服务 key。默认用内置那把，用户可在设置页换自己的。
     * 空字符串 = 用户主动清空，此时地图降级为自绘底图。
     */
    var amapKey: String
        get() = sp.getString("amap_key", DEFAULT_AMAP_KEY) ?: DEFAULT_AMAP_KEY
        set(v) = sp.edit().putString("amap_key", v.trim()).apply()

    /** 是否把真实地图作为 HUD 底图（关掉则用自绘城市图，省流量/配额） */
    var realMap: Boolean
        get() = sp.getBoolean("real_map", true)
        set(v) = sp.edit().putBoolean("real_map", v).apply()

    /** 推图开关：开启后按帧率渲染并落盘，外部数据模块来拉 */
    var pushOn: Boolean
        get() = sp.getBoolean("push_on", false)
        set(v) = sp.edit().putBoolean("push_on", v).apply()

    /** 推图目标帧率 */
    var pushFps: Int
        get() = sp.getInt("push_fps", 2)
        set(v) = sp.edit().putInt("push_fps", v.coerceIn(1, 30)).apply()

    // ---- 账号会话 ----
    // 只存 JSON 字符串，解析交给 core/auth，避免 Prefs 依赖模型层
    var accountJson: String?
        get() = sp.getString("account", null)
        set(v) = sp.edit().putString("account", v).apply()

    var vehiclesJson: String?
        get() = sp.getString("vehicles", null)
        set(v) = sp.edit().putString("vehicles", v).apply()

    var activeDeviceId: String?
        get() = sp.getString("active_device", null)
        set(v) = sp.edit().putString("active_device", v).apply()

    fun clearAccount() {
        sp.edit()
            .remove("account")
            .remove("vehicles")
            .remove("active_device")
            .apply()
    }

    fun loadHud(): HudSettings {
        val raw = hudJson ?: return HudSettings()
        return try {
            val o = JSONObject(raw)
            HudSettings(
                mode = o.optString("mode", "nav"),
                background = o.optString("bg", "city"),
                bgImage = o.optString("bg_image").takeIf { it.isNotBlank() },
                dim = o.optDouble("dim", 0.34).toFloat(),
                fontScale = o.optDouble("font", 1.0).toFloat(),
                showTurn = o.optBoolean("turn", true),
                showBattery = o.optBoolean("battery", true),
                showZoom = o.optBoolean("zoom", true),
                showTelemetry = o.optBoolean("telemetry", true),
                showTraffic = o.optBoolean("traffic", true),
                showSpeed = o.optBoolean("speed", true),
                showEta = o.optBoolean("eta", true),
                showMusic = o.optBoolean("music", false)
            )
        } catch (_: Throwable) {
            HudSettings()
        }
    }

    fun saveHud(h: HudSettings) {
        val o = JSONObject()
            .put("mode", h.mode)
            .put("bg", h.background)
            .put("bg_image", h.bgImage ?: "")
            .put("dim", h.dim.toDouble())
            .put("font", h.fontScale.toDouble())
            .put("turn", h.showTurn)
            .put("battery", h.showBattery)
            .put("zoom", h.showZoom)
            .put("telemetry", h.showTelemetry)
            .put("traffic", h.showTraffic)
            .put("speed", h.showSpeed)
            .put("eta", h.showEta)
            .put("music", h.showMusic)
        hudJson = o.toString()
    }
}
