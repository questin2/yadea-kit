package com.yadea.kit.core.auth

import com.yadea.kit.core.cloud.AccountMileage
import com.yadea.kit.core.cloud.CloudException
import com.yadea.kit.core.cloud.CloudMap
import com.yadea.kit.core.cloud.RideDay
import com.yadea.kit.core.cloud.RideSegment
import com.yadea.kit.core.cloud.RideSummaryRow
import com.yadea.kit.core.cloud.TrackPoint
import com.yadea.kit.core.cloud.YadeaCloud
import com.yadea.kit.core.cloud.str
import com.yadea.kit.core.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** 登录方式：真实云端账号 / 本地演示数据 */
enum class LoginMode { CLOUD, DEMO }

/**
 * 账号会话 + 车辆列表。
 *
 * 两种登录态：
 * - 演示模式：本地生成会话，不联网，界面全功能可用；
 * - 云端登录：用户在本应用里明确输入账号密码（需自行配置 cloudSecret），
 *   **会把手机上的官方 App 顶下线**（单会话），所以界面上必须先把这句话说清楚。
 *
 * 密码只用于那一次请求，不落盘；本机只保存 token 与车辆缓存。
 */
class AuthRepository(private val prefs: Prefs) {

    var account: YadeaAccount? = prefs.accountJson?.let { YadeaAccount.fromJson(it) }
        private set

    var vehicles: List<BoundVehicle> =
        prefs.vehiclesJson?.let { BoundVehicle.listFromJson(it) } ?: emptyList()
        private set

    var activeDeviceId: String? = prefs.activeDeviceId
        private set

    /**
     * 外部通道下发的 token。只驻留内存。
     * 优先于账号里存的那个 —— 账号可能是上次会话留下的，token 可能已经过期。
     */
    @Volatile
    var borrowedToken: String? = null

    /** 当前可用的 token：先借来的，再账号里存的 */
    private val token: String?
        get() = borrowedToken?.takeIf { it.isNotBlank() }
            ?: account?.token?.takeIf { it.isNotBlank() }

    val isLoggedIn: Boolean get() = account != null || token != null

    /**
     * 真正能拿去调云端的 token。
     *
     * 演示模式的 token 是本地造的 `demo_xxx`，发到云端只会被判「登录态失效」，
     * 接着 refreshLive 抛 AuthException → 整个会话被踢回登录页。
     * 之前演示模式一登录就闪回登录页就是这个原因，所以这里必须挡掉。
     */
    private val cloudToken: String?
        get() = if (account?.channel == CHANNEL_DEMO) null else token

    /** 有没有能调云端的 token（借来的或密码登录拿到的都算，演示模式不算） */
    val hasCloudToken: Boolean get() = !cloudToken.isNullOrBlank()

    /** 当前会话是不是云端登录（演示模式刷新时不该去打扰真接口） */
    val isCloud: Boolean get() = account?.channel == CHANNEL_CLOUD

    // ---------------- 登录 ----------------

    /**
     * 登录。格式先本地校验，不合法就不发请求。
     * 云端失败抛 [AuthException]，文案已经是人话，界面直接显示。
     */
    suspend fun login(phone: String, secret: String, mode: LoginMode): YadeaAccount {
        val p = phone.filter { it.isDigit() }
        if (!p.matches(Regex("^1\\d{10}$"))) {
            throw AuthException("手机号要 11 位，且以 1 开头")
        }
        return when (mode) {
            LoginMode.CLOUD -> loginCloud(p, secret)
            LoginMode.DEMO -> loginDemo(p, secret)
        }
    }

    private suspend fun loginCloud(phone: String, password: String): YadeaAccount {
        if (password.length < 6) throw AuthException("密码至少 6 位")

        val (session, list) = withContext(Dispatchers.IO) {
            try {
                val s = YadeaCloud.login(phone, password)
                val raws = YadeaCloud.bikes(s.token)
                val vs = raws.map { raw ->
                    val vin = raw.str("vin") ?: ""
                    // 轨迹类接口失败不影响登录：共享账号本来就查不到
                    val today = if (vin.isBlank()) null
                    else runCatching { YadeaCloud.today(s.token, vin) }.getOrNull()
                    val odo = if (vin.isBlank()) null
                    else runCatching { YadeaCloud.totalMileage(s.token, vin) }.getOrNull()
                    CloudMap.toVehicle(raw, today, odo)
                }
                s to vs
            } catch (e: CloudException) {
                throw AuthException(e.message ?: "云端返回错误 ${e.code}")
            }
        }

        val profile = session.profile
        val acc = YadeaAccount(
            uid = profile?.str("userId", "id", "uid", "userNo") ?: ("u" + phone.takeLast(6)),
            phone = profile?.str("mobile", "phone", "account") ?: phone,
            nickname = profile?.str("nickName", "nickname", "userName", "realName")
                ?: ("车主 " + phone.takeLast(4)),
            tags = buildList {
                add("车主")
                if (profile?.optBoolean("primaryUser", false) == true) add("主账号")
            },
            loginAt = System.currentTimeMillis(),
            token = session.token,
            channel = CHANNEL_CLOUD
        )
        account = acc
        prefs.accountJson = acc.toJson()
        replaceVehicles(list)
        return acc
    }

