package com.yadea.kit.core.data

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.content.ContextCompat
import com.yadea.kit.core.auth.AuthException
import com.yadea.kit.core.auth.AuthRepository
import com.yadea.kit.core.auth.BoundVehicle
import com.yadea.kit.core.auth.LoginMode
import com.yadea.kit.core.auth.YadeaAccount
import com.yadea.kit.core.cloud.AccountMileage
import com.yadea.kit.core.cloud.AmapClient
import com.yadea.kit.core.cloud.CloudException
import com.yadea.kit.core.cloud.RideDay
import com.yadea.kit.core.cloud.RideSegment
import com.yadea.kit.core.cloud.RideSummaryRow
import com.yadea.kit.core.cloud.TrackPoint
import com.yadea.kit.core.cloud.YadeaCloud
import org.json.JSONArray
import org.json.JSONObject
import com.yadea.kit.core.model.Channel
import com.yadea.kit.core.model.ControlCommand
import com.yadea.kit.core.model.DayStat
import com.yadea.kit.core.model.HudSettings
import com.yadea.kit.core.model.LinkState
import com.yadea.kit.core.model.LogEvent
import com.yadea.kit.core.model.LogLevel
import com.yadea.kit.core.model.PushStat
import com.yadea.kit.core.model.Receipt
import com.yadea.kit.core.model.ReceiptStatus
import com.yadea.kit.core.model.Seed
import com.yadea.kit.core.model.Telemetry
import com.yadea.kit.core.model.Trip
import com.yadea.kit.core.design.resolveTheme
import com.yadea.kit.core.design.themeById
import com.yadea.kit.core.design.ThemeOverride
import com.yadea.kit.core.push.FramePusher
import com.yadea.kit.hud.HudRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

data class DiagItem(val name: String, val ok: Boolean)

data class AppState(
    val telemetry: Telemetry = Telemetry(),
    val link: LinkState = LinkState(),
    val channel: Channel = Channel.BLE,
    val receipts: List<Receipt> = emptyList(),
    val logs: List<LogEvent> = emptyList(),
    /** 行程与周报默认空 —— 真实数据由云端 track-ride 填，填不到就显示空状态，不拿 Seed 顶 */
    val trips: List<Trip> = emptyList(),
    val week: List<DayStat> = emptyList(),
    val themeId: String = "tech",
    /** 「我的主题」列表；themeId 命中这里时用覆盖后的令牌 */
    val customThemes: List<ThemeOverride> = emptyList(),
    val modelId: String = "g5ii-prom",
    val resolution: String = "1280×640",
    val hud: HudSettings = HudSettings(),
    val riding: Boolean = false,
    val diagRunning: Boolean = false,
    val diagResult: List<DiagItem> = emptyList(),
    val lastPush: PushStat? = null,
    val notice: String? = null,
    val channelMode: String = "both",
    val bleBound: Boolean = false,
    val realtimeDelivered: Boolean = false,
    // ---- 数据层真实化 ----
    /** 外部通道广播里解析到的全量原始字段，别名表之外的也在这里 */
    val rawFields: Map<String, String> = emptyMap(),
    /** 真源在窗口期内有数据 */
    val live: Boolean = false,
    /** 正在用演示源造数（真源在线时为 false，一个字段都不造） */
    val simulating: Boolean = true,
    /** 上次收到真源数据的时间戳 */
    val liveAt: Long = 0L,
    // ---- 账号会话：没登录时 session 为 null，整个 App 停在登录页 ----
    val session: YadeaAccount? = null,
    /**
     * 借到了官方 App 的 token。
     *
     * 账号对象我们未必认得出（字段名没见过），但有 token 就够调云端接口了 ——
     * 界面放行的判据是 `session != null || tokenReady`，不能只看 session。
     */
    val tokenReady: Boolean = false,
    /** 该账号名下的车辆，来自云端设备列表，不是本地写死的 */
    val vehicles: List<BoundVehicle> = emptyList(),
    /** 当前正在看哪台车 */
    val activeDeviceId: String? = null,
    val authBusy: Boolean = false,
    val authError: String? = null,
    val vehiclesRefreshing: Boolean = false,
    val vehiclesSyncedAt: Long = 0L,
    // ---- 超速提醒：本地按车速算，不依赖模块 ----
    val speedAlertOn: Boolean = true,
    val speedAlertKmh: Int = 25,
    /** 最近一次触发提醒时的车速，UI 用来高亮 */
    val lastSpeedAlertKmh: Double = 0.0,
    /** 累计触发次数 */
    val speedAlertCount: Int = 0,
    /** 续航校正系数，1.0 = 照云端原值 */
    val rangeFactor: Float = 1.0f,
    // ---- 真实骑行记录（云端 track-ride 系列，替代 Seed 假数据）----
    /** 按天分组的原始记录，轨迹地图和详情用 */
    val rideDays: List<RideDay> = emptyList(),
    /** 累计里程 + 减碳 */
    val accountMileage: AccountMileage? = null,
    /** 最近一段骑行（出发时间最晚的分段） */
    val lastRide: RideSegment? = null,
    /** 最近一次骑行的末点 = 最后停车位置。云端没有实时定位接口，这是唯一来源 */
    val lastParking: TrackPoint? = null,
    /** 最近一段的完整轨迹点 */
    val lastTrack: List<TrackPoint> = emptyList(),
    /** 高德静态地图底图（1280×640 已叠好轨迹）。HUD 用它当背景 */
    val basemap: Bitmap? = null,
    val basemapAt: Long = 0L,
    /** 是否用真实地图。关掉省流量和配额 */
    val realMap: Boolean = true,
    /** 停车点实况天气（高德），失败为 null，界面显示「天气未知」 */
    val weather: AmapClient.Weather? = null,
    /** 推图是否开启：开启后按帧率渲染 1280×640 并落盘，由外部数据模块来拉 */
    val pushEnabled: Boolean = false,
    /** 目标帧率（1–30）。停靠 2fps，巡航 8fps，路口 15+ */
    val pushFps: Int = 2,
    /** 底图对应的中心点，车移动超过阈值就重拉 */
    val basemapCenter: TrackPoint? = null,
    val ridesLoading: Boolean = false,
    val ridesAt: Long = 0L,
    /** 骑行记录拉取失败的原因（共享账号恒为空是正常的，不算失败） */
    val ridesError: String? = null
) {
    /** 当前车辆；账号下没车时为 null，界面要显示空状态而不是假数据 */
    val activeVehicle: BoundVehicle?
        get() = vehicles.firstOrNull { it.deviceId == activeDeviceId } ?: vehicles.firstOrNull()

    /** 有真实骑行记录可展示（而不是靠 Seed 占位） */
    val hasRides: Boolean get() = rideDays.isNotEmpty()
}

/**
 * 全局数据仓库。通道优先级 BLE > ChannelBridge > Cloud。
 *
 * 数据来源分两种状态，界面上任何数字都对应其中之一：
 *  - [AppState.live]      实时通道在 LIVE_WINDOW_MS 内推过数据，遥测全部来自真车，演示源完全停摆
 *  - [AppState.simulating] 没连上真车，跑演示源把界面喂饱，控车回执明确标注「演示」
 *
 * 真源在线时 tick() 不写任何遥测字段 —— 早期版本每秒无条件写 speedKmh=0、
 * 随机化 rssi/latency，会把实时通道给的真值一秒后冲掉。
 */
class VehicleRepository(private val app: Application) {

