package com.yadea.kit.core.push

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream

/**
 * 最新一帧的落盘位置。
 *
 * 外部数据模块在官方 App 进程里，通过 ContentProvider 的 fd 读这个文件。
 * 写的时候先写临时文件再 rename，保证模块要么读到完整的上一帧、
 * 要么读到完整的新帧，不会读到写了一半的 JPEG。
 */
object FrameStore {

    @Volatile
    var lastTs: Long = 0L
        private set

    @Volatile
    var lastWidth: Int = 0
        private set

    @Volatile
    var lastHeight: Int = 0
        private set

    private fun dir(ctx: Context): File = File(ctx.cacheDir, "hud").apply { mkdirs() }

    fun file(ctx: Context): File = File(dir(ctx), "frame.jpg")

    fun publish(ctx: Context, bmp: Bitmap, quality: Int = 85): Boolean {
        val tmp = File(dir(ctx), "frame.tmp")
        val target = file(ctx)
        return try {
            FileOutputStream(tmp).use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
            // Android 上 rename 会覆盖目标；保险起见目标已存在时先删
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
            lastTs = System.currentTimeMillis()
            lastWidth = bmp.width
            lastHeight = bmp.height
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun clear(ctx: Context) {
        file(ctx).delete()
        lastTs = 0L
        lastWidth = 0
        lastHeight = 0
    }
}
