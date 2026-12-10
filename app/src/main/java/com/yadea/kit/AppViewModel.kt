package com.yadea.kit

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.yadea.kit.core.data.AppState
import com.yadea.kit.core.data.VehicleRepository
import com.yadea.kit.core.model.ControlCommand
import com.yadea.kit.core.model.HudSettings
import com.yadea.kit.core.model.PushStat
import kotlinx.coroutines.flow.StateFlow

class AppViewModel(app: Application) : AndroidViewModel(app) {

    val repo = VehicleRepository(app)
    val state: StateFlow<AppState> = repo.state

    init {
        repo.start()
    }

    override fun onCleared() {
        repo.stop()
        super.onCleared()
    }

    fun control(cmd: ControlCommand) = repo.control(cmd)
    fun setGear(n: Int) = repo.setGear(n)
    fun setRecovery(level: Int) = repo.setRecovery(level)
    fun setTcs(on: Boolean) = repo.setTcs(on)
    fun setHdc(on: Boolean) = repo.setHdc(on)
    fun runDiagnostics() = repo.runDiagnostics()
    fun requestRefresh() = repo.requestRefresh()
    fun toggleRide() = repo.toggleRide()
    fun connectBle() = repo.connectBle()
    fun disconnectBle() = repo.disconnectBle()
    fun setTheme(id: String) = repo.setTheme(id)

    // ---- 我的主题 / 主题包 / 背景 ----
    fun tokens() = repo.tokens()
    fun saveTheme(o: com.yadea.kit.core.design.ThemeOverride) = repo.saveTheme(o)
    fun deleteTheme(id: String) = repo.deleteTheme(id)
    fun renameTheme(id: String, name: String) = repo.renameTheme(id, name)
    fun exportTheme(id: String) = repo.exportTheme(id)
    fun importTheme(uri: android.net.Uri) = repo.importTheme(uri)
    fun importBackground(uri: android.net.Uri, isVideo: Boolean) =
        repo.importBackground(uri, isVideo)
    fun clearBackgroundImage() = repo.clearBackgroundImage()
    fun setModel(id: String) = repo.setModel(id)
    fun setResolution(r: String) = repo.setResolution(r)
    fun setChannelMode(mode: String) = repo.setChannelMode(mode)
    fun updateHud(block: (HudSettings) -> HudSettings) = repo.updateHud(block)
    fun recordPush(stat: PushStat) = repo.recordPush(stat)
    fun notice(msg: String) = repo.notice(msg)
    fun clearNotice() = repo.clearNotice()
    fun hasBlePermission() = repo.hasBlePermission()

    // ---- 账号：优先借官方 App 的登录态，密码登录只作兜底 ----
    fun requestToken() = repo.requestToken()
    fun login(phone: String, secret: String, mode: com.yadea.kit.core.auth.LoginMode) =
        repo.login(phone, secret, mode)
    fun logout() = repo.logout()
    fun clearAuthError() = repo.clearAuthError()
    fun refreshVehicles() = repo.refreshVehicles()
    fun selectVehicle(deviceId: String) = repo.selectVehicle(deviceId)
    fun dropLocalVehicle(deviceId: String) = repo.dropLocalVehicle(deviceId)

    // ---- 真实骑行记录 ----
    fun loadRides() = repo.loadRides()

    // ---- 高德地图 ----
    fun loadBasemap(force: Boolean = false) = repo.loadBasemap(force)
    fun setAmapKey(key: String) = repo.setAmapKey(key)
    fun amapKey(): String = repo.amapKey()
    fun verifyAmapKey(): String? = repo.verifyAmapKey()
    fun setRealMap(on: Boolean) = repo.setRealMap(on)

    // ---- 推图（HUD 投屏）----
    fun setPush(on: Boolean, fps: Int) = repo.setPush(on, fps)
    fun setPushFps(fps: Int) = repo.setPushFps(fps)
    fun pushOnce() = repo.pushOnce()

    // ---- 超速提醒 ----
    fun setSpeedAlert(on: Boolean, kmh: Int, cooldownS: Int) =
        repo.setSpeedAlert(on, kmh, cooldownS)

    // ---- 续航校正 ----
    fun setRangeFactor(f: Float) = repo.setRangeFactor(f)
}
