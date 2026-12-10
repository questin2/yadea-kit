package com.yadea.kit.hud

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import com.yadea.kit.core.design.ThemeTokens
import kotlin.math.floor
import kotlin.math.sin

/**
 * 城市地图绘制器 —— 设计稿 设计稿/src/map.js 的 Android 移植版。
 *
 * 为什么自绘而不接高德：高德个人 key 还没申请、要绑包名 + SHA1，
 * 而且 5 寸屏上地图标签字号得放大 1.5–2 倍（策划稿 §4.4）。
 * 先用同一套几何自绘，主题切换只换配色；等 key 下来把 draw() 换成
 * MapView 截图即可，上层组件语义不变。
 *
 * 坐标系固定 1280×640（车机屏基准），手机端调用时传 scale 缩放。
 */
object CityMap {

    private val VX = intArrayOf(120, 300, 470, 600, 780, 960, 1140)
    private val HY = intArrayOf(90, 232, 400, 540)

    private fun rnd(seed: Int): Float {
        val s = sin(seed * 12.9898) * 43758.5453
        return (s - floor(s)).toFloat()
    }

    fun draw(
        c: Canvas,
        t: ThemeTokens,
        scale: Float = 1f,
        route: Boolean = true,
        labels: Boolean = true,
        blocks: Boolean = true
    ) {
        c.save()
        c.scale(scale, scale)

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }

        // 底
        fill.color = t.map.toArgb()
        c.drawRect(0f, 0f, 1280f, 640f, fill)

        // ---- 街区 ----
        if (blocks) {
            val xs = intArrayOf(0) + VX + intArrayOf(1280)
            val ys = intArrayOf(0) + HY + intArrayOf(640)
            for (i in 0 until xs.size - 1) {
                for (j in 0 until ys.size - 1) {
                    val x0 = xs[i]
                    val x1 = xs[i + 1]
                    val y0 = ys[j]
                    val y1 = ys[j + 1]
                    val w = (x1 - x0).toFloat()
                    val h = (y1 - y0).toFloat()
                    if (w < 52 || h < 52) continue

                    val pad = 9f
                    val gap = 7f
                    val bx = x0 + pad
                    val by = y0 + pad
                    val bw = w - pad * 2
                    val bh = h - pad * 2
                    val cols = if (bw > 200) 3 else if (bw > 118) 2 else 1
                    val rows = if (bh > 148) 2 else 1
                    val pw = (bw - gap * (cols - 1)) / cols
                    val ph = (bh - gap * (rows - 1)) / rows

                    for (cc in 0 until cols) {
                        for (rr in 0 until rows) {
                            val seed = i * 37 + j * 91 + cc * 13 + rr * 7
                            val jx = (rnd(seed) - 0.5f) * minOf(14f, pw * 0.18f)
                            val jy = (rnd(seed + 3) - 0.5f) * minOf(12f, ph * 0.18f)
                            val px = bx + cc * (pw + gap) + jx * 0.5f
                            val py = by + rr * (ph + gap) + jy * 0.5f
                            val pww = maxOf(18f, pw + jx)
                            val phh = maxOf(16f, ph + jy)

                            fill.color = if (rnd(seed + 11) > 0.72f) {
                                t.mapBlock2.toArgb()
                            } else {
                                t.mapBlock.toArgb()
                            }
                            val rad = if (pww > 60) 5f else 3f
                            c.drawRoundRect(RectF(px, py, px + pww, py + phh), rad, rad, fill)
                        }
                    }
                }
            }
        }

        // ---- 绿地 ----
        fill.color = t.mapPark.toArgb()
        c.drawRoundRect(RectF(478f, 242f, 590f, 390f), 14f, 14f, fill)
        fill.alpha = 178
        c.drawRoundRect(RectF(770f, 96f, 950f, 166f), 12f, 12f, fill)
        fill.alpha = 140
        c.drawOval(RectF(378f, 470f, 482f, 530f), fill)
        fill.alpha = 255

        // ---- 水系 ----
        val water = Path().apply {
            moveTo(214f, -40f)
            cubicTo(194f, 120f, 240f, 250f, 206f, 400f)
            cubicTo(186f, 500f, 220f, 570f, 200f, 690f)
        }
        stroke.color = t.mapWater.toArgb()
        stroke.strokeWidth = 52f
        c.drawPath(water, stroke)
        stroke.color = Color.argb(26, 127, 211, 232)
        stroke.strokeWidth = 2f
        c.drawPath(water, stroke)

        // ---- 路网 ----
        val majorH = intArrayOf(232, 540)
        val majorV = intArrayOf(600)
        val secH = intArrayOf(90, 400)
        val secV = intArrayOf(300, 470, 780, 960, 1140)

        stroke.color = t.mapCasing.toArgb()
        majorH.forEach { y ->
            stroke.strokeWidth = 21f
            c.drawLine(0f, y.toFloat(), 1280f, y.toFloat(), stroke)
        }
        majorV.forEach { x ->
            stroke.strokeWidth = 21f
            c.drawLine(x.toFloat(), 0f, x.toFloat(), 640f, stroke)
        }
        secH.forEach { y ->
            stroke.strokeWidth = 14f
            c.drawLine(0f, y.toFloat(), 1280f, y.toFloat(), stroke)
        }
        secV.forEach { x ->
            stroke.strokeWidth = 14f
            c.drawLine(x.toFloat(), 0f, x.toFloat(), 640f, stroke)
        }

