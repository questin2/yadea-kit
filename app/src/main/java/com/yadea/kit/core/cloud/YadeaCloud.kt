package com.yadea.kit.core.cloud

import android.util.Base64
import com.yadea.kit.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/** 云端返回的业务错误。code 为服务端编号（如 100995 = token 失效）。 */
class CloudException(val code: String, message: String) : Exception(message)

/** 登录拿到的会话。雅迪单会话：新登录会让手机 App 的 token 立即失效。 */
data class CloudSession(
    val token: String,
    val expireAt: Long,
    /** 登录响应里的用户信息（字段各版本不一，取值时用候选 key） */
    val profile: JSONObject? = null
)

/** 今日骑行汇总（来自 track-ride/summary，车主账号才有数据）。 */
data class CloudToday(val km: Double, val rides: Int, val minutes: Int)

/**
 * 车主云端只读客户端（演示用，默认不带密钥）。
 *
 * 只做两件事：用账号密码换一次 token，然后读取自己名下车辆的只读数据。
 * 不含任何控车指令，也不写入云端。
 *
 * 签名密钥不随仓库分发：构建时用 `-Pyadea.cloudSecret=xxx`（或 local.properties 里的
 * `yadea.cloudSecret=xxx`）注入 `BuildConfig.YADEA_CLOUD_SECRET`；留空时云端通道整体关闭，
 * App 自动走本地演示数据，功能界面照常可用。
 *
 * 协议上有三个易错点：
 * 1. 网关参数**只**放在 gatewaySign 里，URL 不带 query、POST 不带 body；
 * 2. 响应体可能是 AES 加密后再 base64 + urlencode 的，要先解一次；
 * 3. 所有方法都是阻塞调用，必须在 IO 线程执行。
 */
object YadeaCloud {

    private const val USER_BASE = "https://tspapph5.yadeaiot.com.cn/prod-api/user"
    private const val WG_BASE = "https://tspapph5.yadeaiot.com.cn/prod-wg/api/app"
    private const val APP_ID = "cfb00038ddac4c9ebc85821694bbd3fa"
    private const val UA = "YadeaApp/7.3.0"
    private const val CODE_OK = "000000"

    /** 由构建参数注入；为空表示未配置，云端通道不可用 */
    private val SECRET: String = BuildConfig.YADEA_CLOUD_SECRET

    /** 云端通道是否可用 */
    val ready: Boolean get() = SECRET.isNotBlank()

    /** token 失效的业务码：调用方据此回登录页，而不是当成网络错误 */
    const val CODE_TOKEN_DEAD = "100995"

    private const val CONNECT_TIMEOUT = 15_000
    private const val READ_TIMEOUT = 20_000

    // ---------------- 对外接口 ----------------

    /** 账号密码登录。字段名 appType / accountType 不能写成 appname / mobile。 */
    fun login(account: String, password: String): CloudSession {
        val body = JSONObject()
            .put("account", account)
            .put("password", password)
            .put("appType", 1)
            .put("accountType", 1)
            .toString()
        val text = request(
            "POST", "$USER_BASE/loginByPassword", body,
            mapOf("Content-Type" to "application/json", "User-Agent" to UA)
        )
        val data = dataOf(parse(text)) as? JSONObject
            ?: throw CloudException("no-data", "登录响应里没有 data")
        val token = data.optString("token")
        if (token.isBlank()) throw CloudException("no-token", "登录成功但响应里没有 token")
        val expire = data.optLong("tokenExpire", 0L)
        // 有些版本把用户信息平铺在 data 里，有些放在 userInfo 下，两种都试
        val profile = data.optJSONObject("userInfo") ?: data.optJSONObject("user") ?: data
        return CloudSession(token = token, expireAt = normalizeExpire(expire), profile = profile)
    }

    /**
     * 账号下绑定的车辆。返回的车辆对象自带实时快照
     * （soc1 电量、remMileage 续航、updateTime 上报时间），轮询这一个接口就够。
     */
    fun bikes(token: String): List<JSONObject> {
        val data = dataOf(gateway("POST", "/userBike/queryBindingBike", token, JSONObject()))
        val arr: JSONArray = when (data) {
            is JSONArray -> data
            is JSONObject -> data.optJSONArray("records") ?: data.optJSONArray("list") ?: JSONArray()
            else -> JSONArray()
        }
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }

