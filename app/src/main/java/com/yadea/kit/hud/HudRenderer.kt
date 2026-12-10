package com.yadea.kit.hud

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import com.yadea.kit.core.data.AppState
import com.yadea.kit.core.design.ThemeTokens
import kotlin.math.cos
import kotlin.math.sin

/**
 * 车机屏渲染引擎。输出严格 1280×640 的 Bitmap —— 和实车 TFT 分辨率一致，
 * 所以这张图压缩后的字节数就是「推一帧的真实开销」。
 *
 * 两种画面：
 *   nav  —— 导航态（地图 + 转向卡 + 车速 + ETA + 电量 + 路口放大图）
 *   dock —— 停靠态（时间 + 车况 + 停车位置 + 安防 + 快捷指令）
 *
 * 四套主题共用布局语义，只换令牌；赛车主题加斜切，机械主题换双圆表。
 */
object HudRenderer {

    const val W = 1280
    const val H = 640

    private val sans: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)

    /**
     * 数字字体。主题里的 fontId 决定用哪一族（窄体/黑体/等宽/衬线）。
     * 是 var 不是 val：每帧渲染前按当前主题换一次。多线程同时渲染最多一帧字体不对，
     * 比每帧重新 Typeface.create 的代价划算。
     */
    @Volatile
    private var num: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)

    fun render(
        t: ThemeTokens,
        s: AppState,
        wall: Bitmap? = null,
        /** 真实地图底图（高德静态图）。null 则退回自绘城市图 */
        basemap: Bitmap? = null
    ): Bitmap {
        num = com.yadea.kit.core.design.typefaceOf(t.fontId, true)
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (s.hud.mode == "dock") drawDock(c, t, s, wall) else drawNav(c, t, s, basemap)
        return bmp
    }

    // ---------------- 导航态 ----------------

    private fun drawNav(c: Canvas, t: ThemeTokens, s: AppState, basemap: Bitmap? = null) {
        if (basemap != null) {
            drawCover(c, basemap)
        } else {
            CityMap.draw(c, t, scale = 1f)
        }
        // 遮罩强度走 s.hud.dim —— 之前这里写死 52，主题工坊那个滑块拖到底也没反应
        val veilA = (s.hud.dim.coerceIn(0f, 1f) * 170f).toInt()
        if (veilA > 0) {
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint().apply {
                color = if (t.isLight) Color.argb((veilA * 0.4f).toInt(), 255, 255, 255)
                else Color.argb(veilA, 0, 0, 0)
            })
        }

        val tel = s.telemetry
        val f = s.hud.fontScale

        // ---- 转向卡 ----
        if (s.hud.showTurn) {
            panel(c, t, 24f, 20f, 352f, 92f, 18f)
            val acc = if (t.isLight) t.pri else t.pri
            roundRect(c, 36f, 36f, 44f, 44f, 13f, t.priDim.toArgb())
            strokeRoundRect(c, 36f, 36f, 44f, 44f, 13f, t.priLine.toArgb(), 1.4f)
            turnArrow(c, 58f, 58f, 17f * f, acc.toArgb())

            text(c, "200 m", 92f, 60f, 22f * f, t.text.toArgb(), bold = true)
            text(c, "右转进入 建设路", 92f, 82f, 14f * f, t.text.toArgb())
            text(c, "沿当前道路继续 1.2 km · 辅路", 92f, 100f, 10f * f, t.sub.toArgb())
        }

        // ---- 车速卡 / 双圆表 ----
        if (s.hud.showSpeed) {
        if (t.baseId.ifEmpty { t.id } == "mech") {
            panel(c, t, 24f, 132f, 352f, 250f, 18f)
            dial(c, t, 128f, 246f, 76f, tel.speedKmh.toFloat(), 60f, "km/h", t.pri.toArgb())
            dial(
                c, t, 268f, 246f, 54f, tel.soc.toFloat(), 100f, "电量 %",
                if (tel.soc > 30) t.pri.toArgb() else t.warm.toArgb()
            )
            text(c, "极速 53", 44f, 366f, 11f, t.dim.toArgb())
            text(c, if (tel.soh > 0) "SOH ${tel.soh}%" else "SOH —", 316f, 366f, 11f, t.dim.toArgb(), align = Paint.Align.RIGHT)
        } else {
            panel(c, t, 24f, 132f, 352f, 250f, 18f)
            text(c, "SPEED", 46f, 158f, 9f, t.dim.toArgb())
            text(c, tel.speedKmh.toInt().toString(), 44f, 272f, 100f * f, t.text.toArgb(), bold = true)
            text(c, "km/h", 46f, 302f, 17f * f, t.sub.toArgb())

            // 限速环
            val ringCx = 320f
            val ringCy = 186f
            val rp = paint().apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.5f
                color = t.danger.toArgb()
            }
            c.drawCircle(ringCx, ringCy, 30f, rp)
            text(c, "50", ringCx, ringCy + 6f, 17f, t.danger.toArgb(), bold = true, align = Paint.Align.CENTER)
            text(c, "限速", ringCx, ringCy + 44f, 8f, t.dim.toArgb(), align = Paint.Align.CENTER)

            // 速度刻度尺
            val barX = 44f
            val barY = 326f
            val barW = 312f
            roundRect(c, barX, barY, barW, 6f, 3f, t.card3.toArgb())
            val pct = (tel.speedKmh / 50.0).toFloat().coerceIn(0f, 1f)
            roundRect(c, barX, barY, barW * pct, 6f, 3f, t.pri.toArgb())
            for (i in 0..4) {
                val x = barX + barW * (i / 4f)
                text(
                    c, (i * 12.5f).toInt().toString(), x, barY + 26f, 9f,
                    t.dim.toArgb(),
                    align = if (i == 0) Paint.Align.LEFT else if (i == 4) Paint.Align.RIGHT else Paint.Align.CENTER
                )
            }
            // 当前速度游标
            c.drawLine(
                barX + barW * pct, barY - 8f, barX + barW * pct, barY + 14f,
                paint().apply { strokeWidth = 2f; color = t.pri.toArgb() }
            )
            text(c, "档位 ${tel.gear} · ${tel.mode}", 46f, 372f, 11f, t.sub.toArgb())
        }
        }

        // ---- ETA ----
        if (s.hud.showEta) {
            panel(c, t, 790f, 20f, 466f, 88f, 18f)
            metric(c, t, 812f, "预计到达", "08:41")
            metric(c, t, 1002f, "剩余", "8.4 km")
            metric(c, t, 1156f, "用时", "22 min")
        }

        // ---- 电量卡 ----
        if (s.hud.showBattery) {
            panel(c, t, 834f, 132f, 422f, 136f, 18f)
            text(c, "电量", 858f, 160f, 10f, t.dim.toArgb())
            text(c, "${tel.soc}", 858f, 198f, 30f * f, t.text.toArgb(), bold = true)
            text(c, "%", 858f + 34f * f, 198f, 14f, t.sub.toArgb())
            roundRect(c, 858f, 212f, 180f, 6f, 3f, t.card3.toArgb())
            roundRect(c, 858f, 212f, 180f * (tel.soc / 100f), 6f, 3f, t.pri.toArgb())

            text(c, "续航", 1088f, 160f, 10f, t.dim.toArgb())
            text(c, "${tel.rangeKm.toInt()}", 1088f, 198f, 24f * f, t.text.toArgb(), bold = true)
            text(c, "km", 1088f + 32f * f, 198f, 12f, t.sub.toArgb())
            roundRect(c, 1088f, 212f, 144f, 6f, 3f, t.card3.toArgb())
            roundRect(c, 1088f, 212f, 144f * (tel.rangeKm / 80.0).toFloat().coerceIn(0f, 1f), 6f, 3f, t.pri.copy(alpha = 0.55f).toArgb())

            text(c, "档位 ${tel.gear}  ${tel.mode}", 858f, 252f, 11f, t.sub.toArgb())
            text(c, "电机 ${tel.motorW}W", 1088f, 252f, 10f, t.dim.toArgb())
            text(c, "电压 ${fmt1(tel.voltage)}V", 1130f, 252f, 10f, t.dim.toArgb())
            text(
                c, "回收 ${recoveryLabel(tel.energyRecovery)}", 1232f, 252f, 10f, t.pri.toArgb(),
                align = Paint.Align.RIGHT
            )
        }

        // ---- 路口放大图 ----
        if (s.hud.showZoom) {
            panel(c, t, 834f, 288f, 422f, 150f, 18f)
            text(c, "路口放大图 · 200 m", 858f, 312f, 10.5f, t.dim.toArgb())
            drawJunction(c, t, 858f, 324f, 374f, 96f)
        }

        // ---- 红绿灯：云端不下发信号灯相位，没数据就三灯全空，不假装红灯 ----
        if (s.hud.showTraffic) {
            panel(c, t, 24f, 400f, 352f, 140f, 18f)
            text(c, "前方路口", 48f, 426f, 10f, t.dim.toArgb())
            val lampX = 62f
            val lampY = 444f
            val redOn = false // 没有相位数据就全灭，别编一个红灯出来
            lamp(c, lampX, lampY, t.danger.toArgb(), redOn)
            lamp(c, lampX + 46f, lampY, t.warm.toArgb(), false)
            lamp(c, lampX + 92f, lampY, t.pri.toArgb(), false)
            text(c, "—", 48f, 522f, 22f * f, t.text.toArgb(), bold = true)
            text(c, "秒 · 云端未下发读秒", 92f, 522f, 10f, t.dim.toArgb())
        }

        // ---- 底部状态条 ----
        if (s.hud.showTelemetry) {
            val telW = if (s.hud.showMusic) 636f else 1232f
            panel(c, t, 24f, 568f, telW, 52f, 16f)
            c.drawCircle(48f, 594f, 4.5f, paint().apply { color = t.danger.toArgb() })
            text(c, "12", 60f, 599f, 13f, t.text.toArgb(), bold = true)
            text(c, "%", 74f, 599f, 9f, t.sub.toArgb())
            bottomMetric(c, t, 128f, "6.8", "本次 km")
            bottomMetric(c, t, 244f, "18.4", "时长 min")
            bottomMetric(c, t, 372f, "22.6", "平均")
            bottomMetric(c, t, 484f, "31", "极速")
            text(
                c,
                if (s.hud.showMusic) "蓝牙 ${s.link.framesPerSec} 帧/秒"
                else "自绘底图 · 实时路况 · 蓝牙 ${s.link.framesPerSec} 帧/秒",
                24f + telW - 14f, 599f, 10.5f, t.sub.toArgb(), align = Paint.Align.RIGHT
            )
        }

        // ---- 音乐条 ----
        if (s.hud.showMusic) {
            panel(c, t, 676f, 568f, 580f, 52f, 16f)
            // 圆形唱片位：没接媒体源时画空心，不装成正在播放
            c.drawCircle(706f, 594f, 13f, paint().apply {
                style = Paint.Style.STROKE; strokeWidth = 1.4f; color = t.line2.toArgb()
            })
            c.drawCircle(706f, 594f, 3.2f, paint().apply { color = t.dim.toArgb() })
            text(c, "未在播放", 730f, 592f, 12f, t.sub.toArgb())
            text(c, "车机媒体通道未接通 · 仅占位", 730f, 608f, 9f, t.dim.toArgb())
            roundRect(c, 1000f, 592f, 232f, 4f, 2f, t.card3.toArgb())
        }
    }

    /** 单个灯位：亮的时候带外发光，暗的时候只剩描边 */
    private fun lamp(c: Canvas, cx: Float, cy: Float, color: Int, on: Boolean) {
        if (on) {
            c.drawCircle(cx, cy, 20f, paint().apply { this.color = color.and(0x00FFFFFF) or 0x2A000000 })
        }
        c.drawCircle(cx, cy, 14f, paint().apply {
            if (on) this.color = color
            else {
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
                this.color = color.and(0x33FFFFFF)
            }
        })
    }

    private fun drawJunction(c: Canvas, t: ThemeTokens, x: Float, y: Float, w: Float, h: Float) {
        // 先描边（深色 casing）再铺路面，顺序反了路面会被盖住
        val casing = paint().apply { color = t.mapCasing.toArgb(); strokeWidth = 40f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.BUTT }
        c.drawLine(x + 10f, y + h * 0.72f, x + w * 0.62f, y + h * 0.72f, casing)
        c.drawLine(x + w * 0.62f, y + h * 0.72f, x + w * 0.62f, y + 6f, casing)
        val road = paint().apply {
            color = if (t.isLight) t.mapRoad2.toArgb() else t.mapRoad2.toArgb()
            strokeWidth = 34f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.BUTT
        }
        c.drawLine(x + 10f, y + h * 0.72f, x + w * 0.62f, y + h * 0.72f, road)
        c.drawLine(x + w * 0.62f, y + h * 0.72f, x + w * 0.62f, y + 6f, road)

        val route = paint().apply {
            color = t.pri.toArgb(); strokeWidth = 7f
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(9f, 9f), 0f)
        }
        val p = Path().apply {
            moveTo(x + 20f, y + h * 0.72f)
            lineTo(x + w * 0.62f, y + h * 0.72f)
            lineTo(x + w * 0.62f, y + 14f)
        }
        c.drawPath(p, route)

        // 白色转向箭头
        c.save()
        c.translate(x + w * 0.62f, y + h * 0.42f)
        val arrow = Path().apply {
            moveTo(-9f, 6f)
            lineTo(0f, -8f)
            lineTo(9f, 6f)
            lineTo(0f, 1f)
            close()
        }
        c.drawPath(arrow, paint().apply { color = Color.WHITE })
        c.restore()
    }

    // ---------------- 停靠态 ----------------

    private fun drawDock(c: Canvas, t: ThemeTokens, s: AppState, wall: Bitmap?) {
        val tel = s.telemetry
        val f = s.hud.fontScale

        // 背景层：自选图 > 内置城市夜景 > 纯色。
        // 自选图在导入时已经裁到 1280×640，这里直接铺满，不再缩放
        val bg = when (s.hud.background) {
            "image" -> s.hud.bgImage?.let { bgBitmap(it) }
            "none" -> null
            else -> wall
        }
        if (bg != null) {
            val dst = coverRect(bg.width, bg.height, W.toFloat(), H.toFloat())
            c.drawBitmap(bg, null, dst, paint().apply { isFilterBitmap = true })
        } else {
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint().apply { color = t.bg.toArgb() })
        }

        // 遮罩：上半压暗保证大字可读，底部略浅保留背景
        val dim = s.hud.dim
        val scrim = paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, H.toFloat(),
                Color.argb((255 * (0.82f * dim + 0.35f)).toInt(), 4, 6, 10),
                Color.argb((255 * (0.55f * dim + 0.25f)).toInt(), 4, 6, 10),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), scrim)

        // 时间
        text(c, "09:41", 80f, 140f, 96f * f, t.text.toArgb(), bold = true, typeface = num)
        text(c, "AM", 352f, 140f, 26f * f, t.sub.toArgb())
        text(c, "12月9日 周三", 84f, 178f, 17f * f, t.sub.toArgb())
        text(c, "22℃ 多云 · 傍晚有雨 · 建议 18:00 前充电", 84f, 210f, 13f * f, t.warm.toArgb())

        // 车辆卡
        panel(c, t, 48f, 256f, 360f, 170f, 18f)
        text(c, s.activeVehicle?.displayName ?: "未选车", 72f, 288f, 16f * f, t.text.toArgb(), bold = true)
        pill(c, t, 300f, 268f, if (tel.isLocked) "已锁车 · 设防中" else "未锁车", if (tel.isLocked) t.pri else t.warm)
        text(c, "${tel.soc}", 72f, 372f, 54f * f, t.text.toArgb(), bold = true)
        text(c, "%", 72f + 66f * f, 372f, 18f, t.sub.toArgb())
        text(c, "${tel.rangeKm.toInt()} km", 168f, 346f, 20f * f, t.text.toArgb(), bold = true)
        text(c, "剩余续航 · 已按实测校正", 168f, 366f, 10f, t.sub.toArgb())
        roundRect(c, 72f, 386f, 312f, 7f, 4f, t.card3.toArgb())
        roundRect(c, 72f, 386f, 312f * (tel.soc / 100f), 7f, 4f, t.pri.toArgb())
        text(c, "电压 ${fmt1(tel.voltage)}V", 72f, 414f, 10f, t.dim.toArgb())
        text(c, "温度 ${tel.tempC}℃", 160f, 414f, 10f, t.dim.toArgb())
        text(c, if (tel.soh > 0) "SOH ${tel.soh}%" else "SOH —", 236f, 414f, 10f, t.dim.toArgb())
        text(c, "循环 ${tel.cycles}", 312f, 414f, 10f, t.dim.toArgb())

        // 停车位置卡
        panel(c, t, 750f, 48f, 290f, 165f, 16f)
        c.save()
        c.clipRect(750f, 48f, 1040f, 213f)
        c.translate(750f - 210f, 48f - 40f)
        c.scale(0.42f, 0.42f)
        CityMap.draw(c, t, scale = 1f, route = true, labels = false, blocks = true)
        c.restore()
        c.drawRect(750f, 48f, 1040f, 213f, paint().apply {
            shader = LinearGradient(
                750f, 0f, 1040f, 0f,
                Color.argb(230, 6, 10, 14), Color.argb(40, 6, 10, 14), Shader.TileMode.CLAMP
            )
        })
        c.drawCircle(978f, 104f, 7f, paint().apply { color = t.pri.toArgb() })
        c.drawCircle(978f, 104f, 16f, paint().apply {
            color = t.pri.copy(alpha = 0.18f).toArgb()
        })
        text(c, "停车位置", 770f, 176f, 9.5f, t.sub.toArgb())
        text(c, "B 区 3 栋南门", 770f, 196f, 15f, t.text.toArgb(), bold = true)
        text(c, "14:32 停放 · 距你 320 m · 已停 2 小时 18 分", 770f, 211f, 9f, t.sub.toArgb())

        // 右侧三条
        dockRow(c, t, 750f, 232f, "电子围栏", "半径 300 m · 驶出推送提醒", "生效中", t.pri)
        dockRow(c, t, 750f, 300f, "异动报警", "震动 / 搬动 / 断电均推送", "开", t.warm)
        dockRow(c, t, 750f, 368f, "固件更新", "中控 v2.4.1 → v2.5.0", "18.6 MB", t.sub)

        // 快捷指令
        val items = listOf("长按解锁", "滑动开机", "寻车响铃", "座桶锁")
        var x = 48f
        items.forEachIndexed { i, label ->
            val on = i == 0
            roundRect(c, x, 470f, 120f, 44f, 14f, if (on) t.priDim.toArgb() else t.card2.copy(alpha = 0.9f).toArgb())
            strokeRoundRect(c, x, 470f, 120f, 44f, 14f, if (on) t.priLine.toArgb() else t.line2.toArgb(), 1f)
            text(c, label, x + 60f, 497f, 12f, if (on) t.pri.toArgb() else t.text.toArgb(), align = Paint.Align.CENTER)
            x += 132f
        }

        text(c, "主题 夜骑 · 自定义视频背景", 1232f, 570f, 11f, t.sub.toArgb(), align = Paint.Align.RIGHT)
        text(
            c, "蓝牙直连 · ${s.link.framesPerSec} 帧/秒", 1232f, 590f, 11f, t.sub.toArgb(),
            align = Paint.Align.RIGHT
        )
    }

    private fun dockRow(
        c: Canvas, t: ThemeTokens, x: Float, y: Float,
        title: String, sub: String, value: String, valueColor: androidx.compose.ui.graphics.Color
    ) {
        panel(c, t, x, y, 290f, 54f, 14f)
        c.drawCircle(x + 30f, y + 27f, 15f, paint().apply { color = t.card3.toArgb() })
        c.drawCircle(x + 30f, y + 27f, 5f, paint().apply { style = Paint.Style.STROKE; strokeWidth = 1.8f; color = valueColor.toArgb() })
        text(c, title, x + 56f, y + 24f, 12f, t.text.toArgb())
        text(c, sub, x + 56f, y + 41f, 9f, t.dim.toArgb())
        text(c, value, x + 274f, y + 32f, 11f, valueColor.toArgb(), align = Paint.Align.RIGHT)
    }

    // ---------------- 基础绘制 ----------------

    /**
     * 背景图按路径缓存一张。每帧从磁盘解码 JPEG 会直接吃光预算
     * （1280×640 ARGB 约 3.2 MB，2 fps 就是每秒 6 MB 的解码），
     * 所以只留最近一张，路径一变就换。
     */
    private var bgPath: String? = null
    private var bgCache: Bitmap? = null

    private fun bgBitmap(path: String): Bitmap? {
        if (path == bgPath) return bgCache
        val bmp = try {
            android.graphics.BitmapFactory.decodeFile(path)
        } catch (_: Throwable) {
            null
        }
        bgCache?.recycle()
        bgPath = path
        bgCache = bmp
        return bmp
    }

    private fun paint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * 把任意尺寸的底图等比铺满 1280×640，居中裁剪。
     *
     * 不能用拉伸：高德静态图是 750×400（scale=2 时实际 1500×800），
     * 直接 stretch 到 1280×640 会让路网变形，看着就不像地图了。
     */
    private fun drawCover(c: Canvas, src: Bitmap) {
        val sw = src.width.toFloat()
        val sh = src.height.toFloat()
        if (sw <= 0f || sh <= 0f) return
        val scale = maxOf(W / sw, H / sh)
        val dw = sw * scale
        val dh = sh * scale
        val left = (W - dw) / 2f
        val top = (H - dh) / 2f
        val dst = RectF(left, top, left + dw, top + dh)
        val p = paint().apply { isFilterBitmap = true }
        c.drawBitmap(src, null, dst, p)
    }

    private fun panel(c: Canvas, t: ThemeTokens, x: Float, y: Float, w: Float, h: Float, r: Float) {
        if (t.skew != 0f) {
            c.save()
            c.translate(x + w / 2f, y + h / 2f)
            c.skew(t.skew / 90f, 0f)
            c.translate(-(x + w / 2f), -(y + h / 2f))
            c.drawRoundRect(RectF(x, y, x + w, y + h), r, r, paint().apply {
                color = blend(t.card, t.bg, 0.10f)
            })
            c.drawRoundRect(RectF(x, y, x + w, y + h), r, r, paint().apply {
                style = Paint.Style.STROKE; strokeWidth = 1.2f; color = t.line2.toArgb()
            })
            c.restore()
        } else {
            c.drawRoundRect(RectF(x, y, x + w, y + h), r, r, paint().apply {
                color = if (t.isLight) Color.argb(242, 255, 255, 255) else blend(t.card, t.bg, 0.06f)
            })
            c.drawRoundRect(RectF(x, y, x + w, y + h), r, r, paint().apply {
                style = Paint.Style.STROKE; strokeWidth = 1f; color = t.line.toArgb()
            })
        }
    }

    private fun blend(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color, k: Float) =
        Color.argb(
            230,
            ((a.red * (1 - k) + b.red * k) * 255).toInt(),
            ((a.green * (1 - k) + b.green * k) * 255).toInt(),
            ((a.blue * (1 - k) + b.blue * k) * 255).toInt()
        )

    private fun roundRect(c: Canvas, x: Float, y: Float, w: Float, h: Float, r: Float, color: Int) {
        if (w <= 0f || h <= 0f) return
        c.drawRoundRect(RectF(x, y, x + w, y + h), r, r, paint().apply { this.color = color })
    }

    private fun strokeRoundRect(c: Canvas, x: Float, y: Float, w: Float, h: Float, r: Float, color: Int, sw: Float) {
        c.drawRoundRect(RectF(x, y, x + w, y + h), r, r, paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = sw
            this.color = color
        })
    }

    private fun text(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int,
        bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT, typeface: Typeface? = null
    ) {
        val p = paint().apply {
            textSize = size
            this.color = color
            this.textAlign = align
            this.typeface = typeface ?: if (bold) num else sans
        }
        c.drawText(s, x, y, p)
    }

    private fun metric(c: Canvas, t: ThemeTokens, x: Float, label: String, value: String) {
        text(c, label, x, 50f, 10f, t.dim.toArgb())
        text(c, value, x, 88f, 26f, t.text.toArgb(), bold = true, typeface = num)
    }

    private fun bottomMetric(c: Canvas, t: ThemeTokens, x: Float, value: String, label: String) {
        text(c, value, x, 596f, 15f, t.text.toArgb(), bold = true)
        text(c, label, x + 34f, 596f, 9.5f, t.dim.toArgb())
    }

    private fun pill(c: Canvas, t: ThemeTokens, x: Float, y: Float, label: String, color: androidx.compose.ui.graphics.Color) {
        val p = paint().apply { textSize = 10f; typeface = sans }
        val w = p.measureText(label) + 22f
        roundRect(c, x, y, w, 26f, 13f, color.copy(alpha = 0.14f).toArgb())
        strokeRoundRect(c, x, y, w, 26f, 13f, color.copy(alpha = 0.4f).toArgb(), 1f)
        text(c, label, x + w / 2f, y + 17f, 10f, color.toArgb(), align = Paint.Align.CENTER)
    }

    private fun turnArrow(c: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = size * 0.22f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
        }
        val path = Path().apply {
            moveTo(cx - size * 0.35f, cy + size * 0.5f)
            lineTo(cx - size * 0.35f, cy - size * 0.15f)
            cubicTo(cx - size * 0.35f, cy - size * 0.55f, cx + size * 0.1f, cy - size * 0.55f, cx + size * 0.35f, cy - size * 0.35f)
        }
        c.drawPath(path, p)
        val head = Path().apply {
            moveTo(cx + size * 0.12f, cy - size * 0.62f)
            lineTo(cx + size * 0.45f, cy - size * 0.3f)
            lineTo(cx + size * 0.05f, cy - size * 0.06f)
        }
        c.drawPath(head, p)
    }

    private fun dial(
        c: Canvas, t: ThemeTokens, cx: Float, cy: Float, r: Float,
        value: Float, max: Float, label: String, color: Int
    ) {
        val base = paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 9f
            strokeCap = Paint.Cap.ROUND
            this.color = t.card3.toArgb()
        }
        c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 135f, 270f, false, base)

        val pct = (value / max).coerceIn(0f, 1f)
        val arc = paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 9f
            strokeCap = Paint.Cap.ROUND
            this.color = color
        }
        c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 135f, 270f * pct, false, arc)

        // 刻度
        for (i in 0..10) {
            val deg = Math.toRadians((135f + 27f * i).toDouble())
            val x1 = cx + (r - 18f) * cos(deg).toFloat()
            val y1 = cy + (r - 18f) * sin(deg).toFloat()
            val x2 = cx + (r - 12f) * cos(deg).toFloat()
            val y2 = cy + (r - 12f) * sin(deg).toFloat()
            c.drawLine(x1, y1, x2, y2, paint().apply {
                strokeWidth = 1.6f
                this.color = t.faint.toArgb()
            })
        }

        text(c, value.toInt().toString(), cx, cy + r * 0.28f, r * 0.62f, t.text.toArgb(), bold = true, align = Paint.Align.CENTER, typeface = num)
        text(c, label, cx, cy + r * 0.62f, r * 0.16f, t.sub.toArgb(), align = Paint.Align.CENTER)
    }

    private fun coverRect(sw: Int, sh: Int, dw: Float, dh: Float): RectF {
        val scale = maxOf(dw / sw, dh / sh)
        val w = sw * scale
        val h = sh * scale
        val left = (dw - w) / 2f
        val top = (dh - h) / 2f
        return RectF(left, top, left + w, top + h)
    }

    private fun fmt1(v: Double): String = String.format("%.1f", v)

    private fun recoveryLabel(level: Int): String = when (level) {
        0 -> "关"
        1 -> "弱"
        2 -> "中"
        else -> "强"
    }
}
