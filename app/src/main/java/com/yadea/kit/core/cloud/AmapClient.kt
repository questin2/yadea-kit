package com.yadea.kit.core.cloud

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 高德 Web 服务客户端。
 *
 * 为什么不用高德 Android SDK：
 * SDK 的 key 要绑定「包名 + 签名 SHA1」，换机器/换签名就失效，别人的机器装上直接白图。
 * Web 服务 API（restapi.amap.com）只认 key 本身，纯 HTTP，任何设备都能用，
 * 而且 `/v3/staticmap` 直接返回 PNG 字节流 —— 正是 HUD 要的 Bitmap，省掉一层渲染。
 *
 * 四个能力：
 *   1. [staticMap] 静态地图底图（可叠轨迹线、起终点标记）
 *   2. [regeo]     逆地理编码，坐标 → 中文地址
 *   3. [driving]   驾车路径规划，出导航折线和转向指令
 *   4. [around]    周边 POI 搜索，语音「找充电桩」用
 *
 * 坐标系：高德一律 GCJ-02。雅迪云端存的也是 GCJ-02（官方 App 本身就接的高德 SDK），
 * 所以坐标直接透传，不做 WGS84 纠偏。若以后接 GPS 原始数据，需要先 [wgsToGcj]。
 *
 * 所有方法都是阻塞调用，必须在 IO 线程执行。
 */
object AmapClient {

    /** Web 服务 key。在 App 设置页可覆盖（存 Prefs），改完即时生效。 */
    @Volatile
    var apiKey: String = ""

    private const val BASE = "https://restapi.amap.com"
    private const val CONNECT_TIMEOUT = 10_000
    private const val READ_TIMEOUT = 15_000

    /** HUD 底图尺寸：750×400 配 scale=2 得到 1500×800 像素，够 1280×640 cover 裁 */
    const val MAP_W = 750
    const val MAP_H = 400