    /** 今日里程 / 骑行次数 / 时长。共享账号恒为空，属正常。 */
    fun today(token: String, vin: String): CloudToday? {
        val day = LocalDate.now().toString()
        val params = JSONObject()
            .put("vin", vin)
            .put("metricType", 0)
            .put("type", 1)
            .put("startDate", day)
            .put("endDate", day)
            .put("smartType", 2)
        val data = dataOf(gateway("GET", "/vehicle-base/track-ride/summary", token, params))
        val rows = data as? JSONArray ?: return null
        var km = 0.0
        var rides = 0
        var minutes = 0
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            km += row.num("totalMileage") ?: 0.0
            rides += (row.num("rideCount") ?: 0.0).toInt()
            minutes += ((row.num("totalTrackTime") ?: 0.0) / 60).toInt()
        }
        return CloudToday(round2(km), rides, minutes)
    }

    /** 累计里程（与 App「累计总里程」同源）。 */
    fun totalMileage(token: String, vin: String): Double? {
        val params = JSONObject().put("vin", vin).put("metricType", 0)
        val data = dataOf(gateway("GET", "/vehicle-base/track-ride/calc/co2", token, params))
        return (data as? JSONObject)?.let { it.num("accountMileage") }
    }

    /** 累计里程 + 减碳。比 totalMileage 多拿到 CO₂，首页那块卡直接用。 */
    fun accountMileage(token: String, vin: String): AccountMileage? {
        val params = JSONObject().put("vin", vin).put("metricType", 0)
        return TripParser.accountMileage(
            dataOf(gateway("GET", "/vehicle-base/track-ride/calc/co2", token, params))
        )
    }

    /**
     * 按天分组的骑行轨迹，最新在前。每页约 7 天，翻页边界会重复返回同一天。
     * 共享账号（primaryUser=false）恒为空 —— 云端数据按账号归属，不是 bug。
     */
    fun rideDays(token: String, vin: String, pages: Int = 1, size: Int = 30): List<RideDay> {
        val merged = JSONArray()
        for (current in 1..pages.coerceAtLeast(1)) {
            val params = JSONObject()
                .put("vin", vin)
                .put("metricType", 0)
                .put("current", current)
                .put("size", size)
                .put("type", 1)
            val data = try {
                dataOf(gateway("GET", "/vehicle-base/track-ride-detail/page-list", token, params))
            } catch (e: CloudException) {
                // 后面几页没数据时服务端会报错，前面拿到的照用
                if (current == 1) throw e else null
            }
            val records = when (data) {
                is JSONArray -> data
                is JSONObject -> data.optJSONArray("records")
                else -> null
            } ?: break
            for (i in 0 until records.length()) {
                records.optJSONObject(i)?.let { merged.put(it) }
            }
            val hasNext = (data as? JSONObject)?.optBoolean("hasNext", false) ?: false
            if (!hasNext) break
        }
        return TripParser.days(merged)
    }

    /**
     * 里程聚合。type: 1=日 2=周 3=月。
     * 日聚合能覆盖完整一个月，比 page-list 强（后者只有最近 7 天）。
     */
    fun rideSummary(
        token: String,
        vin: String,
        type: Int,
        startDate: String,
        endDate: String
    ): List<RideSummaryRow> {
        val params = JSONObject()
            .put("vin", vin)
            .put("metricType", 0)
            .put("type", type)
            .put("startDate", startDate)
            .put("endDate", endDate)
            .put("smartType", 2)
        return TripParser.summary(
            dataOf(gateway("GET", "/vehicle-base/track-ride/summary", token, params))
        )
    }

    /** 某一段轨迹的 GPS 点。末点即这次骑行结束时的停车位置。 */
    fun trackPoints(token: String, trackId: String): List<TrackPoint> {
        val params = JSONObject().put("id", trackId).put("type", 1)
        return TripParser.trackPoints(
            dataOf(gateway("GET", "/vehicle-base/track-ride-detail/lon-lat", token, params))
        )
    }

    /** 车辆实时状态。比 queryBindingBike 的列表快照更细。 */
    fun realStatus(token: String, vin: String): VehicleRealStatus? {
        val params = JSONObject().put("vin", vin)
        return TripParser.realStatus(
            dataOf(gateway("GET", "/bikeRealStatus/getVehRealStatus", token, params))
        )
    }

    /** 电池详情：SOH、循环次数、温度。部分车型返回空，属正常。 */
    fun battInfo(token: String, vin: String, type: Int = 1): BattInfo? {
        val params = JSONObject().put("vin", vin).put("type", type)
        return TripParser.battInfo(
            dataOf(gateway("GET", "/battSummary/queryBattInfo", token, params))
        )
    }

    /** 每日电量记录（充电/耗电折线）。 */
    fun powerHistory(token: String, vin: String, size: Int = 7): JSONArray {
        val params = JSONObject().put("current", 1).put("size", size).put("vin", vin)
        val data = dataOf(
            gateway("POST", "/batt-power-record/statistics/page", token, params)
        )
        return when (data) {
            is JSONArray -> data
            is JSONObject -> data.optJSONArray("records") ?: JSONArray()
            else -> JSONArray()
        }
    }

    // ---------------- 网关 / 签名 ----------------

    private fun gateway(
        method: String,
        path: String,
        token: String?,
        params: JSONObject
    ): JSONObject {
        val ts = System.currentTimeMillis()
        // toString() 本身就是紧凑 JSON（无空格），与 H5 的 JSON.stringify 一致
        val payload = params.toString()
        val headers = mutableMapOf(
            "gatewayAppId" to APP_ID,
            "gatewayTimestamp" to ts.toString(),
            "gatewaySign" to sign(ts, payload),
            "Content-Type" to "application/x-www-form-urlencoded;charset=utf-8",
            "User-Agent" to UA
        )
        if (!token.isNullOrBlank()) headers["Authorization"] = "Bearer $token"
        // 关键：URL 不带 query、body 为 null，参数只在签名里
        return parse(request(method, WG_BASE + path, null, headers))
    }

    private fun sign(ts: Long, payload: String): String {
        if (!ready) throw CloudException("no-secret", "未配置云端密钥：构建时用 -Pyadea.cloudSecret=xxx 注入，或直接用演示模式")
        val plain = "gatewayTimestamp=$ts&json=$payload"
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(SECRET.toByteArray(Charsets.UTF_8), "AES"))
        return Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    // ---------------- 响应解析 ----------------

    private fun parse(text: String): JSONObject {
        val trimmed = text.trim()
        if (trimmed.startsWith("{")) {
            return runCatching { JSONObject(trimmed) }.getOrElse { JSONObject(decrypt(trimmed)) }
        }
        if (trimmed.isEmpty()) throw CloudException("empty", "云端返回空响应")
        return JSONObject(decrypt(trimmed))
    }

    /** 响应体是 base64 + urlencode 的 AES 密文，密钥与签名同一把。 */
    private fun decrypt(raw: String): String {
        var s = raw.trim()
        runCatching { s = URLDecoder.decode(s, "UTF-8") }
        s = s.replace(' ', '+').replace("\r", "").replace("\n", "")
        val bytes = Base64.decode(s, Base64.DEFAULT)
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(SECRET.toByteArray(Charsets.UTF_8), "AES"))
        return String(cipher.doFinal(bytes), Charsets.UTF_8)
    }

    /** 校验 code，返回 data（可能是对象、数组或 null）。 */
    private fun dataOf(body: JSONObject): Any? {
        val code = body.optString("code", "")
        if (code != CODE_OK) {
            throw CloudException(code, friendly(code, body.optString("msg", "")))
        }
        return if (body.has("data") && !body.isNull("data")) body.get("data") else null
    }

    // ---------------- HTTP ----------------

    private fun request(
        method: String,
        url: String,
        body: String?,
        headers: Map<String, String>
    ): String {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = CONNECT_TIMEOUT
                readTimeout = READ_TIMEOUT
                useCaches = false
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (text.isBlank()) {
                throw CloudException("http-$status", "服务器返回 $status，没有内容")
            }
            return text
        } catch (e: CloudException) {
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            throw CloudException("timeout", "连接雅迪云端超时，检查网络后重试")
        } catch (e: java.net.UnknownHostException) {
            throw CloudException("dns", "解析不到云端域名，检查网络或代理")
        } catch (e: java.io.IOException) {
            throw CloudException("io", "网络异常：${e.message ?: "连接失败"}")
        } finally {
            conn?.disconnect()
        }
    }

    // ---------------- 小工具 ----------------

    private fun friendly(code: String, msg: String): String = when {
        code == CODE_TOKEN_DEAD || msg.contains("token", true) -> "登录态已失效，请重新登录"
        code == "100004" || msg.contains("未注册") -> "这个手机号还没注册雅迪账号"
        msg.contains("密码") -> "密码不正确，请再确认一下"
        msg.contains("频繁") -> "请求太频繁，稍等一会儿再试"
        msg.isBlank() -> "云端返回 $code"
        else -> msg
    }

    private fun normalizeExpire(raw: Long): Long = when {
        raw <= 0L -> 0L
        // 服务端有时给秒、有时给毫秒
        raw < 10_000_000_000L -> raw * 1000
        else -> raw
    }

    private fun round2(v: Double): Double = Math.round(v * 100.0) / 100.0
}

/** 从 JSONObject 里按候选 key 取第一个非空字符串（服务端字段名各车型不完全一致）。 */
internal fun JSONObject.str(vararg keys: String): String? {
    for (k in keys) {
        if (!has(k) || isNull(k)) continue
        val v = optString(k).trim()
        if (v.isNotEmpty() && v != "null") return v
    }
    return null
}

/** 同上，取数字。非数字或 NaN 视为没有。 */
internal fun JSONObject.num(vararg keys: String): Double? {
    for (k in keys) {
        if (!has(k) || isNull(k)) continue
        val v = optDouble(k, Double.NaN)
        if (!v.isNaN()) return v
    }
    return null
}
