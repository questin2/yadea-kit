package com.yadea.kit.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.yadea.kit.core.design.ThemeOverride
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 主题包 `.yadea-theme` 的读写。
 *
 * 格式刻意做成 zip：一个 theme.json + 可选的 bg.jpg。
 *   1. 背景图是几 MB 的二进制，塞进 JSON 要么 base64 膨胀 33%，要么得单独传
 *   2. 用 zip 之后「双击改名成 .zip 就能看内容」，分享给别人不用装工具也能验
 *
 * 兼容策略：读的时候只看 theme.json 里的字段，bg 从包里找任意一张图，
 * 所以以后加视频、多图也不会把老版本读崩。
 */
object ThemePack {

    const val EXT = ".yadea-theme"
    private const val MANIFEST = "theme.json"
    private const val BG_ENTRY = "bg.jpg"
    private const val VERSION = 1

    /** 背景图统一存这里，和 App 的备份/缓存分开放 */
    private fun bgDir(ctx: Context): File =
        File(ctx.filesDir, "themes").apply { mkdirs() }

    fun export(ctx: Context, o: ThemeOverride): File {
        val dir = File(ctx.cacheDir, "themepack").apply { mkdirs() }
        val safe = o.name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "theme" }
        val out = File(dir, safe + EXT)

        val json = o.toJson().apply {
            put("packVersion", VERSION)
            put("exportedAt", System.currentTimeMillis())
        }

        ZipOutputStream(FileOutputStream(out)).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(json.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            val bg = o.bgImage?.let { File(it) }
            if (bg != null && bg.isFile) {
                zip.putNextEntry(ZipEntry(BG_ENTRY))
                bg.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return out
    }

    /**
     * 从 SAF 选中的文件导入。
     * 背景图会被解到 filesDir/themes 下并改写 bgImage 指向本地路径 ——
     * 原 URI 是临时授权，重启后就读不到了，不能在主题里存 URI。
     */
    fun import(ctx: Context, uri: Uri): ThemeOverride {
        var json: JSONObject? = null
        var bgTmp: File? = null

        ctx.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                var entry: ZipEntry? = zip.nextEntry
                while (entry != null) {
                    when {
                        entry.name.equals(MANIFEST, true) -> {
                            val text = zip.readBytes().toString(Charsets.UTF_8)
                            json = JSONObject(text)
                        }
                        entry.name.endsWith(".jpg", true) || entry.name.endsWith(".png", true) ->
                            if (bgTmp == null) {
                                val f = File(ctx.cacheDir, "import_bg_${System.currentTimeMillis()}")
                                FileOutputStream(f).use { zip.copyTo(it) }
                                bgTmp = f
                            }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }

        val obj = json ?: throw IllegalArgumentException("这个文件里没有 theme.json，不是主题包")
        var theme = ThemeOverride.fromJson(obj)
        // id 撞了换个新的，不然导入同一个人两次会互相覆盖
        theme = theme.copy(id = "my_" + System.currentTimeMillis())

        if (bgTmp != null) {
            val dst = File(bgDir(ctx), "bg_${theme.id}.jpg")
            val bitmap = BitmapFactory.decodeFile(bgTmp!!.absolutePath)
            if (bitmap != null) {
                saveCover(bitmap, dst)
                theme = theme.copy(bgImage = dst.absolutePath)
            }
            bgTmp!!.delete()
        }
        return theme
    }

    /**
     * 把用户选的图片/视频存成 1280×640 的背景图。
     *
     * 视频取首帧（MediaMetadataRetriever.getFrameAtTime(0)）—— 车机画面是
     * 一张 Bitmap，播不了视频。这里不装作能播，只拿第一帧，UI 上写清楚。
     */
    fun importBackground(ctx: Context, uri: Uri, isVideo: Boolean): String? {
        val picked: Bitmap? = if (isVideo) {
            val mmr = MediaMetadataRetriever()
            try {
                ctx.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    mmr.setDataSource(pfd.fileDescriptor)
                }
                mmr.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { mmr.release() }
            }
        } else {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input)
            }
        }
        val bmp = picked ?: return null

        val dst = File(bgDir(ctx), "bg_${System.currentTimeMillis()}.jpg")
        saveCover(bmp, dst)
        return dst.absolutePath
    }

    fun deleteBackground(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).takeIf { it.isFile && it.parentFile?.name == "themes" }?.delete() }
    }

    /** 等比裁切到 1280×640 再压 JPEG。背景图不需要原分辨率，太大反而拖慢每帧渲染 */
    private fun saveCover(src: Bitmap, dst: File) {
        val (w, h) = 1280 to 640
        val scaled = if (src.width * h > src.height * w) {
            // 源更宽：按高对齐，左右裁
            val nh = h
            val nw = (src.width.toFloat() * h / src.height).toInt().coerceAtLeast(w)
            Bitmap.createScaledBitmap(src, nw, nh, true)
        } else {
            val nw = w
            val nh = (src.height.toFloat() * w / src.width).toInt().coerceAtLeast(h)
            Bitmap.createScaledBitmap(src, nw, nh, true)
        }
        val x = ((scaled.width - w) / 2).coerceAtLeast(0)
        val y = ((scaled.height - h) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(scaled, x, y, w, h)
        FileOutputStream(dst).use { cropped.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        if (cropped !== scaled) scaled.recycle()
    }

    /** 从预置色生成一张纯色背景图 —— 用户想用纯色但又要跟主题走时用不上，留作兜底 */
    fun solid(ctx: Context, argb: Int): String? = try {
        val bmp = Bitmap.createBitmap(1280, 640, Bitmap.Config.ARGB_8888).apply {
            eraseColor(argb)
        }
        val dst = File(bgDir(ctx), "bg_solid_${System.currentTimeMillis()}.jpg")
        FileOutputStream(dst).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        dst.absolutePath
    } catch (_: Throwable) {
        null
    }
}