    /** 静态地图缓存：同一 (中心点,缩放,尺寸,轨迹指纹) 不重复请求，省配额 */
    private val mapCache = object : LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean =
            size > 6
    }

    class AmapException(val info: String, message: String) : Exception(message)

    /** key 是否配置。没配时调用方直接降级到自绘底图，不要发请求。 */
    val ready: Boolean get() = apiKey.length >= 20

    // ---------------- 静态地图 ----------------

    /**
     * 取一张以 [lat],[lon] 为中心的地图。
     *
     * @param zoom   3–18，16 适合街区级，13 适合跨区看全程
     * @param width  逻辑宽（配合 scale=2 实际像素翻倍）
     * @param path   轨迹点，会画成一条线。点太多时自动抽稀
     * @param markers 标记点（最多 10 个）
     */
    fun staticMap(
        lat: Double,
        lon: Double,
        zoom: Int = 16,
        width: Int = 750,
        height: Int = 400,
        path: List<TrackPoint> = emptyList(),
        markers: List<Marker> = emptyList(),
        cacheKey: String? = null
    ): Bitmap? {
        if (!ready) return null
        val key = cacheKey ?: buildString {
            append(lat).append(',').append(lon).append(',').append(zoom)
            append(',').append(width).append('x').append(height)
            append(',').append(path.size).append(',').append(markers.size)
        }
        synchronized(mapCache) { mapCache[key] }?.let { return it }

        val q = StringBuilder()
        q.append("key=").append(apiKey)
        q.append("&location=").append(fmt(lon)).append(',').append(fmt(lat))
        q.append("&zoom=").append(zoom.coerceIn(3, 18))
        q.append("&size=").append(width.coerceIn(1, 1024)).append('*').append(height.coerceIn(1, 1024))
        q.append("&scale=2")

        if (path.isNotEmpty()) {
            // paths=线宽,颜色,透明度,,,经度1,纬度1;经度2,纬度2...
            // color 用 0xRRGGBB。抽稀到 100 点，避免 URL 超长被网关截断
            val pts = thin(path, 100).joinToString(";") { "${fmt(it.lon)},${fmt(it.lat)}" }
            q.append("&paths=6,0x2F80ED,0.9,,,").append(pts)
        }
        if (markers.isNotEmpty()) {
            for (m in markers.take(10)) {
                q.append("&markers=")
                if (m.label.isNotBlank()) {
                    q.append("mid,0x").append(m.color).append(',').append(enc(m.label)).append(':')
                } else {
                    q.append("large,0x").append(m.color).append(',')
                }
                q.append(fmt(m.lon)).append(',').append(fmt(m.lat))
            }
        }

        val bytes = httpGet("$BASE/v3/staticmap?$q") ?: return null
        // 出错时高德返回 JSON 而不是图片
        if (bytes.size > 2 && bytes[0] == '{'.code.toByte()) {
            val o = runCatching { JSONObject(String(bytes, Charsets.UTF_8)) }.getOrNull()
            val code = o?.optString("infocode") ?: ""
            val info = o?.optString("info") ?: "unknown"
            throw AmapException(info, "静态地图失败：" + explain(code, info))
        }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        synchronized(mapCache) { mapCache[key] = bmp }
        return bmp
    }

    /**
     * 在已有底图上叠加轨迹与标记。
     *
     * 静态地图的 paths 参数有 URL 长度上限，长轨迹会被截。
     * 拿到足够大的底图后自己画线更稳，也方便做渐变/描边。
     */
    fun overlay(
        base: Bitmap,
        points: List<TrackPoint>,
        bounds: Bounds,
        color: Int = Color.parseColor("#2F80ED"),
        width: Float = 6f
    ): Bitmap {
        val out = base.copy(Bitmap.Config.ARGB_8888, true)
        if (points.size < 2) return out
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = width
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
        }
        val path = Path()
        points.forEachIndexed { i, p ->
            val x = bounds.xOf(p.lon, out.width)
            val y = bounds.yOf(p.lat, out.height)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        c.drawPath(path, paint)
        // 起终点各点一个圆
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        dot.color = Color.parseColor("#2ECC71")
        c.drawCircle(bounds.xOf(points.first().lon, out.width), bounds.yOf(points.first().lat, out.height), width * 1.6f, dot)
        dot.color = Color.parseColor("#E74C3C")
        c.drawCircle(bounds.xOf(points.last().lon, out.width), bounds.yOf(points.last().lat, out.height), width * 1.6f, dot)
        return out
    }

    /** 经纬度包围盒 → 图面坐标。overlay 用。 */
    data class Bounds(val minLat: Double, val maxLat: Double, val minLon: Double, val maxLon: Double) {
        fun xOf(lon: Double, w: Int): Float {
            val span = (maxLon - minLon).takeIf { it > 1e-9 } ?: 1e-9
            return (((lon - minLon) / span) * w).toFloat()
        }

        fun yOf(lat: Double, h: Int): Float {
            val span = (maxLat - minLat).takeIf { it > 1e-9 } ?: 1e-9
            // 纬度越大越靠北 → y 越小
            return (((maxLat - lat) / span) * h).toFloat()
        }

        companion object {
            fun of(points: List<TrackPoint>, padRatio: Double = 0.12): Bounds? {
                if (points.isEmpty()) return null
                var minLat = Double.MAX_VALUE
                var maxLat = -Double.MAX_VALUE
                var minLon = Double.MAX_VALUE
                var maxLon = -Double.MAX_VALUE
                for (p in points) {
                    if (p.lat < minLat) minLat = p.lat
                    if (p.lat > maxLat) maxLat = p.lat
                    if (p.lon < minLon) minLon = p.lon
                    if (p.lon > maxLon) maxLon = p.lon
                }
                val dLat = ((maxLat - minLat) * padRatio).coerceAtLeast(0.0015)
                val dLon = ((maxLon - minLon) * padRatio).coerceAtLeast(0.0015)
                return Bounds(minLat - dLat, maxLat + dLat, minLon - dLon, maxLon + dLon)
            }
        }
    }

    data class Marker(
        val lat: Double,
        val lon: Double,
        val label: String = "",
        /** 十六进制色值，不带 0x 前缀，如 "2F80ED" */
        val color: String = "2F80ED"
    )

    // ---------------- 逆地理 ----------------
    // ---------------- 天气 ----------------

    data class Weather(
        val city: String,
        val text: String,
        val temp: Int,
        val windDir: String,
        val windPower: String,
        val humidity: Int,
        val reportTime: String
    )

    private val weatherCache = HashMap<String, Pair<Long, Weather?>>()
    private const val WEATHER_TTL = 30 * 60_000L

    /**
     * 实况天气。先 regeo 拿 adcode，再查天气 —— 两个请求，缓存 30 分钟。
     *
     * 没有 adcode 就查不了，所以坐标必须是真实存在的地点。
     * 失败返回 null，界面显示「天气未知」而不是编一个 22℃ 多云。
     */
    fun weather(lat: Double, lon: Double): Weather? {
        if (!ready) return null
        val cacheKey = String.format(java.util.Locale.US, "%.2f,%.2f", lat, lon)
        weatherCache[cacheKey]?.let { (at, w) ->
            if (System.currentTimeMillis() - at < WEATHER_TTL) return w
        }
        val result = runCatching {
            val geoUrl = "$BASE/v3/geocode/regeo?key=$apiKey&location=${fmt(lon)},${fmt(lat)}&extensions=base"
            val geo = JSONObject(String(httpGet(geoUrl) ?: return null, Charsets.UTF_8))
            if (geo.optString("status") != "1") return null
            val comp = geo.optJSONObject("regeocode")?.optJSONObject("addressComponent")
            val adcode = comp?.optString("adcode")?.takeIf { it.isNotBlank() && it != "[]" }
                ?: return null
            val cityName = comp.optString("city").takeIf { it.isNotBlank() && it != "[]" }
                ?: comp.optString("province")

            val wUrl = "$BASE/v3/weather/weatherInfo?key=$apiKey&city=$adcode&extensions=base"
            val w = JSONObject(String(httpGet(wUrl) ?: return null, Charsets.UTF_8))
            if (w.optString("status") != "1") return null
            val live = w.optJSONArray("lives")?.optJSONObject(0) ?: return null
            Weather(
                city = cityName ?: "",
                text = live.optString("weather"),
                temp = live.optString("temperature").toIntOrNull() ?: 0,
                windDir = live.optString("winddirection"),
                windPower = live.optString("windpower"),
                humidity = live.optString("humidity").toIntOrNull() ?: 0,
                reportTime = live.optString("reporttime")
            )
        }.getOrNull()
        weatherCache[cacheKey] = System.currentTimeMillis() to result
        return result
    }

    /** 坐标 → 中文地址。失败返回 null，由调用方显示经纬度兜底。 */
    fun regeo(lat: Double, lon: Double): String? {
        if (!ready) return null
        val url = "$BASE/v3/geocode/regeo?key=$apiKey&location=${fmt(lon)},${fmt(lat)}&extensions=base"
        return runCatching {
            val body = JSONObject(String(httpGet(url) ?: return null, Charsets.UTF_8))
            if (body.optString("status") != "1") return null
            body.optJSONObject("regeocode")
                ?.optString("formatted_address")
                ?.takeIf { it.isNotBlank() && it != "[]" }
        }.getOrNull()
    }

    // ---------------- 路径规划 ----------------

    data class RoutePlan(
        val km: Double,
        val minutes: Int,
        val points: List<TrackPoint>,
        val steps: List<String>,
        val tolls: Double = 0.0
    )

    /** 驾车路线。导航页「规划到某地」和语音「导航到公司」都走这里。 */
    fun driving(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): RoutePlan? {
        if (!ready) return null
        val url = buildString {
            append(BASE).append("/v3/direction/driving?key=").append(apiKey)
            append("&origin=").append(fmt(fromLon)).append(',').append(fmt(fromLat))
            append("&destination=").append(fmt(toLon)).append(',').append(fmt(toLat))
            append("&extensions=base&strategy=0")
        }
        return runCatching {
            val body = JSONObject(String(httpGet(url) ?: return null, Charsets.UTF_8))
            if (body.optString("status") != "1") return null
            val path = body.optJSONObject("route")
                ?.optJSONArray("paths")
                ?.optJSONObject(0) ?: return null

            val pts = ArrayList<TrackPoint>()
            val steps = ArrayList<String>()
            val stepArr = path.optJSONArray("steps")
            if (stepArr != null) {
                for (i in 0 until stepArr.length()) {
                    val s = stepArr.optJSONObject(i) ?: continue
                    s.optString("instruction").takeIf { it.isNotBlank() }?.let { steps += it }
                    // "lon,lat;lon,lat;..."
                    for (pair in s.optString("polyline").split(';')) {
                        val xy = pair.split(',')
                        if (xy.size != 2) continue
                        val lng = xy[0].toDoubleOrNull() ?: continue
                        val lat = xy[1].toDoubleOrNull() ?: continue
                        pts += TrackPoint(lat, lng)
                    }
                }
            }
            RoutePlan(
                km = (path.optString("distance").toDoubleOrNull() ?: 0.0) / 1000.0,
                minutes = ((path.optString("duration").toDoubleOrNull() ?: 0.0) / 60).toInt(),
                points = pts,
                steps = steps,
                tolls = path.optString("tolls").toDoubleOrNull() ?: 0.0
            )
        }.getOrNull()
    }

    // ---------------- 周边搜索 ----------------

    data class Poi(val name: String, val address: String, val lat: Double, val lon: Double, val distanceM: Int)

    /** 周边 POI。语音「附近有没有充电桩」用 keywords=充电桩。 */
    fun around(lat: Double, lon: Double, keywords: String, radius: Int = 3000): List<Poi> {
        if (!ready) return emptyList()
        val url = buildString {
            append(BASE).append("/v3/place/around?key=").append(apiKey)
            append("&location=").append(fmt(lon)).append(',').append(fmt(lat))
            append("&keywords=").append(enc(keywords))
            append("&radius=").append(radius)
            append("&offset=10&page=1&extensions=base")
        }
        return runCatching {
            val body = JSONObject(String(httpGet(url) ?: return emptyList(), Charsets.UTF_8))
            if (body.optString("status") != "1") return emptyList()
            val arr = body.optJSONArray("pois") ?: return emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val loc = o.optString("location").split(',')
                if (loc.size != 2) return@mapNotNull null
                Poi(
                    name = o.optString("name"),
                    address = o.optString("address").takeIf { it.isNotBlank() && it != "[]" } ?: "",
                    lon = loc[0].toDoubleOrNull() ?: return@mapNotNull null,
                    lat = loc[1].toDoubleOrNull() ?: return@mapNotNull null,
                    distanceM = o.optString("distance").toIntOrNull() ?: 0
                )
            }
        }.getOrDefault(emptyList())
    }

    // ---------------- 校准 / 工具 ----------------

    /**
     * 验证 key 是否可用。设置页「测试 key」按钮用。
     * 返回 null 表示可用，否则返回失败原因（已翻成中文，别让用户对着 10009 猜）。
     */
    fun verify(): String? {
        if (!ready) return "key 未配置"
        return try {
            val bytes = httpGet("$BASE/v3/geocode/regeo?key=$apiKey&location=116.481488,39.990464") ?: return "没有响应"
            val o = JSONObject(String(bytes, Charsets.UTF_8))
            when (o.optString("status")) {
                "1" -> null
                else -> explain(o.optString("infocode"), o.optString("info"))
            }
        } catch (e: Throwable) {
            e.message ?: "请求异常"
        }
    }

    /**
     * 把高德的错误码翻成人话。
     *
     * 最常见的坑是 10009：在高德控制台建 key 时要选「平台类型」，
     * 选成 Android/iOS 的 key 只能给对应 SDK 用，调这里的 Web 服务接口一律
     * USERKEY_PLAT_NOMATCH。新建一个「Web服务」类型的 key 才能用。
     */
    fun explain(infocode: String, info: String): String = when (infocode) {
        "10009" -> "这个 key 是 App 平台类型（Android/iOS），不能调 Web 服务接口。" +
            "去高德控制台新建一个「Web服务」类型的 key 再填进来"
        "10001" -> "key 不正确，检查有没有复制全"
        "10002" -> "key 没有权限调这个接口，检查控制台里的服务勾选"
        "10003" -> "当日调用量超限（免费额度用完了），明天恢复或换 key"
        "10004" -> "调用过于频繁，稍等一下"
        "10005" -> "IP 白名单限制：这个 key 绑了 IP，手机出口 IP 不在名单里"
        "10006" -> "域名白名单限制"
        "10007" -> "数字签名校验失败"
        "10008" -> "key 已过期或被删除"
        "10010" -> "这个 key 绑定的平台不包含 Web 服务"
        "10012" -> "key 已被停用"
        "10013" -> "key 已删除"
        "20003" -> "配额已用尽"
        else -> "$info（$infocode）"
    }

    /**
     * WGS84 → GCJ-02。只有接原始 GPS 时才需要；云端坐标已经是 GCJ-02，别重复转。
     */
    fun wgsToGcj(lat: Double, lon: Double): Pair<Double, Double> {
        val a = 6378245.0
        val ee = 0.00669342162296594323
        if (lon < 72.004 || lon > 137.8347 || lat < 0.8293 || lat > 55.8271) return lat to lon
        var dLat = transformLat(lon - 105.0, lat - 35.0)
        var dLon = transformLon(lon - 105.0, lat - 35.0)
        val radLat = lat / 180.0 * Math.PI
        var magic = Math.sin(radLat)
        magic = 1 - ee * magic * magic
        val sqrtMagic = Math.sqrt(magic)
        dLat = (dLat * 180.0) / ((a * (1 - ee)) / (magic * sqrtMagic) * Math.PI)
        dLon = (dLon * 180.0) / (a / sqrtMagic * Math.cos(radLat) * Math.PI)
        return lat + dLat to lon + dLon
    }

    private fun transformLat(x: Double, y: Double): Double {
        var r = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * Math.sqrt(Math.abs(x))
        r += (20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0 / 3.0
        r += (20.0 * Math.sin(y * Math.PI) + 40.0 * Math.sin(y / 3.0 * Math.PI)) * 2.0 / 3.0
        r += (160.0 * Math.sin(y / 12.0 * Math.PI) + 320 * Math.sin(y * Math.PI / 30.0)) * 2.0 / 3.0
        return r
    }

    private fun transformLon(x: Double, y: Double): Double {
        var r = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * Math.sqrt(Math.abs(x))
        r += (20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0 / 3.0
        r += (20.0 * Math.sin(x * Math.PI) + 40.0 * Math.sin(x / 3.0 * Math.PI)) * 2.0 / 3.0
        r += (150.0 * Math.sin(x / 12.0 * Math.PI) + 300.0 * Math.sin(x / 30.0 * Math.PI)) * 2.0 / 3.0
        return r
    }

    /** 抽稀：等间隔取点，首末必留。URL 长度和画线性能都靠它兜。 */
    private fun thin(points: List<TrackPoint>, max: Int): List<TrackPoint> {
        if (points.size <= max) return points
        val step = points.size.toDouble() / max
        val out = ArrayList<TrackPoint>(max + 1)
        out += points.first()
        var i = 1
        while (i < max - 1) {
            out += points[(i * step).toInt().coerceIn(1, points.size - 2)]
            i++
        }
        out += points.last()
        return out
    }

    /** 6 位小数够了，再多只会撑爆 URL */
    private fun fmt(v: Double): String = String.format(java.util.Locale.US, "%.6f", v)

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun httpGet(url: String): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT
                readTimeout = READ_TIMEOUT
                useCaches = false
                setRequestProperty("User-Agent", "YadeaKit/1.0")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.errorStream?.close()
                return null
            }
            conn.inputStream.use { it.readBytes() }
        } catch (e: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