    private suspend fun loginDemo(phone: String, secret: String): YadeaAccount {
        if (secret.length < 4) throw AuthException("验证码是 4–6 位数字")
        delay(600) // 演示模式留一点网络感
        if (secret == "000000") throw AuthException("密码错误，还可以再试 4 次")
        val acc = YadeaAccount(
            uid = "u" + phone.takeLast(6) + "9f2c",
            phone = phone,
            nickname = "车主 " + phone.takeLast(4),
            tags = listOf("车主", "iRide 会员"),
            loginAt = System.currentTimeMillis(),
            token = "demo_" + Integer.toHexString((phone + secret).hashCode()),
            channel = CHANNEL_DEMO
        )
        account = acc
        prefs.accountJson = acc.toJson()
        replaceVehicles(DemoCloud.vehiclesOf(phone))
        return acc
    }

    // ---------------- 同步 ----------------

    /**
     * 骑行记录聚合结果。四个接口一次拉完，界面拿到的就是齐的。
     */
    data class RideBundle(
        val days: List<RideDay> = emptyList(),
        /** 近 40 天的日聚合，比 page-list 覆盖更全（后者只有最近 7 天） */
        val daily: List<RideSummaryRow> = emptyList(),
        val mileage: AccountMileage? = null,
        val lastRide: RideSegment? = null,
        val lastParking: TrackPoint? = null,
        /** 最近一段的完整轨迹点，HUD 底图和轨迹页叠加用 */
        val lastTrack: List<TrackPoint> = emptyList()
    )

    /**
     * 拉真实骑行记录。
     *
     * 四个接口按重要性排序，任何一个失败都不影响其它的：
     *   1. page-list  最近的分段行程（含起止时间/均速/极速/耗电）
     *   2. summary    近 40 天日聚合，周报柱状图和「本周里程」靠它
     *   3. calc/co2   累计里程 + 减碳
     *   4. lon-lat    最后一段轨迹的末点 = 最后停车位置
     *
     * 共享账号（primaryUser=false）四个接口全空，这是云端按账号归属数据的正常表现，
     * 不当作错误 —— 调用方据此显示「此账号看不到骑行记录」而不是「加载失败」。
     */
    suspend fun loadRides(vin: String): RideBundle {
        val tk = cloudToken ?: throw AuthException("还没有可用的登录态，请先在雅迪智行里登录")
        return withContext(Dispatchers.IO) {
            val today = LocalDate.now()
            val start = today.minusDays(39).toString()
            val end = today.toString()

            // 1) 分段行程。两页 ≈ 最近两周，足够首页和行程页
            val days = try {
                YadeaCloud.rideDays(tk, vin, pages = 2)
            } catch (e: CloudException) {
                if (e.code == YadeaCloud.CODE_TOKEN_DEAD) {
                    throw AuthException(e.message ?: "登录态已失效，请重新登录")
                }
                emptyList()
            }

            // 2) 日聚合
            val daily = runCatching {
                YadeaCloud.rideSummary(tk, vin, type = 1, startDate = start, endDate = end)
            }.getOrDefault(emptyList())

            // 3) 累计里程 / 减碳
            val mileage = runCatching { YadeaCloud.accountMileage(tk, vin) }.getOrNull()

            // 4) 最近一段的 GPS：末点就是车现在停在哪儿
            val allSegments = days.flatMap { it.segments }
            val lastRide = allSegments.maxByOrNull { it.startTime }
            val points = if (lastRide == null) emptyList() else
                runCatching { YadeaCloud.trackPoints(tk, lastRide.id) }.getOrDefault(emptyList())
            val lastParking = points.lastOrNull()?.let { tail ->
                // 地址优先取末点自己的，没有就往前找第一个带 endAddress 的
                val addr = tail.endAddress ?: tail.beginAddress
                    ?: points.lastOrNull { !it.endAddress.isNullOrBlank() }?.endAddress
                tail.copy(endAddress = addr)
            }

            RideBundle(
                days = days,
                daily = daily,
                mileage = mileage,
                lastRide = lastRide?.let { seg ->
                    if (lastParking == null) seg else seg.copy(
                        from = points.firstOrNull()?.beginAddress ?: lastParking.beginAddress,
                        to = lastParking.endAddress,
                        points = points.size
                    )
                },
                lastParking = lastParking,
                lastTrack = points
            )
        }
    }

