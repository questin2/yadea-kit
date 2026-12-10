package com.yadea.kit.core.push

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 定时渲染并发布最新帧。
 *
 * 帧率由 [targetFps] 控制，走的是「按需降帧」而不是固定帧率：
 * 停靠态 2 帧/秒足够，巡航 8 帧/秒，路口 15–20 帧/秒。
 * 渲染本身有开销，所以每轮都扣掉已经花掉的时间，掉到低于目标帧率时宁可少发也不堆积。
 *
 * 外部数据模块是来拉的（见 外部通道），所以这里只管按自己的节奏写文件，
 * 不需要知道官方 App 什么时候发图。
 */
class FramePusher(
    private val ctx: Context,
    private val render: () -> Bitmap?
) {

    @Volatile
    var targetFps: Int = 2

    @Volatile
    var enabled: Boolean = false

    private var job: Job? = null

    fun start(scope: CoroutineScope) {
        grantToOfficialApp()
        if (job != null) return
        job = scope.launch(Dispatchers.Default) {
            while (isActive) {
                val t0 = System.currentTimeMillis()
                if (enabled) {
                    val bmp = render()
                    if (bmp != null) FrameStore.publish(ctx, bmp)
                }
                val interval = 1000L / targetFps.coerceIn(1, 30)
                val spent = System.currentTimeMillis() - t0
                // 至少留 8ms，避免渲染比目标帧率慢时把 CPU 占死
                delay((interval - spent).coerceAtLeast(8L))
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    /**
     * 把两个 URI 的读权限显式授权给官方 App 包名。
     * Provider 本身不设 permission，没这个授权谁都能读；
     * 有了它就只有官方 App 进程读得到。
     */
    private fun grantToOfficialApp() {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            ctx.grantUriPermission(OFFICIAL_PACKAGE, Uri.parse("content://$AUTHORITY/latest"), flags)
            ctx.grantUriPermission(OFFICIAL_PACKAGE, Uri.parse("content://$AUTHORITY/status"), flags)
        } catch (_: Throwable) {
            // 授权失败不致命，模块会取不到帧并在日志里报出来
        }
    }

    companion object {
        private const val OFFICIAL_PACKAGE = "com.yadea.smartmoto"
        private const val AUTHORITY = "com.yadea.kit.frame"
    }
}
