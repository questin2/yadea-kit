package com.yadea.kit.core.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.UUID

/**
 * BLE 客户端：扫描 → 连接 → 发现服务 → 订阅通知 → 收帧 → 发帧。
 *
 * 协议指纹见 [BleProtocol]（源头上游真车抓包确证）。
 * 两套服务并存：
 *   - b360/b362  雅迪自有，App 用它做认证和控车
 *   - ffe0/ffe*  杰理透传，投图和部分老车型走这套
 * 通知特征不硬编码：b360 服务下凡带 NOTIFY 属性的全订阅，实车吐哪个就收哪个。
 */
@SuppressLint("MissingPermission")
class BleClient(
    private val ctx: Context,
    private val onLog: (String) -> Unit,
    private val onState: (connected: Boolean, name: String?, mac: String?) -> Unit,
    private val onFrame: (ByteArray) -> Unit,
    private val onRssi: (Int) -> Unit
) {
    companion object {
        val SERVICE_UUID: UUID = UUID.fromString(BleProtocol.JL_SERVICE)
        val NOTIFY_UUIDS: List<UUID> = BleProtocol.JL_NOTIFY.map { UUID.fromString(it) }
        val CCCD_UUID: UUID = UUID.fromString(BleProtocol.CCCD)

        val YADEA_SERVICE: UUID = UUID.fromString(BleProtocol.YADEA_SERVICE)
        val YADEA_WRITE: UUID = UUID.fromString(BleProtocol.YADEA_WRITE)
        val DEVICE_INFO_SERVICE: UUID = UUID.fromString("0000180a-0000-1000-8000-00805f9b34fb")
        val FIRMWARE_REVISION: UUID = UUID.fromString("00002a28-0000-1000-8000-00805f9b34fb")

        val KNOWN_SERVICES = listOf(SERVICE_UUID, YADEA_SERVICE)
    }

    private val manager = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter get() = manager?.adapter
    private var gatt: BluetoothGatt? = null
    private var scanning = false

    /** 认证/控车用的写特征（b362） */
    private var writeChar: BluetoothGattCharacteristic? = null
    /** 上游抓到的 BLE 认证密钥，没有它认证过不了 */
    private var authKey: ByteArray? = null

    val supported: Boolean get() = adapter != null
    val enabled: Boolean get() = adapter?.isEnabled == true

    /** 是否已连上并且找到了写特征（能发控车帧的前提） */
    val controllable: Boolean get() = gatt != null && writeChar != null

    /** 使用外部通道下发的认证密钥。只在内存，不落盘。 */
    fun setAuthKey(key: ByteArray?) {
        authKey = key
        onLog(if (key == null) "认证密钥未就绪" else "已装载认证密钥（${key.size}B）")
    }

    fun hasPermission(): Boolean {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return perms.all {
            ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            val name = try {
                device.name
            } catch (_: SecurityException) {
                null
            }
            val advertised = result.scanRecord?.serviceUuids?.any { it.uuid in KNOWN_SERVICES } == true
            onRssi(result.rssi)
            if (advertised || !name.isNullOrBlank()) {
                onLog("发现 ${name ?: "未知设备"} ${device.address} RSSI=${result.rssi}")
                if (advertised || name?.contains("YADEA", true) == true ||
                    name?.contains("G5", true) == true
                ) {
                    stopScan()
                    connect(device, name)
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            onLog("扫描失败 errorCode=$errorCode")
        }
    }

    fun scan(timeoutMs: Long = 12_000L): Boolean {
        if (!supported) {
            onLog("本机没有蓝牙适配器")
            return false
        }
        if (!enabled) {
            onLog("蓝牙未开启，请先打开蓝牙")
            return false
        }
        if (!hasPermission()) {
            onLog("缺少蓝牙权限，先授权再扫描")
            return false
        }
        val scanner = adapter?.bluetoothLeScanner ?: run {
            onLog("BLE 扫描器不可用")
            return false
        }
        return try {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner.startScan(null, settings, scanCallback)
            scanning = true
            onLog("开始扫描（12 s）…")
            // 简单超时，避免一直扫耗电；调用方不需要再管
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (scanning) {
                    stopScan()
                    onLog("扫描超时，未发现目标车辆")
                }
            }, timeoutMs)
            true
        } catch (t: Throwable) {
            onLog("扫描异常: ${t.javaClass.simpleName} ${t.message}")
            false
        }
    }

    private fun stopScan() {
        if (!scanning) return
        try {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Throwable) {
        }
        scanning = false
    }

    private fun connect(device: BluetoothDevice, name: String?) {
        onLog("连接 ${device.address} …")
        try {
            close()
            gatt = device.connectGatt(ctx, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            onState(false, name, device.address)
        } catch (t: Throwable) {
            onLog("连接异常: ${t.message}")
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                onLog("已连接 status=$status，发现服务中…")
                onState(true, g.device.name, g.device.address)
                try {
                    g.discoverServices()
                } catch (t: Throwable) {
                    onLog("discoverServices 失败: ${t.message}")
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                onLog("连接断开 status=$status")
                onState(false, null, null)
                close()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            onLog("服务发现完成 status=$status，共 ${g.services.size} 个服务")
            // 全量 dump：实车联调只能靠这份日志，字段名和 UUID 都不再靠猜
            g.services.forEach { s ->
                onLog("service ${s.uuid}")
                s.characteristics.forEach { c ->
                    onLog("    char ${c.uuid} ${props(c.properties)}")
                }
            }

            var enabled = 0

            // 1) 雅迪自有服务：自动订阅该服务下所有 NOTIFY/INDICATE 特征。
            //    上游只确证了写特征 b362，通知特征没抓到，所以不硬编码。
            val yadea = g.getService(YADEA_SERVICE)
            if (yadea == null) {
                onLog("未找到雅迪服务 $YADEA_SERVICE，走杰理透传")
            } else {
                yadea.characteristics.forEach { c ->
                    if (c.properties and
                        (BluetoothGattCharacteristic.PROPERTY_NOTIFY or
                            BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                    ) {
                        if (subscribe(g, c)) enabled++
                    }
                }
                // 2) 写特征：控车和认证都往这里写
                writeChar = yadea.getCharacteristic(YADEA_WRITE)
                if (writeChar == null) {
                    onLog("雅迪服务下没有写特征 $YADEA_WRITE")
                } else {
                    onLog("写特征就绪 ${writeChar?.uuid}")
                }
            }

            // 3) 杰理透传（投图通道）
            for (uuid in NOTIFY_UUIDS) {
                val ch = g.services.firstNotNullOfOrNull { it.getCharacteristic(uuid) } ?: continue
                if (subscribe(g, ch)) enabled++
            }

            if (enabled == 0) onLog("未找到可订阅特征，协议可能与文档不一致")
            try {
                g.requestMtu(517)
            } catch (t: Throwable) {
                onLog("requestMtu 失败: ${t.message}")
            }
        }

        /** 订阅单个特征，成功返回 true */
        private fun subscribe(g: BluetoothGatt, ch: BluetoothGattCharacteristic): Boolean = try {
            g.setCharacteristicNotification(ch, true)
            val d = ch.getDescriptor(CCCD_UUID)
            if (d != null) {
                d.value = if (ch.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0)
                    BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                else BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                g.writeDescriptor(d)
            }
            onLog("  订阅通知 ${ch.uuid}")
            true
        } catch (t: Throwable) {
            onLog("  订阅 ${ch.uuid} 失败: ${t.message}")
            false
        }

        private fun props(p: Int): String = buildString {
            if (p and BluetoothGattCharacteristic.PROPERTY_READ != 0) append("R")
            if (p and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) append("W")
            if (p and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) append("Wn")
            if (p and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) append("N")
            if (p and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) append("I")
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            onLog("MTU 协商结果: $mtu")
        }

        @Deprecated("Android 13 起改用带 value 的重载")
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            handleFrame(characteristic, characteristic.value ?: return)
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleFrame(characteristic, value)
        }

        /** 收到帧：先分类并打在日志里，再交给上层。分类是纯本地判断，不阻塞。 */
        private fun handleFrame(ch: BluetoothGattCharacteristic, value: ByteArray) {
            if (value.isEmpty()) return
            val type = BleProtocol.classify(value)
            val head = value.take(16).joinToString(" ") { b -> "%02X".format(b) }
            onLog("${type.label} ${ch.uuid.toString().take(8)} ${value.size}B: $head")
            onFrame(value)
        }
    }

    // ---------------- 发送 ----------------

    /**
     * 往 b362 写一帧。返回是否写成功（只代表协议栈接受了，不代表车执行了）。
     * Android 13+ 用带 value 的重载，老系统走 characteristic.value。
     */
    fun send(frame: ByteArray): Boolean {
        val g = gatt ?: run { onLog("未连接，无法发送"); return false }
        val c = writeChar ?: run { onLog("没有写特征，无法发送"); return false }
        return try {
            c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(c, frame, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
                    BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                c.value = frame
                @Suppress("DEPRECATION")
                g.writeCharacteristic(c)
            }
            onLog("TX ${BleProtocol.toHexSpaced(frame.take(16).toByteArray())}${if (frame.size > 16) " …" else ""}")
            ok
        } catch (t: Throwable) {
            onLog("发送异常: ${t.message}")
            false
        }
    }

    /** 走一遍认证序列。缺 key 就停在 KEY 步并明确报出来，不硬发。 */
    fun handshake(): Boolean {
        onLog("开始认证序列…")
        if (!send(BleProtocol.init())) return false
        val k = BleProtocol.keyFrom(authKey)
        if (k == null) {
            onLog("缺认证密钥，KEY 帧发不出去 —— 需要在雅迪智行里连一次车，让外部数据模块抓下来")
            return false
        }
        if (!send(k)) return false
        send(BleProtocol.query())
        send(BleProtocol.version())
        send(BleProtocol.query2())
        onLog("认证序列已发完（结果看后续通知帧）")
        return true
    }

    /** 解锁。⚠️ 帧尾未确证，见 BleProtocol 注释。 */
    fun unlock(): Boolean = send(BleProtocol.unlock())

    /** 设防/锁车。⚠️ 同上。 */
    fun arm(): Boolean = send(BleProtocol.arm())

    /** 轮询一次状态 */
    fun poll(): Boolean = send(BleProtocol.poll())

    fun disconnect() {
        try {
            gatt?.disconnect()
        } catch (_: Throwable) {
        }
        close()
    }

    private fun close() {
        try {
            gatt?.close()
        } catch (_: Throwable) {
        }
        gatt = null
        writeChar = null
    }
}