    /** 整体刷新：车辆列表 + 每车的今日里程与累计里程（每车 2 个请求） */
    suspend fun refresh(): List<BoundVehicle> {
        if (isCloud.not() && borrowedToken.isNullOrBlank()) {
            val acc = account ?: throw AuthException("登录已失效，请重新登录")
            delay(500)
            replaceVehicles(DemoCloud.vehiclesOf(acc.phone))
            return vehicles
        }
        val tk = token ?: throw AuthException("还没有可用的登录态，请先在雅迪智行里登录")
        val list = withContext(Dispatchers.IO) {
            try {
                YadeaCloud.bikes(tk).map { raw ->
                    val vin = raw.str("vin", "frameNo", "vinCode") ?: ""
                    // 轨迹类接口失败不影响主流程：共享账号本来就查不到任何记录
                    val today = if (vin.isBlank()) null
                    else runCatching { YadeaCloud.today(tk, vin) }.getOrNull()
                    val odo = if (vin.isBlank()) null
                    else runCatching { YadeaCloud.totalMileage(tk, vin) }.getOrNull()
                    CloudMap.toVehicle(raw, today, odo)
                }
            } catch (e: CloudException) {
                throw AuthException(e.message ?: "云端返回错误 ${e.code}")
            }
        }
        replaceVehicles(list)
        return vehicles
    }

    /**
     * 只刷车辆实时快照（电量 / 续航 / 上报时间），不带轨迹统计。
     * 冷启动和定时轮询用它：一次 queryBindingBike，不按车逐个查里程。
     */
    suspend fun refreshLive(): List<BoundVehicle> {
        val tk = cloudToken ?: return vehicles
        val list = withContext(Dispatchers.IO) {
            try {
                YadeaCloud.bikes(tk).map { raw ->
                    val fresh = CloudMap.toVehicle(raw)
                    // 统计类字段这次没查，沿用上次结果，别被清成 0
                    val old = vehicles.firstOrNull { it.vin == fresh.vin && it.vin != "—" }
                    if (old == null) fresh else fresh.copy(
                        todayKm = if (fresh.todayKm > 0) fresh.todayKm else old.todayKm,
                        todayRides = if (fresh.todayRides > 0) fresh.todayRides else old.todayRides,
                        odoKm = if (fresh.odoKm > 0) fresh.odoKm else old.odoKm,
                        soh = if (fresh.soh > 0) fresh.soh else old.soh
                    )
                }
            } catch (e: CloudException) {
                // 只有 token 真失效才算登录态问题；网络抖动不要误判成掉登录
                if (e.code == YadeaCloud.CODE_TOKEN_DEAD) {
                    throw AuthException(e.message ?: "登录态已失效，请重新登录")
                }
                throw e
            }
        }
        replaceVehicles(list)
        return vehicles
    }

    fun select(deviceId: String) {
        activeDeviceId = deviceId
        prefs.activeDeviceId = deviceId
    }

    /**
     * 注入外部通道下发的登录态。
     * 不替用户登录，也不需要他的密码 —— 官方 App 自己登录，我们只读结果。
     */
    fun adoptAccount(acc: YadeaAccount) {
        account = acc
        prefs.accountJson = acc.toJson()
    }

    /** 整体替换本机缓存的车辆列表（同步、移除本机缓存都走这里） */
    fun replaceVehicles(list: List<BoundVehicle>) {
        vehicles = list
        prefs.vehiclesJson = BoundVehicle.listToJson(list)
        val keep = activeDeviceId?.takeIf { id -> list.any { it.deviceId == id } }
        activeDeviceId = keep ?: list.firstOrNull()?.deviceId
        prefs.activeDeviceId = activeDeviceId
    }

    fun logout() {
        account = null
        activeDeviceId = null
        vehicles = emptyList()
        borrowedToken = null
        prefs.clearAccount()
    }

    companion object {
        const val CHANNEL_CLOUD = "雅迪云端"
        const val CHANNEL_DEMO = "本地模拟"
    }
}

/**
 * 模拟云端：返回「这个账号名下的车」。
 * 主车就是用户账号里那台 G52PRO-M，名称原样保留，界面不做二次包装。
 * 只在演示模式下使用；云端模式车辆一律来自 queryBindingBike。
 */
private object DemoCloud {

    fun vehiclesOf(phone: String): List<BoundVehicle> = listOf(
        BoundVehicle(
            deviceId = "YD-G52PM-8721",
            displayName = "G52PRO-M",
            modelName = "雅迪 G5Ⅱ Pro-M",
            modelId = "g5ii-prom",
            plate = "赣C·A2F73",
            vin = "LYDCE2F0XPA0008721",
            battery = "72V 23Ah 石墨烯",
            screen = "5″ 1280×640",
            protocol = "iRide v2",
            color = "曜石黑",
            online = true,
            boundAt = "2025-11-02",
            odoKm = 1234.5,
            soc = 78,
            soh = 96,
            rangeKm = 62.0,
            todayKm = 12.4,
            todayRides = 3,
            lastReportAt = System.currentTimeMillis() - 4 * 60_000L
        ),
        BoundVehicle(
            deviceId = "YD-BS90-4417",
            displayName = "BS90M-2",
            modelName = "白鲨 90-M",
            modelId = "baisha-90m",
            plate = "赣C·B7K19",
            vin = "LYDCE2F03RA004417",
            battery = "60V 20Ah 铅酸",
            screen = "6″ 1280×640",
            protocol = "iRide v2",
            color = "珍珠白",
            online = false,
            boundAt = "2024-06-18",
            odoKm = 3208.6,
            soc = 41,
            soh = 88,
            rangeKm = 28.5
        )
    ).let { list ->
        if (phone.isBlank()) emptyList() else list
    }
}