    companion object {
        /** 超过这个时间没收到实时数据就认为掉线，退回演示源 */
        private const val LIVE_WINDOW_MS = 6_000L
        /** 控车指令等不到车辆状态确认的时长 */
        private const val ACK_TIMEOUT_MS = 3_500L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = Prefs(app)

    /** 账号会话 + 账号下的车辆列表（本地缓存，可离线看到上次同步的车） */
    private val auth = AuthRepository(prefs)

    /** 云端轮询间隔。queryBindingBike 自带实时快照，60 秒一次足够。 */
    private val cloudIntervalMs = 60_000L
    private var lastCloudAt = 0L

    private val _state = MutableStateFlow(restoreState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    /**
     * 推图引擎。之前这个类写完就没人 new 过，HUD 页那个按钮只压缩不落盘，
     * 外部数据模块永远拉不到帧 —— 等于投屏功能不存在。现在真正接上：
     * 开启后按 [AppState.pushFps] 渲染并写 cacheDir/hud/frame.jpg，
     * 模块通过 FrameProvider 的 fd 读走。
     */
    private val pusher = FramePusher(app) {
        val s = _state.value
        HudRenderer.render(resolveTheme(s.themeId, s.customThemes), s, null, s.basemap)
    }

    /**
     * 冷启动恢复：登录态、车辆列表、当前车辆一起还原。
     * 没登录过就返回 session = null 的状态，界面停在登录页，不会先闪一眼假车况。
     */
    private fun restoreState(): AppState {
        val account = auth.account
        val vs = auth.vehicles
        val active = auth.activeDeviceId ?: vs.firstOrNull()?.deviceId
        val v = vs.firstOrNull { it.deviceId == active }
        return AppState(
            themeId = prefs.themeId,
            customThemes = ThemeOverride.parse(prefs.themeOverridesJson),
            modelId = v?.modelId ?: prefs.modelId,
            resolution = v?.resolutionHint?.takeIf { r -> r in Seed.resolutions } ?: "1280×640",
            hud = prefs.loadHud(),
            channelMode = prefs.channelMode,
            link = LinkState(realtimeReady = false, realtimeVersion = "未安装"),
            telemetry = seedTelemetry(Telemetry(), v),
            session = account,
            vehicles = vs,
            activeDeviceId = active,
            vehiclesSyncedAt = account?.loginAt ?: 0L,
            speedAlertOn = prefs.speedAlertOn,
            speedAlertKmh = prefs.speedAlertKmh,
            rangeFactor = prefs.rangeFactor,
            realMap = prefs.realMap,
            pushEnabled = false,   // 推图耗电，不自动恢复；用户手动开
            pushFps = prefs.pushFps
        )
    }

    /** 把账号里那台车的静态信息灌进遥测；真源接上后会被实时数据覆盖 */
    private fun seedTelemetry(base: Telemetry, v: BoundVehicle?): Telemetry {
        if (v == null) return base
        return corrected(
            base.copy(
                soc = v.soc,
                rangeRawKm = v.rangeKm,
                rangeKm = v.rangeKm,
                soh = v.soh,
                odoKm = v.odoKm,
                plate = v.plate,
                vin = v.vin,
                voltage = if (v.battery.startsWith("60V")) 62.4 else 74.3,
                // 今日数据跟着车走：离线车的今日里程是 0，不是上一台车的数字
                todayKm = v.todayKm,
                todayRides = v.todayRides,
                todayMinutes = if (v.todayKm > 0) base.todayMinutes else 0,
                speedKmh = 0.0,
                motorW = if (v.online) base.motorW else 0
            )
        )
    }

    /**
     * 续航校正（幂等）。
     *
     * 云端 `remMileage` 在部分车型上明显偏高（官方社区案例：66% 报 170 km，
     * 实测约 88 km）。界面不该把虚高的数字当真实续航展示，也不该偷偷改数——
     * 所以：原值留一份在 [Telemetry.rangeRawKm]，展示值 = 原值 × 用户设的系数，
     * 系数默认为 1.0（即完全照云端）。反复调用不会重复打折。
     */
    private fun corrected(t: Telemetry): Telemetry {
        val raw = if (t.rangeRawKm > 0.0) t.rangeRawKm else t.rangeKm
        val f = prefs.rangeFactor
        return t.copy(rangeRawKm = raw, rangeKm = raw * f)
    }

    private val bridge = ChannelBridge(
        ctx = app,
        onStatus = { status -> onChannelStatus(status) },
        onLog = { e -> pushLog(e) },
        onAccount = { o -> onChannelAccount(o) },
        onVehicles = { arr -> onChannelVehicles(arr) },
        onApiRaw = { raw -> onChannelApiRaw(raw) },
        onModuleLog = { msg -> pushLog(LogEvent(now(), LogLevel.STATUS, msg, "MODULE")) },
        onToken = { tk -> onChannelToken(tk) }
    )

    private val ble = BleClient(
        ctx = app,
        onLog = { line -> pushLog(LogEvent(now(), LogLevel.BLE, line, "GATT")) },
        onState = { connected, name, mac -> onBleState(connected, name, mac) },
        onFrame = { bytes ->
            _state.update { it.copy(link = it.link.copy(packets = it.link.packets + 1)) }
            if (bytes.size > 0) {
                pushLog(LogEvent(now(), LogLevel.BLE, "帧 ${bytes.size}B", macSafe()))
            }
        },
        onRssi = { rssi -> _state.update { it.copy(link = it.link.copy(rssi = rssi)) } }
    )

    /** 已下发、等车辆状态确认的控车指令 */
    private class Pending(val id: Long, val at: Long, val expect: (Telemetry) -> Boolean)

    private val pending = mutableListOf<Pending>()

    private var ticker: Job? = null
    private var routeT = 0f

    fun start() {
        bridge.register()
        // 高德 Web 服务 key 是运行时可换的，每次启动从 Prefs 灌一次
        AmapClient.apiKey = prefs.amapKey
        // 模块缓存着官方 App 最近一次的登录响应与车辆列表，要一份回来
        bridge.requestAuth()
        // 有登录态但车辆缓存是空的（换机、升级、上次清过缓存）：补一次同步
        val st = _state.value
        if (st.session != null && st.vehicles.isEmpty()) {
            refreshVehicles()
        } else if (st.session != null && auth.isCloud) {
            // 云端会话：冷启动拉一次实时快照（电量/续航/上报时间）
            syncLiveSilently()
            // 骑行记录比快照重，晚一点再拉，不抢首屏
            scope.launch {
                delay(1_500)
                loadRides()
            }
        }
        if (ticker == null) {
            ticker = scope.launch {
                while (isActive) {
                    delay(1000)
                    tick()
                }
            }
        }
    }

    /**
     * 静默刷新车辆快照。token 失效就回登录页 —— 显示过期数据比让人重登更糟。
     * 网络问题只记日志，不动会话。
     */
    private fun syncLiveSilently() {
        val st = _state.value
        // 有借来的 token 就够调云端，不必等账号对象（那个我们未必认得出）
        if (!auth.hasCloudToken || st.vehiclesRefreshing) return
        _state.update { it.copy(vehiclesRefreshing = true) }
        scope.launch {
            try {
                val vs = auth.refreshLive()
                val active = auth.activeDeviceId ?: vs.firstOrNull()?.deviceId
                val v = vs.firstOrNull { it.deviceId == active }
                _state.update {
                    it.copy(
                        vehicles = vs,
                        activeDeviceId = active,
                        vehiclesRefreshing = false,
                        vehiclesSyncedAt = System.currentTimeMillis(),
                        telemetry = seedTelemetry(it.telemetry, v)
                    )
                }
            } catch (e: AuthException) {
                auth.logout()
                _state.update {
                    it.copy(
                        session = null,
                        tokenReady = false,
                        vehicles = emptyList(),
                        activeDeviceId = null,
                        vehiclesRefreshing = false,
                        vehiclesSyncedAt = 0L,
                        telemetry = Telemetry(),
                        authError = e.message ?: "登录态已失效，请回雅迪智行重新登录"
                    )
                }
                pushLog(LogEvent(now(), LogLevel.AUTH, "token 失效 · 已退出", "云端"))
            } catch (e: Throwable) {
                _state.update { it.copy(vehiclesRefreshing = false) }
                pushLog(LogEvent(now(), LogLevel.CLOUD, "同步失败 · ${e.message ?: "网络异常"}", "云端"))
            }
        }
    }

    fun stop() {
        ticker?.cancel()
        ticker = null
        pusher.enabled = false
        pusher.stop()
        bridge.unregister()
        ble.disconnect()
    }

    // ---------------- 真实骑行记录 ----------------

    /**
     * 拉云端骑行记录并替换 Seed 假数据。
     *
     * 这一步是整个「数据真实化」的关键：骑行档案、周报、今日里程、
     * 累计里程/减碳、最后停车点，全部由它一次填满。
     *
     * 失败分两种：
     *  - token 失效 → 退出登录回登录页（显示过期数据比如实告知更糟）
     *  - 其他错误   → 只记 ridesError，界面显示「暂无记录」而不是编数字
     */
    fun loadRides() {
        val st = _state.value
        val v = st.activeVehicle ?: run {
            _state.update { it.copy(ridesLoading = false) }
            return
        }
        if (!auth.hasCloudToken || st.ridesLoading) return
        if (v.vin.isBlank() || v.vin == "—") {
            _state.update { it.copy(ridesError = "这台车没有车架号，查不了骑行记录") }
            return
        }
        _state.update { it.copy(ridesLoading = true, ridesError = null) }
        scope.launch {
            try {
                val bundle = auth.loadRides(v.vin)
                val trips = toTrips(bundle.days)
                val week = toWeek(bundle.daily, bundle.days)
                _state.update {
                    it.copy(
                        rideDays = bundle.days,
                        accountMileage = bundle.mileage ?: it.accountMileage,
                        lastRide = bundle.lastRide,
                        lastParking = bundle.lastParking,
                        lastTrack = bundle.lastTrack,
                        trips = if (trips.isNotEmpty()) trips else emptyList(),
                        week = if (week.isNotEmpty()) week else emptyList(),
                        ridesLoading = false,
                        ridesAt = System.currentTimeMillis(),
                        ridesError = if (bundle.days.isEmpty() && bundle.daily.isEmpty())
                            "这个账号查不到骑行记录（共享账号看不到车主数据）" else null,
                        // 今日里程以云端日聚合为准，比列表快照的 todayKm 准
                        telemetry = bundle.daily.firstOrNull {
                            it.startDate == LocalDate.now().toString()
                        }?.let { today ->
                            it.telemetry.copy(
                                todayKm = today.km,
                                todayRides = today.rides,
                                todayMinutes = today.seconds / 60
                            )
                        } ?: it.telemetry
                    )
                }
                if (bundle.days.isNotEmpty()) {
                    pushLog(
                        LogEvent(
                            now(), LogLevel.CLOUD,
                            "骑行记录 ${bundle.days.size} 天 / ${bundle.days.sumOf { d -> d.segments.size }} 段 · " +
                                "累计 ${bundle.mileage?.let { m -> String.format(Locale.US, "%.0f", m.totalKm) } ?: "—"} km",
                            "云端"
                        )
                    )
                }
                // 有停车位置就去拉一张真实地图当 HUD 底图
                if (bundle.lastParking != null) loadBasemap()
            } catch (e: AuthException) {
                auth.logout()
                _state.update {
                    it.copy(
                        session = null, tokenReady = false, vehicles = emptyList(),
                        activeDeviceId = null, ridesLoading = false,
                        telemetry = Telemetry(),
                        authError = e.message ?: "登录态已失效，请回雅迪智行重新登录"
                    )
                }
            } catch (e: Throwable) {
                _state.update {
                    it.copy(ridesLoading = false, ridesError = e.message ?: "骑行记录拉取失败")
                }
                pushLog(LogEvent(now(), LogLevel.CLOUD, "骑行记录失败 · ${e.message}", "云端"))
            }
        }
    }

    /**
     * 拉一张真实地图当 HUD 底图。
     *
     * 中心点用轨迹的包围盒中心，缩放按跨度算 —— 这样整条路线刚好铺满画面，
     * 不会出现「画了半条线」或者「缩到只剩一个点」。
     * 没有轨迹但有停车点时，以停车点为中心放大到街区级。
     *
     * 同一位置 5 分钟内不重复拉，省高德配额（免费额度按次算）。
     */
    fun loadBasemap(force: Boolean = false) {
        if (!prefs.realMap || !AmapClient.ready) return
        val st = _state.value
        val track = st.lastTrack
        val center = st.lastParking ?: track.lastOrNull() ?: return

        if (!force) {
            val old = st.basemapCenter
            if (old != null && st.basemap != null &&
                abs(old.lat - center.lat) < 0.002 && abs(old.lon - center.lon) < 0.002 &&
                System.currentTimeMillis() - st.basemapAt < 5 * 60_000L
            ) return
        }

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val b = AmapClient.Bounds.of(track, padRatio = 0.18)
                    val lat: Double
                    val lon: Double
                    val zoom: Int
                    if (b != null && track.size >= 2) {
                        lat = (b.minLat + b.maxLat) / 2
                        lon = (b.minLon + b.maxLon) / 2
                        zoom = zoomForSpan(lat, b.maxLon - b.minLon, AmapClient.MAP_W)
                    } else {
                        lat = center.lat
                        lon = center.lon
                        zoom = 16
                    }
                    val bmp = AmapClient.staticMap(
                        lat = lat,
                        lon = lon,
                        zoom = zoom,
                        width = AmapClient.MAP_W,
                        height = AmapClient.MAP_H,
                        path = if (track.size >= 2) track else emptyList(),
                        markers = listOf(AmapClient.Marker(center.lat, center.lon, "停")),
                        cacheKey = "hud-$lat-$lon-$zoom-${track.size}"
                    ) ?: return@withContext null
                    // 顺手拿停车点的实况天气，一次 IO 里做完，别为一张小卡片再开一轮
                    Triple(bmp, TrackPoint(lat, lon), AmapClient.weather(center.lat, center.lon))
                } catch (e: Throwable) {
                    pushLog(LogEvent(now(), LogLevel.CLOUD, "地图失败 · ${e.message}", "高德"))
                    null
                }
            } ?: return@launch

            _state.update {
                it.copy(
                    basemap = result.first,
                    basemapAt = System.currentTimeMillis(),
                    basemapCenter = result.second,
                    weather = result.third ?: it.weather
                )
            }
            pushLog(
                LogEvent(
                    now(), LogLevel.CLOUD,
                    "HUD 底图已就绪 ${result.first.width}×${result.first.height}" +
                        if (track.size >= 2) " · 叠 ${track.size} 个轨迹点" else "",
                    "高德"
                )
            )
        }
    }

    // ---------------- 高德配置 ----------------

    fun amapKey(): String = prefs.amapKey

    /** 换 key 立即生效；清空则地图降级为自绘底图 */
    fun setAmapKey(key: String) {
        prefs.amapKey = key
        AmapClient.apiKey = prefs.amapKey
        // key 换了，旧底图作废
        _state.update { it.copy(basemap = null, basemapCenter = null) }
        if (prefs.amapKey.isBlank()) {
            notice("已清空高德 key · 地图回退到自绘底图")
        } else {
            scope.launch {
                val err = withContext(Dispatchers.IO) { AmapClient.verify() }
                if (err == null) {
                    notice("高德 key 已生效")
                    loadBasemap(force = true)
                } else {
                    notice("高德 key 不可用：$err")
                }
            }
        }
    }

    /** 设置页「测试 key」：返回 null 表示可用 */
    fun verifyAmapKey(): String? = AmapClient.verify()

    fun setRealMap(on: Boolean) {
        prefs.realMap = on
        _state.update {
            if (on) it.copy(realMap = true)
            else it.copy(realMap = false, basemap = null, basemapCenter = null)
        }
        if (on) loadBasemap(force = true)
        notice(if (on) "HUD 使用真实地图" else "HUD 使用自绘底图")
    }

    /**
     * 按经纬跨度反推 zoom。     *
     * 高德 z 级下，1 像素 ≈ 156543·cos(lat)/2^z 米（Web 墨卡托）。
     * 要让 span 米刚好铺满 widthPx，解出 z = log2(156543·cos(lat)·widthPx/span)。
     * 夹在 10..17：小于 10 整个城市都糊了，大于 17 没街道细节。
     */
    private fun zoomForSpan(lat: Double, lonSpanDeg: Double, widthPx: Int): Int {
        val metersPerDeg = 111_320.0 * kotlin.math.cos(Math.toRadians(lat))
        val spanM = lonSpanDeg * metersPerDeg
        if (spanM <= 1.0) return 16
        val z = kotlin.math.log2(
            156_543.0 * kotlin.math.cos(Math.toRadians(lat)) * widthPx / spanM
        )
        return z.toInt().coerceIn(10, 17)
    }

    /** 云端按天记录 → 行程页的条目。只取最近 14 天，再往前翻页另说。 */
    private fun toTrips(days: List<RideDay>): List<Trip> = days.take(14).map { d ->
        val avg = d.segments.mapNotNull { it.avgSpeed }.takeIf { it.isNotEmpty() }?.average()
            ?: if (d.minutes > 0) d.km * 60.0 / d.minutes else 0.0
        // consumePower 是 kWh，折成 Wh/km；没有耗电数据就留 0，不估算
        val wh = d.segments.mapNotNull { it.power }.takeIf { it.isNotEmpty() }
            ?.let { p -> p.sum() * 1000.0 / d.km.coerceAtLeast(0.1) } ?: 0.0
        val firstStart = d.segments.minByOrNull { it.startTime }?.startTime ?: ""
        Trip(
            day = d.date.takeLast(2),
            title = periodOf(firstStart) + if (d.rides > 1) " · ${d.rides} 段" else "",
            tag = if (d.km >= 25) "长距离" else null,
            km = d.km,
            minutes = d.minutes,
            avgSpeed = avg,
            whPerKm = wh
        )
    }

    /**
     * 周报柱状图：最近 7 天，按时间正序（左旧右新）。
     *
     * UI 的 bars/line 是按 0..1 比例画高度的，所以这里做归一化：
     * 柱 = 当天里程占比，线 = 当天骑行时长占比。真实数值在 label 之外由行程列表给。
     */
    private fun toWeek(daily: List<RideSummaryRow>, days: List<RideDay>): List<DayStat> {
        // 优先用日聚合（覆盖 40 天），没有再退回 page-list
        val byDate = LinkedHashMap<String, Pair<Double, Int>>()
        if (daily.isNotEmpty()) {
            daily.forEach { byDate[it.startDate] = it.km to it.seconds }
        } else {
            days.forEach { byDate[it.date] = it.km to it.seconds }
        }
        if (byDate.isEmpty()) return emptyList()

        val today = LocalDate.now()
        val win = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val rows = win.map { d ->
            val key = d.toString()
            val hit = byDate[key]
            val km = hit?.first ?: 0.0
            val mins = ((hit?.second ?: 0) / 60).coerceAtLeast(0)
            Triple(weekLabel(d), km, mins)
        }
        val maxKm = (rows.maxOfOrNull { it.second }?.takeIf { it > 0 }) ?: 1.0
        val maxMin = (rows.maxOfOrNull { it.third }?.takeIf { it > 0 }?.toDouble()) ?: 1.0
        return rows.map { (label, km, mins) ->
            DayStat(
                label = label,
                km = (km / maxKm).toFloat().coerceIn(0f, 1f),
                wh = (mins.toDouble() / maxMin).toFloat().coerceIn(0f, 1f)
            )
        }
    }

    private fun weekLabel(d: LocalDate): String = when (d.dayOfWeek.value) {
        1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"
        5 -> "周五"; 6 -> "周六"; else -> "周日"
    }

    /** 从出发时间猜时段。云端不给「通勤」这种语义标签，只能按钟点归。 */
    private fun periodOf(startTime: String): String {
        val t = startTime.replace('T', ' ')
        val hour = t.takeIf { it.length >= 13 }?.substring(11, 13)?.toIntOrNull() ?: return "骑行"
        return when (hour) {
            in 5..8 -> "早高峰"
            in 9..11 -> "上午出行"
            in 12..13 -> "午间出行"
            in 14..16 -> "下午出行"
            in 17..19 -> "晚高峰"
            in 20..23 -> "夜间出行"
            else -> "凌晨出行"
        }
    }

    // ---------------- 每秒心跳 ----------------

    private fun tick() {
        val now = System.currentTimeMillis()
        expirePending(now)

        // 云端快照每 60 秒拉一次（电量 / 剩余里程 / 上报时间）。
        // 放在最前面：BLE 真源在线时 tick 会提前 return，云端快照不能跟着停。
        if (auth.hasCloudToken && now - lastCloudAt > cloudIntervalMs) {
            lastCloudAt = now
            syncLiveSilently()
        }

        val st = _state.value
        val live = st.liveAt > 0 && now - st.liveAt < LIVE_WINDOW_MS
        val channelUp = bridge.available

        if (live) {
            // 真源在线：一个遥测字段都不造，link 里的统计也交给真实通道
            _state.update {
                it.copy(
                    live = true,
                    simulating = false,
                    link = it.link.copy(
                        realtimeReady = true,
                        realtimeVersion = "已连通",
                        framesPerSec = if (it.riding) it.link.framesPerSec else 2
                    )
                )
            }
            return
        }

        if (st.live || !st.simulating) {
            // 刚从真源掉线，或演示被关掉：把状态摆正，不立刻灌演示数据
            _state.update {
                it.copy(
                    live = false,
                    simulating = prefs.simulate,
                    link = it.link.copy(realtimeReady = channelUp, realtimeVersion = if (channelUp) "已连通" else "未安装")
                )
            }
            if (!prefs.simulate) return
        }

        simulateTick(st, channelUp)
    }

    // ---------------- 演示源（仅在没连真车时跑） ----------------

    private fun simulateTick(st: AppState, channelUp: Boolean) {
        val t = st.telemetry
        val riding = st.riding

        // 静止 2 帧/秒，巡航 8 帧/秒，复杂路口 15–20 帧/秒（策划稿 §5.1）
        val fps = if (!riding) 2 else {
            val nearTurn = sin(routeT * 0.7f) > 0.55f
            if (nearTurn) Random.nextInt(15, 21) else 8
        }

        if (!riding) {
            _state.update {
                it.copy(
                    live = false,
                    simulating = true,
                    telemetry = t.copy(speedKmh = 0.0, motorW = 0),
                    link = it.link.copy(
                        framesPerSec = fps,
                        rssi = (-63..-52).random(),
                        latencyMs = (35..55).random(),
                        realtimeReady = channelUp,
                        realtimeVersion = if (channelUp) "已连通" else "未安装",
                        cloudLastSyncSec = if (it.link.cloudLastSyncSec >= 30) 1 else it.link.cloudLastSyncSec + 1
                    )
                )
            }
            return
        }

        routeT += 0.02f
        val target = 26.0 + sin(routeT * 2.1f) * 7.0
        val speed = (t.speedKmh + (target - t.speedKmh) * 0.35).coerceIn(0.0, 53.0)
        val dOdo = speed / 3600.0

        _state.update {
            it.copy(
                live = false,
                simulating = true,
                telemetry = t.copy(
                    speedKmh = speed,
                    odoKm = t.odoKm + dOdo,
                    todayKm = t.todayKm + dOdo,
                    motorW = (speed * 12).toInt().coerceIn(180, 760),
                    soc = if ((routeT * 100).toInt() % 240 == 0) (t.soc - 1).coerceAtLeast(0) else t.soc,
                    voltage = 74.3 - (100 - t.soc) * 0.02,
                    rangeKm = (t.soc * 0.79).coerceAtMost(99.9)
                ),
                link = it.link.copy(
                    framesPerSec = fps,
                    rssi = (-58..-48).random(),
                    latencyMs = (30..48).random(),
                    packets = it.link.packets + fps,
                    realtimeReady = channelUp,
                    realtimeVersion = if (channelUp) "已连通" else "未安装",
                    cloudLastSyncSec = if (it.link.cloudLastSyncSec >= 30) 1 else it.link.cloudLastSyncSec + 1
                )
            )
        }
    }

    fun toggleRide() {
        val riding = !_state.value.riding
        _state.update { it.copy(riding = riding) }
        pushLog(
            LogEvent(
                now(),
                LogLevel.BLE,
                if (riding) "模拟骑行开始（用于验证传图帧率）" else "模拟骑行结束",
                "SIM"
            )
        )
        notice(if (riding) "已切到模拟骑行 · 帧率随路况自适应" else "已回到停靠态 · 2 帧/秒")
    }

    // ---------------- 外部通道 / BLE 回调 ----------------

    private fun onChannelStatus(status: ChannelStatus) {
        val now = System.currentTimeMillis()
        val merged = corrected(TelemetryMapper.apply(_state.value.telemetry, status.patch))
        _state.update {
            it.copy(
                telemetry = merged,
                rawFields = status.raw,
                liveAt = now,
                live = true,
                simulating = false,
                channel = Channel.LIVE,
                realtimeDelivered = true,
                link = it.link.copy(realtimeReady = true, realtimeVersion = "已连通", connected = true)
            )
        }
        reconcilePending(merged, now)
        checkSpeedAlert(merged, now)
    }

    /** 上一次超速提醒的时间戳，冷却用 */
    private var lastSpeedAlertAt = 0L

    /**
     * 超速提醒。
     *
     * 不订阅模块的 SPEED_ALERT —— 那是上游模块的功能，我们自己的模块没有，
     * 装不上模块时更是收不到。车况里本来就有 `currentSpeedValue`，本地算最可靠：
     * 只要收到真源车速，超过阈值就记一条并提示，冷却期内不重复。
     */
    private fun checkSpeedAlert(t: Telemetry, now: Long) {
        val st = _state.value
        if (!st.speedAlertOn) return
        val v = t.speedKmh
        if (v <= st.speedAlertKmh) return
        if (now - lastSpeedAlertAt < prefs.speedAlertCooldownS * 1000L) return
        lastSpeedAlertAt = now
        _state.update {
            it.copy(lastSpeedAlertKmh = v, speedAlertCount = it.speedAlertCount + 1)
        }
        pushLog(
            LogEvent(
                now(), LogLevel.SPEED,
                "超速 ${v.toInt()} km/h · 阈值 ${st.speedAlertKmh}", "LOCAL"
            )
        )
        notice("超速 ${v.toInt()} km/h · 已超过 ${st.speedAlertKmh} km/h")
    }

    /** 续航校正系数；1.0 = 照云端原值，0.5 = 打对折 */
    fun setRangeFactor(f: Float) {
        prefs.rangeFactor = f
        val fixed = prefs.rangeFactor
        var raw = 0.0
        _state.update {
            val t = corrected(it.telemetry)
            raw = t.rangeRawKm
            it.copy(rangeFactor = fixed, telemetry = t)
        }
        notice(
            if (fixed >= 0.99f) "续航按云端原值显示"
            else "续航已按 ×$fixed 校正 · 云端原值 ${raw.toInt()} km"
        )
    }

    /** 超速提醒设置；0 表示关掉 */
    fun setSpeedAlert(on: Boolean, kmh: Int, cooldownS: Int) {
        prefs.speedAlertOn = on
        prefs.speedAlertKmh = kmh.coerceIn(10, 120)
        prefs.speedAlertCooldownS = cooldownS.coerceIn(5, 300)
        _state.update {
            it.copy(speedAlertOn = on, speedAlertKmh = kmh.coerceIn(10, 120))
        }
        notice(if (on) "超速提醒已开启 · ${kmh} km/h" else "超速提醒已关闭")
    }

    /**
     * 模块抓到了官方 App 的账号对象：采用它。
     *
     * 字段名我们没见过，认不出来就跳过 —— 有 token 就够调接口，昵称只是锦上添花。
     */
    private fun onChannelAccount(o: JSONObject) {
        val uid = o.optString("userId").ifBlank { o.optString("user_id") }
        val phone = o.optString("mobile").ifBlank { o.optString("phone") }
        if (uid.isBlank() && phone.isBlank()) {
            pushLog(LogEvent(now(), LogLevel.AUTH, "账号响应里没有可识别的字段", "MODULE"))
            return
        }
        val acc = YadeaAccount(
            uid = uid.ifBlank { "未知" },
            phone = phone,
            nickname = o.optString("nickName").ifBlank { o.optString("userName") }.ifBlank { "车主" },
            tags = listOf("车主"),
            loginAt = System.currentTimeMillis(),
            // token 走 auth.borrowedToken，这里不重复存
            token = "",
            channel = "官方 App 登录态"
        )
        auth.adoptAccount(acc)
        _state.update { it.copy(session = acc) }
        pushLog(LogEvent(now(), LogLevel.AUTH, "已采用官方登录态 · ${acc.shortUid}", acc.channel))
        notice("已接入官方 App 登录态 · ${acc.maskedPhone}")
    }

    /**
     * 模块抓到了官方 App 响应里的车辆列表。
     *
     * 只记日志，不覆盖云端数据 —— 车辆数据的唯一来源是 queryBindingBike，
     * 模块抓到的可能是不完整的中间响应。
     */
    private fun onChannelVehicles(arr: JSONArray) {
        pushLog(
            LogEvent(
                now(), LogLevel.CLOUD,
                "模块捕获到 ${arr.length()} 台车（仅记录，数据以云端为准）", "MODULE"
            )
        )
    }

    /** 官方响应里到底有哪些 key —— 认不出字段时靠它人工看 */
    private fun onChannelApiRaw(raw: String) {
        pushLog(LogEvent(now(), LogLevel.CLOUD, "API 结构 · $raw", "MODULE"))
    }

    /**
     * 模块借到了官方 App 的 token：拿它直接调官方云端。
     *
     * 不重新登录，所以不会把用户手机上的雅迪智行顶下线（雅迪单会话）。
     * token 只驻留内存，不落盘、不进日志。
     */
    private fun onChannelToken(tk: String) {
        auth.borrowedToken = tk
        pushLog(LogEvent(now(), LogLevel.AUTH, "token 就绪（${tk.length} 字符），开始拉取官方车辆", "云端"))
        // 账号对象可能抓不到，但有 token 就该放行 —— 否则界面永远卡在引导页
        _state.update { it.copy(tokenReady = true) }
        lastCloudAt = System.currentTimeMillis()
        syncLiveSilently()
    }

    private fun onBleState(connected: Boolean, name: String?, mac: String?) {
        _state.update {
            it.copy(
                bleBound = connected,
                channel = if (connected) Channel.BLE else it.channel,
                link = it.link.copy(connected = connected)
            )
        }
        notice(
            when {
                connected -> "蓝牙已连接 ${name ?: mac ?: ""}"
                else -> "蓝牙连接已断开"
            }
        )
    }

    private fun macSafe(): String = "GATT"

    // ---------------- 控车 ----------------

    fun control(cmd: ControlCommand) {
        // 「刷新」不是车控命令：上游是独立的 UPDATE 广播，走控制通道会被当成未知命令丢掉
        if (cmd == ControlCommand.UPDATE) {
            val ok = bridge.requestUpdate()
            notice(if (ok) "已请求刷新车况" else "刷新请求发送失败")
            return
        }
        val id = System.currentTimeMillis()
        val time = hhmm()
        _state.update {
            it.copy(
                receipts = (listOf(Receipt(id, time, cmd.label, ReceiptStatus.PENDING)) + it.receipts)
                    .take(8)
            )
        }

        val sent = bridge.sendControl(cmd.wire)
        if (!sent) {
            settle(id, ReceiptStatus.FAIL, 0, "控制广播发送失败")
            return
        }

        if (!_state.value.live) {
            // 演示模式：照旧改本地状态，但回执写明是演示，绝不冒充车辆已执行
            applyEffect(cmd)
            scope.launch {
                delay(Random.nextLong(420, 880))
                settle(id, ReceiptStatus.OK, Random.nextLong(320, 900), "演示回执 · 未连接车辆")
            }
            return
        }

        val expect = expectation(cmd)
        if (expect == null) {
            settle(id, ReceiptStatus.OK, 0, "已下发 · 无可核对的状态字段")
        } else {
            pending += Pending(id, System.currentTimeMillis(), expect)
        }
    }

    /**
     * 每条指令对应的「车辆状态应该变成什么样」。
     * 返回 null 表示这个指令没有可观测的状态字段，只能认「广播已抛出」。
     */
    private fun expectation(cmd: ControlCommand): ((Telemetry) -> Boolean)? = when (cmd) {
        ControlCommand.LOCK -> { t: Telemetry -> t.parkingStatus == 0 }
        ControlCommand.UNLOCK -> { t: Telemetry -> t.parkingStatus == 1 }
        ControlCommand.POWER_ON -> { t: Telemetry -> t.onOffStatus == 11 }
        ControlCommand.POWER_OFF -> { t: Telemetry -> t.onOffStatus != 11 }
        ControlCommand.GEAR_1 -> { t: Telemetry -> t.gear == 1 }
        ControlCommand.GEAR_2 -> { t: Telemetry -> t.gear == 2 }
        ControlCommand.GEAR_3 -> { t: Telemetry -> t.gear == 3 }
        ControlCommand.GEAR_4 -> { t: Telemetry -> t.gear == 4 }
        ControlCommand.GEAR_5 -> { t: Telemetry -> t.gear == 5 }
        ControlCommand.GEAR_6 -> { t: Telemetry -> t.gear == 6 }
        ControlCommand.CRUISE_ON -> { t: Telemetry -> t.cruiseOn }
        ControlCommand.CRUISE_OFF -> { t: Telemetry -> !t.cruiseOn }
        ControlCommand.RECOVERY_1 -> { t: Telemetry -> t.energyRecovery == 0 }
        ControlCommand.RECOVERY_2 -> { t: Telemetry -> t.energyRecovery == 1 }
        ControlCommand.RECOVERY_3 -> { t: Telemetry -> t.energyRecovery == 2 }
        else -> null
    }

    /** 收到新遥测后，把已经兑现的指令标成已执行 */
    private fun reconcilePending(t: Telemetry, now: Long) {
        if (pending.isEmpty()) return
        val it = pending.iterator()
        while (it.hasNext()) {
            val p = it.next()
            if (p.expect(t)) {
                it.remove()
                settle(p.id, ReceiptStatus.OK, now - p.at, "车辆已确认")
            }
        }
    }

    /** 等不到确认的指令标失败，不留「下发中」挂着 */
    private fun expirePending(now: Long) {
        if (pending.isEmpty()) return
        val it = pending.iterator()
        while (it.hasNext()) {
            val p = it.next()
            if (now - p.at > ACK_TIMEOUT_MS) {
                it.remove()
                settle(p.id, ReceiptStatus.FAIL, now - p.at, "未收到车辆确认")
            }
        }
    }

    private fun settle(id: Long, status: ReceiptStatus, cost: Long, note: String) {
        _state.update { st ->
            st.copy(
                receipts = st.receipts.map {
                    if (it.id == id) it.copy(status = status, costMs = cost, note = note) else it
                }
            )
        }
    }

    /** 仅演示模式使用：没有真车时让界面看起来有反应 */
    private fun applyEffect(cmd: ControlCommand) {
        _state.update { st ->
            val t = st.telemetry
            val next = when (cmd) {
                ControlCommand.LOCK -> t.copy(parkingStatus = 0)
                ControlCommand.UNLOCK -> t.copy(parkingStatus = 1)
                ControlCommand.POWER_ON -> t.copy(onOffStatus = 11)
                ControlCommand.POWER_OFF -> t.copy(onOffStatus = 0, speedKmh = 0.0, motorW = 0)
                ControlCommand.GEAR_1 -> t.copy(gear = 1)
                ControlCommand.GEAR_2 -> t.copy(gear = 2)
                ControlCommand.GEAR_3 -> t.copy(gear = 3)
                ControlCommand.GEAR_4 -> t.copy(gear = 4)
                ControlCommand.GEAR_5 -> t.copy(gear = 5)
                ControlCommand.GEAR_6 -> t.copy(gear = 6)
                ControlCommand.CRUISE_ON -> t.copy(cruiseOn = true)
                ControlCommand.CRUISE_OFF -> t.copy(cruiseOn = false)
                ControlCommand.RECOVERY_1 -> t.copy(energyRecovery = 0)
                ControlCommand.RECOVERY_2 -> t.copy(energyRecovery = 1)
                ControlCommand.RECOVERY_3 -> t.copy(energyRecovery = 2)
                else -> t
            }
            st.copy(telemetry = next)
        }
        notice(
            when (cmd) {
                ControlCommand.UPDATE -> "已请求刷新车况"
                ControlCommand.DISCONNECT -> "已下发断开指令"
                else -> "${cmd.label} · 已下发（演示）"
            }
        )
    }

    /** 能量回收只有三档（上游 README：SCOOTER_ENERGY_RECOVERY_1 ~ 3） */
    fun setRecovery(level: Int) {
        val cmd = when (level) {
            0 -> ControlCommand.RECOVERY_1
            1 -> ControlCommand.RECOVERY_2
            else -> ControlCommand.RECOVERY_3
        }
        control(cmd)
    }

    fun setGear(n: Int) {
        val cmd = when (n) {
            1 -> ControlCommand.GEAR_1
            2 -> ControlCommand.GEAR_2
            3 -> ControlCommand.GEAR_3
            4 -> ControlCommand.GEAR_4
            5 -> ControlCommand.GEAR_5
            else -> ControlCommand.GEAR_6
        }
        control(cmd)
    }

    fun setTcs(on: Boolean) {
        _state.update { it.copy(telemetry = it.telemetry.copy(tcsOn = on)) }
        notice(if (on) "TCS 防侧滑已开启" else "TCS 防侧滑已关闭")
    }

    fun setHdc(on: Boolean) {
        _state.update { it.copy(telemetry = it.telemetry.copy(hdcOn = on)) }
        notice(if (on) "HDC 陡坡缓降已开启" else "HDC 陡坡缓降已关闭")
    }

    fun requestRefresh() {
        val ok = bridge.requestUpdate()
        if (!ok) notice("刷新请求发送失败")
        else notice("已请求车辆刷新")
    }

    // ---------------- 车检 ----------------

    fun runDiagnostics() {
        if (_state.value.diagRunning) return
        _state.update { it.copy(diagRunning = true, diagResult = emptyList()) }
        scope.launch {
            val items = if (_state.value.live) realDiagnostics() else demoDiagnostics()
            val bad = items.count { !it.ok }
            _state.update {
                it.copy(
                    diagRunning = false,
                    notice = if (_state.value.live) {
                        "自检完成 · ${items.size - bad}/${items.size} 项通过"
                    } else {
                        "演示车检完成 · 8 项均为演示数据，未连接车辆"
                    }
                )
            }
            pushLog(LogEvent(now(), LogLevel.CONTROL, "DIAG done ${items.size - bad}/${items.size}", "本地"))
        }
    }

    /** 真源在线时只检真的能检的东西，不演 8 项假车况 */
    private suspend fun realDiagnostics(): List<DiagItem> {
        val acc = mutableListOf<DiagItem>()
        suspend fun add(name: String, ok: Boolean) {
            delay(170)
            acc += DiagItem(name, ok)
            _state.update { it.copy(diagResult = acc.toList()) }
        }
        add("蓝牙权限", ble.hasPermission())
        add("系统蓝牙", ble.enabled)
        add("车辆 BLE 连接", _state.value.bleBound)
        add("外部通道", bridge.available)
        add("定位权限", hasPerm(Manifest.permission.ACCESS_FINE_LOCATION) ||
            hasPerm(Manifest.permission.ACCESS_COARSE_LOCATION))
        add("麦克风权限", hasPerm(Manifest.permission.RECORD_AUDIO))
        return acc
    }

    /** 演示模式下的假车检，故意留一项异常方便看告警样式 */
    private suspend fun demoDiagnostics(): List<DiagItem> {
        val items = listOf("电池", "电机", "控制器", "BMS", "胎压", "制动", "灯光", "传感器")
        val acc = mutableListOf<DiagItem>()
        items.forEachIndexed { idx, name ->
            delay(190)
            acc += DiagItem(name, ok = idx != 4)
            _state.update { it.copy(diagResult = acc.toList()) }
        }
        return acc
    }

    private fun hasPerm(name: String): Boolean =
        ContextCompat.checkSelfPermission(app, name) == PackageManager.PERMISSION_GRANTED

    // ---------------- 传图 ----------------

    fun recordPush(stat: PushStat) {
        _state.update { it.copy(lastPush = stat) }
    }

    // ---------------- 推图（HUD 投屏） ----------------

    /**
     * 开/关推图。
     *
     * 开启后 [pusher] 会按目标帧率渲染并把 JPEG 写进 cacheDir/hud/frame.jpg，
     * 官方 App 进程里的外部数据模块通过 FrameProvider 的 fd 读走 —— 这是投屏的完整链路。
     * 模块没装也不会报错，只是没人来读；所以这里不强制要求外部通道在线。
     */
    fun setPush(on: Boolean, fps: Int = _state.value.pushFps) {
        val f = fps.coerceIn(1, 30)
        prefs.pushOn = on
        prefs.pushFps = f
        pusher.targetFps = f
        if (on) {
            pusher.enabled = true
            pusher.start(scope)
            _state.update { it.copy(pushEnabled = true, pushFps = f) }
            pushLog(
                LogEvent(
                    now(), LogLevel.CONTROL,
                    "推图已开启 · ${f}fps · 写 cache/hud/frame.jpg", "本机"
                )
            )
        } else {
            pusher.enabled = false
            pusher.stop()
            _state.update { it.copy(pushEnabled = false, pushFps = f) }
            pushLog(LogEvent(now(), LogLevel.CONTROL, "推图已关闭", "本机"))
        }
    }

    /** 只调帧率，不动开关 */
    fun setPushFps(fps: Int) {
        val f = fps.coerceIn(1, 30)
        prefs.pushFps = f
        pusher.targetFps = f
        _state.update { it.copy(pushFps = f) }
    }

    /** 手动合成一帧并落盘，返回统计。HUD 页那个按钮走这里，不再是只压缩不发。 */
    fun pushOnce(): PushStat? {
        val s = _state.value
        val start = System.currentTimeMillis()
        val bmp = try {
            HudRenderer.render(resolveTheme(s.themeId, s.customThemes), s, null, s.basemap)
        } catch (e: Throwable) {
            notice("合成失败：${e.message}")
            return null
        }
        val out = java.io.ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        val bytes = out.toByteArray()
        com.yadea.kit.core.push.FrameStore.publish(app, bmp, 85)
        val cost = System.currentTimeMillis() - start
        val stat = PushStat(bytes.size, cost, bmp.width, bmp.height, s.pushFps)
        _state.update { it.copy(lastPush = stat) }
        return stat
    }

    // ---------------- 设置 ----------------

    fun setTheme(id: String) {
        prefs.themeId = id
        _state.update { it.copy(themeId = id) }
    }

    // ---- 我的主题 ----

    /** 当前生效的主题令牌（内置或自定义都走这里） */
    fun tokens(): com.yadea.kit.core.design.ThemeTokens {
        val s = _state.value
        return resolveTheme(s.themeId, s.customThemes)
    }

    /**
     * 保存一套自定义主题并立即应用。
     *
     * id 为空就新建（撞名不撞 id，同名可以共存 —— 用户改两次想都留着是合理的），
     * 传了 id 就覆盖那一条。
     */
    fun saveTheme(o: ThemeOverride): String {
        val s = _state.value
        val list = s.customThemes.toMutableList()
        val idx = list.indexOfFirst { it.id == o.id }
        if (idx >= 0) list[idx] = o else list.add(o)
        prefs.themeOverridesJson = ThemeOverride.toJsonArray(list)
        prefs.themeId = o.id
        _state.update { it.copy(customThemes = list, themeId = o.id) }
        notice("已保存并应用「${o.name}」")
        return o.id
    }

    fun deleteTheme(id: String) {
        val s = _state.value
        val target = s.customThemes.firstOrNull { it.id == id } ?: return
        val list = s.customThemes.filterNot { it.id == id }
        prefs.themeOverridesJson = ThemeOverride.toJsonArray(list)
        ThemePack.deleteBackground(target.bgImage)
        // 删的正好在用，退回基底，别把界面留在不存在的主题上
        val fallback = if (s.themeId == id) target.baseId else s.themeId
        prefs.themeId = fallback
        _state.update { it.copy(customThemes = list, themeId = fallback) }
        notice("已删除「${target.name}」")
    }

    fun renameTheme(id: String, name: String) {
        val s = _state.value
        val list = s.customThemes.map { if (it.id == id) it.copy(name = name) else it }
        prefs.themeOverridesJson = ThemeOverride.toJsonArray(list)
        _state.update { it.copy(customThemes = list) }
    }

    fun exportTheme(id: String): java.io.File? {
        val o = _state.value.customThemes.firstOrNull { it.id == id }
        if (o == null) {
            notice("只有「我的主题」能导出，内置主题请先另存一份")
            return null
        }
        return try {
            ThemePack.export(app, o).also { notice("已导出 ${it.name}") }
        } catch (e: Throwable) {
            notice("导出失败：${e.message}")
            null
        }
    }

    fun importTheme(uri: android.net.Uri) {
        scope.launch {
            try {
                val o = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    ThemePack.import(app, uri)
                }
                saveTheme(o)
            } catch (e: Throwable) {
                notice("导入失败：${e.message}")
            }
        }
    }

    /** 选一张图 / 一段视频当 HUD 背景（视频取首帧） */
    fun importBackground(uri: android.net.Uri, isVideo: Boolean) {
        scope.launch {
            val path = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ThemePack.importBackground(app, uri, isVideo)
            }
            if (path == null) {
                notice("这张图读不出来，换一张试试")
                return@launch
            }
            val old = _state.value.hud.bgImage
            if (old != null && old != path) ThemePack.deleteBackground(old)
            updateHud { it.copy(background = "image", bgImage = path) }
            notice(if (isVideo) "已取视频首帧作背景" else "背景已更新")
        }
    }

    fun clearBackgroundImage() {
        val old = _state.value.hud.bgImage
        ThemePack.deleteBackground(old)
        updateHud { it.copy(background = "city", bgImage = null) }
    }

    fun setModel(id: String) {
        prefs.modelId = id
        _state.update { it.copy(modelId = id) }
        notice("车型已切换")
    }

    fun setResolution(r: String) {
        _state.update { it.copy(resolution = r) }
        notice("车机分辨率：$r")
    }

    fun updateHud(block: (HudSettings) -> HudSettings) {
        val next = block(_state.value.hud)
        prefs.saveHud(next)
        _state.update { it.copy(hud = next) }
    }

    fun setChannelMode(mode: String) {
        prefs.channelMode = mode
        _state.update {
            it.copy(
                channelMode = mode,
                channel = when (mode) {
                    "ble" -> Channel.BLE
                    "cloud" -> Channel.CLOUD
                    else -> if (it.bleBound) Channel.BLE else Channel.LIVE
                }
            )
        }
        notice(
            when (mode) {
                "ble" -> "仅蓝牙：离开车就断数据"
                "cloud" -> "仅云端：延迟 1–3 s，会顶掉官方 App"
                else -> "蓝牙 + 云端兜底"
            }
        )
    }

    fun connectBle() {
        if (!ble.supported) {
            notice("本机不支持 BLE")
            return
        }
        if (!ble.enabled) {
            notice("请先打开系统蓝牙")
            return
        }
        if (!ble.hasPermission()) {
            notice("请先授予蓝牙权限")
            return
        }
        ble.scan()
        notice("正在扫描附近车辆…")
    }

    fun disconnectBle() {
        ble.disconnect()
    }

    fun hasBlePermission(): Boolean = ble.hasPermission()

    // ---------------- 账号与会话 ----------------

    /**
     * 向外部数据模块要一次 token / 账号 / 车辆。
     *
     * 这里没有密码登录 —— 雅迪是单会话，任何新登录都会把你手机上的雅迪智行顶下线。
     * 登录态只能从官方 App 借：打开雅迪智行并确认已登录，
     * 模块从它的请求头里读 token，我们再拿 token 调云端。
     */
    fun requestToken() {
        bridge.requestAuth()
        notice("正在从雅迪智行读取登录态…")
    }

    /**
     * 密码登录（兜底路径）。
     *
     * 雅迪是单会话：这里一旦登录成功，手机上的雅迪智行会被顶下线。
     * 正常路径是 [requestToken] 借登录态，这个只在借不到时才该用。
     */
    fun login(phone: String, secret: String, mode: LoginMode) {
        if (_state.value.authBusy) return
        _state.update { it.copy(authBusy = true, authError = null) }
        scope.launch {
            try {
                val acc = auth.login(phone, secret, mode)
                val vs = auth.vehicles
                val active = auth.activeDeviceId ?: vs.firstOrNull()?.deviceId
                val v = vs.firstOrNull { it.deviceId == active }
                _state.update {
                    it.copy(
                        session = acc,
                        tokenReady = true,
                        vehicles = vs,
                        activeDeviceId = active,
                        vehiclesSyncedAt = System.currentTimeMillis(),
                        authBusy = false,
                        authError = null,
                        telemetry = seedTelemetry(it.telemetry, v),
                        modelId = v?.modelId ?: it.modelId,
                        resolution = v?.resolutionHint?.takeIf { r -> r in Seed.resolutions }
                            ?: it.resolution
                    )
                }
                pushLog(LogEvent(now(), LogLevel.AUTH, "login ok · ${vs.size} vehicles", acc.channel))
                notice(
                    if (vs.isEmpty()) "已登录，但这个账号名下还没有绑定车辆"
                    else "已登录 · ${acc.maskedPhone} · ${vs.size} 台车"
                )
            } catch (e: AuthException) {
                _state.update { it.copy(authBusy = false, authError = e.message ?: "登录失败") }
            } catch (e: Throwable) {
                _state.update {
                    it.copy(authBusy = false, authError = "网络异常：${e.message ?: "请稍后重试"}")
                }
            }
        }
    }

    fun clearAuthError() = _state.update { it.copy(authError = null) }

    fun logout() {
        auth.logout()
        _state.update {
            it.copy(
                session = null,
                vehicles = emptyList(),
                activeDeviceId = null,
                authBusy = false,
                authError = null,
                vehiclesRefreshing = false,
                vehiclesSyncedAt = 0L,
                telemetry = Telemetry()
            )
        }
        pushLog(LogEvent(now(), LogLevel.AUTH, "logout", "本地"))
    }

    fun refreshVehicles() {
        val st = _state.value
        if (!auth.hasCloudToken) {
            notice("还没有登录态 · 请先登录，或在雅迪智行里登录后由模块抓取")
            return
        }
        if (st.vehiclesRefreshing) return
        _state.update { it.copy(vehiclesRefreshing = true) }

        scope.launch {
            try {
                val vs = auth.refresh()
                val active = auth.activeDeviceId ?: vs.firstOrNull()?.deviceId
                val v = vs.firstOrNull { it.deviceId == active }
                _state.update {
                    it.copy(
                        vehicles = vs,
                        activeDeviceId = active,
                        vehiclesRefreshing = false,
                        vehiclesSyncedAt = System.currentTimeMillis(),
                        telemetry = seedTelemetry(it.telemetry, v),
                        modelId = v?.modelId ?: it.modelId
                    )
                }
                notice("已同步账号车辆 · ${vs.size} 台")
                // 换过账号/换过车，行程必须跟着换，否则会显示上一台车的记录
                loadRides()
            } catch (e: AuthException) {
                _state.update { it.copy(vehiclesRefreshing = false) }
                notice(e.message ?: "同步失败")
            } catch (e: Throwable) {
                _state.update { it.copy(vehiclesRefreshing = false) }
                notice("同步失败：${e.message ?: "网络异常"}")
            }
        }
    }

    fun selectVehicle(deviceId: String) {
        val v = _state.value.vehicles.firstOrNull { it.deviceId == deviceId } ?: return
        auth.select(deviceId)
        _state.update {
            it.copy(
                activeDeviceId = deviceId,
                telemetry = seedTelemetry(it.telemetry, v),
                modelId = v.modelId,
                resolution = Seed.resolutions.firstOrNull { r -> r == v.resolutionHint } ?: it.resolution,
                // 先清空上一台车的记录，避免切换瞬间显示错车的行程
                rideDays = emptyList(),
                trips = emptyList(),
                week = emptyList(),
                lastRide = null,
                lastParking = null,
                ridesError = null
            )
        }
        pushLog(LogEvent(now(), LogLevel.AUTH, "switch · ${v.displayName}", "账号"))
        notice("已切换到 ${v.displayName}")
        loadRides()
    }

    /** 只清本机缓存，账号里的绑定关系不动，下次同步会回来 */
    fun dropLocalVehicle(deviceId: String) {
        val left = _state.value.vehicles.filterNot { it.deviceId == deviceId }
        auth.replaceVehicles(left)
        val active = left.firstOrNull()?.deviceId
        val v = left.firstOrNull { it.deviceId == active }
        _state.update {
            it.copy(
                vehicles = left,
                activeDeviceId = active,
                telemetry = seedTelemetry(it.telemetry, v)
            )
        }
        notice("已从本机移除 · 账号绑定未解除")
    }

    // ---------------- 工具 ----------------

    fun notice(msg: String) = _state.update { it.copy(notice = msg) }

    fun clearNotice() = _state.update { it.copy(notice = null) }

    private fun pushLog(e: LogEvent) {
        _state.update { st -> st.copy(logs = (listOf(e) + st.logs).take(80)) }
    }

    private fun now(): String =
        SimpleDateFormat("HH:mm:ss.S", Locale.CHINA).format(Date())

    private fun hhmm(): String =
        SimpleDateFormat("HH:mm", Locale.CHINA).format(Date())

    /** 供 UI 判断电量条颜色，避免在 Composable 里算业务 */
    fun socLevel(soc: Int): Int = when {
        soc <= 15 -> 2
        soc <= 30 -> 1
        else -> 0
    }

    fun avgSpeedToday(): Double {
        val s = _state.value
        return if (s.telemetry.todayMinutes <= 0) 0.0
        else s.telemetry.todayKm / (s.telemetry.todayMinutes / 60.0)
    }

    /** 真源在线且在跑时按 功率/车速 估算；否则给演示值 */
    fun energyPerKm(): Double {
        val s = _state.value
        val t = s.telemetry
        if (s.live && t.speedKmh > 1.0 && t.motorW > 0) return t.motorW / t.speedKmh
        return if (t.todayKm <= 0) 0.0 else 28.4
    }

    fun absDiff(a: Double, b: Double): Double = abs(a - b)
}