        stroke.color = t.mapRoad.toArgb()
        majorH.forEach { y ->
            stroke.strokeWidth = 17f
            c.drawLine(0f, y.toFloat(), 1280f, y.toFloat(), stroke)
        }
        majorV.forEach { x ->
            stroke.strokeWidth = 17f
            c.drawLine(x.toFloat(), 0f, x.toFloat(), 640f, stroke)
        }

        stroke.color = t.mapRoad2.toArgb()
        secH.forEach { y ->
            stroke.strokeWidth = 9f
            c.drawLine(0f, y.toFloat(), 1280f, y.toFloat(), stroke)
        }
        secV.forEach { x ->
            stroke.strokeWidth = 9f
            c.drawLine(x.toFloat(), 0f, x.toFloat(), 640f, stroke)
        }

        // ---- 路名 / POI ----
        if (labels) {
            text.color = t.sub.toArgb()
            text.alpha = 235
            text.textSize = 12.5f
            c.drawText("建设路", 430f, 222f, text)
            c.drawText("中山大道", 336f, 80f, text)
            c.drawText("人民路", 392f, 390f, text)
            c.drawText("环城南路", 620f, 530f, text)

            c.save()
            c.rotate(-90f, 586f, 320f)
            c.drawText("科技大道", 560f, 324f, text)
            c.restore()
            c.save()
            c.rotate(-90f, 770f, 470f)
            c.drawText("育才路", 756f, 474f, text)
            c.restore()

            text.color = t.mapPoi.toArgb()
            text.textSize = 11.5f
            fill.color = t.mapPoi.toArgb()
            poi(c, fill, text, 478f, 292f, "江城公园")
            poi(c, fill, text, 306f, 224f, "地铁 · 建设路站")
            poi(c, fill, text, 482f, 410f, "便利店")
            poi(c, fill, text, 612f, 552f, "加油站")
            poi(c, fill, text, 766f, 158f, "科技园北门")
            poi(c, fill, text, 880f, 410f, "市第一医院")
        }

        if (route) {
            // 已行驶
            stroke.color = t.pri.copy(alpha = 0.30f).toArgb()
            stroke.strokeWidth = 15f
            c.drawLine(600f, 640f, 600f, 500f, stroke)

            // 待行驶：渐变 + 白色行进虚线
            val routePath = Path().apply {
                moveTo(600f, 500f)
                lineTo(600f, 400f)
                lineTo(780f, 400f)
                lineTo(780f, 232f)
                lineTo(880f, 232f)
            }
            val grad = LinearGradient(
                0f, 520f, 0f, 220f,
                t.pri.copy(alpha = 0.34f).toArgb(),
                t.pri.toArgb(),
                Shader.TileMode.CLAMP
            )
            val routePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 15f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                shader = grad
            }
            c.drawPath(routePath, routePaint)

            val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.2f
                strokeCap = Paint.Cap.ROUND
                color = Color.argb(217, 255, 255, 255)
                pathEffect = DashPathEffect(floatArrayOf(11f, 13f), 0f)
            }
            c.drawPath(routePath, dashPaint)

            // 拥堵段
            stroke.color = t.warm.toArgb()
            stroke.alpha = 235
            stroke.strokeWidth = 5.5f
            c.drawLine(780f, 400f, 780f, 300f, stroke)
            stroke.alpha = 255

            // 转向节点
            listOf(600f to 400f, 780f to 400f, 780f to 232f).forEach { (x, y) ->
                fill.color = t.map.toArgb()
                c.drawCircle(x, y, 7f, fill)
                stroke.color = t.pri.toArgb()
                stroke.strokeWidth = 2.6f
                c.drawCircle(x, y, 7f, stroke)
            }

            // 目的地水滴
            c.save()
            c.translate(880f, 232f)
            fill.color = t.danger.copy(alpha = 0.15f).toArgb()
            c.drawCircle(0f, 0f, 27f, fill)
            val pin = Path().apply {
                moveTo(0f, -17f)
                cubicTo(10f, -17f, 16f, -10f, 16f, -1f)
                cubicTo(16f, 9f, 0f, 21f, 0f, 21f)
                cubicTo(0f, 21f, -16f, 9f, -16f, -1f)
                cubicTo(-16f, -10f, -10f, -17f, 0f, -17f)
                close()
            }
            fill.color = t.danger.toArgb()
            c.drawPath(pin, fill)
            fill.color = Color.WHITE
            c.drawCircle(0f, -2f, 5.5f, fill)
            c.restore()
        }

        // ---- 定位箭头 ----
        c.save()
        c.translate(600f, 496f)
        val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                0f, 0f, 58f,
                t.pri.copy(alpha = 0.46f).toArgb(),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(0f, 0f, 58f, halo)
        val arrow = Path().apply {
            moveTo(0f, -24f)
            lineTo(15f, 17f)
            lineTo(0f, 10f)
            lineTo(-15f, 17f)
            close()
        }
        fill.color = Color.WHITE
        c.drawPath(arrow, fill)
        fill.color = t.pri.toArgb()
        c.drawPath(arrow, fill)
        c.restore()

        c.restore()
    }

    private fun poi(c: Canvas, fill: Paint, text: Paint, x: Float, y: Float, label: String) {
        c.drawCircle(x, y, 3.4f, fill)
        c.drawText(label, x + 8f, y + 4f, text)
    }
}
