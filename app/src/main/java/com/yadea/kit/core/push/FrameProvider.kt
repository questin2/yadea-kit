package com.yadea.kit.core.push

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.FileNotFoundException

/**
 * 把最新一帧暴露给外部数据模块。
 *
 * 两个 URI：
 *   content://com.yadea.kit.frame/status   一行：时间戳 + 尺寸。模块用它判断有没有帧
 *   content://com.yadea.kit.frame/latest   JPEG 文件。模块用 openFileDescriptor 读
 *
 * 权限：Provider 不设 readPermission，靠主 App 启动时 grantUriPermission 显式授权
 * 官方 App 的包名。别的 App 拿不到 URI 授权，读不了这一帧 —— 里面有车况和位置。
 *
 * authority 写死 com.yadea.kit.frame 而不是跟着 applicationId 走，
 * 因为 debug 版包名带 .debug 后缀，而 外部数据模块那边的 URI 是硬编码的。
 */
class FrameProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val ctx = context ?: throw FileNotFoundException("no context")
        if (uri.lastPathSegment != "latest") throw FileNotFoundException(uri.toString())
        val f = FrameStore.file(ctx)
        if (!f.exists()) throw FileNotFoundException("还没有推送过帧")
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        if (uri.lastPathSegment != "status") return null
        val m = MatrixCursor(arrayOf("ts", "w", "h"))
        m.addRow(arrayOf(FrameStore.lastTs, FrameStore.lastWidth, FrameStore.lastHeight))
        return m
    }

    override fun getType(uri: Uri): String? = when (uri.lastPathSegment) {
        "latest" -> "image/jpeg"
        "status" -> "vnd.android.cursor.item/vnd.yadea.kit.status"
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
