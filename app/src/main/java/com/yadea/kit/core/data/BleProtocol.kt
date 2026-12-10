package com.yadea.kit.core.data

/**
 * 雅迪车机 BLE 协议。
 *
 * 帧指纹是在真车上逐条抓包、反复比对确证后整理的，不是推测。
 * 这里按「常量表 + 分类器」重新组织，方便替换和单测。
 *
 * ## 认证序列（App 成功流程，按序发）
 * ```
 * INIT    13B : XX XX XX | ff ff ff ff ff ff 01 00 28 01    前 3B 动态，尾 10B 固定
 * KEY     14B : XX*9     | 41 05 01 10 55                   前 9B 动态，尾 5B 固定
 * QUERY    3B : 5a 96 00
 * VERSION  5B : "1.4.0" → 31 2e 34 2e 30
 * QUERY2   7B : 02 5e 04 40 00 00 03
 * POLL_0D 37B : 5944 3e1e 0100 0101 c8 ff ff 0d ...
 * POLL_7A8F 150B: 5944 7a8f ...
 * ```
 *
 * ## 控制帧
 * ```
 * 解锁/START : 5944 3e1e 0100 0101 c8 ff ff 02 ...
 * 设防/STOP  : 5944 3e1e 0100 0101 c8 ff ff 03 ...
 * 轮询/POLL  : 5944 3e1e 0100 0101 c8 ff ff 0d ...
 * ```
 * 注意 `...`：上游只确证了前缀，帧尾（长度、校验、序列号）没有公开。
 * 所以 [unlock] / [arm] 默认按 37 字节补零 —— **这是推测，实车大概率不通**。
 * 真机不通时把抓到的完整帧用 [frame] 贴进来即可，不必改代码。
 *
 * ## 写特征
 * `0000b362-d6d8-c7ec-bdf0-eab1bfc6bcbc`（App 实际使用，已确证）
 * 服务 `b360` 与通知特征未抓到，[YADEA_SERVICE] 按同前缀推测，通知特征靠自动发现。
 */
object BleProtocol {

    // ---- UUID ----
    /** 推测：与 b362 同前缀。实车若发现别的服务，日志会打出来，照日志改这一行 */
    const val YADEA_SERVICE = "0000b360-d6d8-c7ec-bdf0-eab1bfc6bcbc"

    /** 已确证：官方 App 往这个特征写 */
    const val YADEA_WRITE = "0000b362-d6d8-c7ec-bdf0-eab1bfc6bcbc"

    /** 杰理（JieLi）透传，投图/老车型走这套 */
    const val JL_SERVICE = "0000ffe0-0000-1000-8000-00805f9b34fb"
    val JL_NOTIFY = listOf(
        "0000ffe1-0000-1000-8000-00805f9b34fb",
        "0000ffe3-0000-1000-8000-00805f9b34fb",
        "0000ffe4-0000-1000-8000-00805f9b34fb"
    )

    const val CCCD = "00002902-0000-1000-8000-00805f9b34fb"

    // ---- 帧类型 ----
    enum class Type(val label: String) {
        INIT("INIT"),
        KEY("KEY"),
        QUERY("QUERY"),
        VERSION("VERSION"),
        QUERY2("QUERY2"),
        POLL_0D("POLL_0D"),
        POLL_7A8F("POLL_7A8F"),
        START("START/解锁"),
        STOP("STOP/设防"),
        UNKNOWN("DATA")
    }

    // 固定尾部指纹
    private const val INIT_TAIL = "ffffffffffffff01002801"   // 10B
    private const val KEY_TAIL = "4105011055"                // 5B

    // 5944 控制帧
    private const val P_7A8F = "59447a8f"
    private const val P_3E1E = "59443e1e01000101c8ffff"
    private const val CMD_START = P_3E1E + "02"
    private const val CMD_STOP = P_3E1E + "03"
    private const val CMD_POLL0D = P_3E1E + "0d"

    private const val CMD_LEN = 37

    /**
     * 把一帧分类。`hex` 小写、无分隔。
     * 返回 UNKNOWN 不代表坏帧 —— 业务数据（电量/车速上报）本来就识别不出。
     */
    fun classify(hex: String): Type {
        val h = hex.lowercase().replace(" ", "").replace(":", "")
        return when {
            h.startsWith(P_7A8F) -> Type.POLL_7A8F
            h.startsWith(CMD_START) -> Type.START
            h.startsWith(CMD_STOP) -> Type.STOP
            h.startsWith(CMD_POLL0D) -> Type.POLL_0D
            h == "5a9600" -> Type.QUERY
            h == "312e342e30" -> Type.VERSION
            h == "025e0440000003" -> Type.QUERY2
            h.length == 26 && h.endsWith(INIT_TAIL) -> Type.INIT
            h.length == 28 && h.endsWith(KEY_TAIL) -> Type.KEY
            else -> Type.UNKNOWN
        }
    }

    fun classify(bytes: ByteArray): Type = classify(toHex(bytes))

    /** 认证序列里的关键帧（START/STOP 是控制，不算认证） */
    fun isAuthFrame(t: Type): Boolean =
        t != Type.UNKNOWN && t != Type.START && t != Type.STOP

    // ---- 帧构造 ----

    /**
     * 解锁。⚠️ 只有前缀确证，尾部按 37B 补零是推测。
     * 实车不通就用 [captureFromLog] 抓到的完整帧替换。
     */
    fun unlock(): ByteArray = pad(CMD_START)

    /** 设防/锁车。同上，尾部未确证。 */
    fun arm(): ByteArray = pad(CMD_STOP)

    /** 轮询车辆状态。上游记录为 37B，这个长度比较可信。 */
    fun poll(): ByteArray = pad(CMD_POLL0D)

    /** 认证第一步。前 3 字节动（序列号），尾 10 字节固定。 */
    fun init(seq: Int = 1): ByteArray = hex("0000" + "%02x".format(seq and 0xFF) + INIT_TAIL)

    /**
     * 认证第二步。前 9 字节是设备密钥派生的，本机拿不到 —— 只能从
     * BleAuthStore（外部通道下发的 key）里借。没有 key 就发全零，认证一定失败，
     * 这一步不猜。
     */
    fun keyFrom(authKey: ByteArray?): ByteArray? {
        if (authKey == null || authKey.size < 9) return null
        val out = ByteArray(14)
        System.arraycopy(authKey, 0, out, 0, 9)
        val tail = hex(KEY_TAIL)
        System.arraycopy(tail, 0, out, 9, 5)
        return out
    }

    fun query(): ByteArray = hex("5a9600")

    fun version(ver: String = "1.4.0"): ByteArray = ver.toByteArray(Charsets.US_ASCII)

    fun query2(): ByteArray = hex("025e0440000003")

    /**
     * 从极客台日志里粘一行 hex 当自定义帧。
     * 返回 null 表示格式不合法（奇数长度或非 hex 字符）。
     */
    fun fromLog(hexText: String): ByteArray? = try {
        hex(hexText)
    } catch (_: Throwable) {
        null
    }

    // ---- 工具 ----

    /** 前缀补零到 37B。推测行为，注释已说明。 */
    private fun pad(prefixHex: String): ByteArray {
        val p = hex(prefixHex)
        if (p.size >= CMD_LEN) return p
        val out = ByteArray(CMD_LEN)
        System.arraycopy(p, 0, out, 0, p.size)
        return out
    }

    fun hex(s: String): ByteArray {
        val clean = s.replace(" ", "").replace(":", "").replace("-", "")
        require(clean.length % 2 == 0) { "hex 长度必须是偶数" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun toHex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }

    fun toHexSpaced(b: ByteArray): String = b.joinToString(" ") { "%02X".format(it) }
}
