package com.yadea.kit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.yadea.kit.hud.CityMap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yadea.kit.core.cloud.TrackPoint
import com.yadea.kit.core.design.LocalTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 线性图标：全部用 24×24 单位坐标手绘，颜色跟随令牌，不依赖图标库 */
enum class Glyph {
    GAUGE, LOCK, UNLOCK, CHART, THEME, USER, BELL, POWER, VOLUME, SEAT,
    SHIELD, BOLT, NAV, CHECK, CLOSE, CHEVRON, MIC, CLOUD, BT, SEND,
    REFRESH, KEY, SHARE, UPDATE, WIND, TCS, HDC, FENCE, INFO, PLUS,
    HOME, CYCLE, TUNE, GRID, MAP, STAR, PHONE, MINUS
}

@Composable
fun YIcon(
    glyph: Glyph,
    size: Dp = 18.dp,
    color: Color = LocalTokens.current.text,
    stroke: Dp = 1.8.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier.size(size)) {
        val s = this.size.width / 24f
        val sw = stroke.toPx()
        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, p(x1, y1), p(x2, y2), sw, StrokeCap.Round)

        fun arc(x: Float, y: Float, r: Float, start: Float, sweep: Float) =
            drawArc(
                color, start, sweep, false,
                topLeft = p(x - r, y - r),
                size = Size(r * 2 * s, r * 2 * s),
                style = Stroke(sw, cap = StrokeCap.Round)
            )

        fun circle(cx: Float, cy: Float, r: Float) =
            drawCircle(color, r * s, p(cx, cy), style = Stroke(sw))

        when (glyph) {
            Glyph.GAUGE -> {
                arc(12f, 14f, 8f, 180f, 180f)
                line(12f, 14f, 16f, 9f)
                drawCircle(color, 1.6f * s, p(12f, 14f))
            }

            Glyph.LOCK -> {
                drawRoundRect(
                    color, p(5f, 11f), Size(14f * s, 10f * s),
                    androidx.compose.ui.geometry.CornerRadius(2.6f * s), style = Stroke(sw)
                )
                arc(12f, 9f, 4f, 180f, 180f)
                line(8f, 9f, 8f, 11f)
                line(16f, 9f, 16f, 11f)
            }

            Glyph.UNLOCK -> {
                drawRoundRect(
                    color, p(5f, 11f), Size(14f * s, 10f * s),
                    androidx.compose.ui.geometry.CornerRadius(2.6f * s), style = Stroke(sw)
                )
                arc(14f, 7f, 4f, 180f, 140f)
                line(10f, 7f, 10f, 11f)
            }

            Glyph.CHART -> {
                line(3f, 20f, 21f, 20f)
                line(6f, 20f, 6f, 12f)
                line(12f, 20f, 12f, 6f)
                line(18f, 20f, 18f, 15f)
            }

            Glyph.THEME -> {
                circle(12f, 12f, 8f)
                drawCircle(color, 1.8f * s, p(12f, 8f))
                drawCircle(color, 1.8f * s, p(8f, 14f))
                drawCircle(color, 1.8f * s, p(16f, 14f))
            }

            Glyph.USER -> {
                circle(12f, 8.5f, 3.6f)
                val path = Path().apply {
                    moveTo(4.5f * s, 20f * s)
                    cubicTo(4.5f * s, 15f * s, 8f * s, 13.5f * s, 12f * s, 13.5f * s)
                    cubicTo(16f * s, 13.5f * s, 19.5f * s, 15f * s, 19.5f * s, 20f * s)
                }
                drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round))
            }

            Glyph.BELL -> {
                val path = Path().apply {
                    moveTo(18f * s, 15f * s)
                    lineTo(18f * s, 10f * s)
                    cubicTo(18f * s, 6.7f * s, 15.3f * s, 4f * s, 12f * s, 4f * s)
                    cubicTo(8.7f * s, 4f * s, 6f * s, 6.7f * s, 6f * s, 10f * s)
                    lineTo(6f * s, 15f * s)
                    lineTo(4f * s, 18f * s)
                    lineTo(20f * s, 18f * s)
                    close()
                }
                drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round))
                arc(12f, 19.6f, 2f, 0f, 180f)
            }

            Glyph.POWER -> {
                arc(12f, 12f, 8f, 300f, 300f)
                line(12f, 3f, 12f, 12f)
            }

            Glyph.VOLUME -> {
                val path = Path().apply {
                    moveTo(4f * s, 9.5f * s)
                    lineTo(7.5f * s, 9.5f * s)
                    lineTo(11.5f * s, 5f * s)
                    lineTo(11.5f * s, 19f * s)
                    lineTo(7.5f * s, 14.5f * s)
                    lineTo(4f * s, 14.5f * s)
                    close()
                }
                drawPath(path, color, style = Stroke(sw))
                arc(13f, 12f, 4f, -55f, 110f)
                arc(13f, 12f, 7f, -55f, 110f)
            }

            Glyph.SEAT -> {
                drawRoundRect(
                    color, p(4f, 8f), Size(16f * s, 8f * s),
                    androidx.compose.ui.geometry.CornerRadius(2.4f * s), style = Stroke(sw)
                )
                line(9f, 16f, 9f, 19f)
                line(15f, 16f, 15f, 19f)
            }

            Glyph.SHIELD, Glyph.TCS, Glyph.FENCE -> {
                val path = Path().apply {
                    moveTo(12f * s, 3f * s)
                    lineTo(20f * s, 6f * s)
                    lineTo(20f * s, 11.5f * s)
                    cubicTo(20f * s, 16f * s, 16.5f * s, 19.5f * s, 12f * s, 21f * s)
                    cubicTo(7.5f * s, 19.5f * s, 4f * s, 16f * s, 4f * s, 11.5f * s)
                    lineTo(4f * s, 6f * s)
                    close()
                }
                drawPath(path, color, style = Stroke(sw))
                if (glyph == Glyph.TCS) {
                    line(8.5f, 12f, 11f, 14.5f)
                    line(11f, 14.5f, 15.5f, 9.5f)
                }
                if (glyph == Glyph.FENCE) {
                    drawCircle(color, 2.4f * s, p(12f, 12f), style = Stroke(sw))
                }
            }

            Glyph.BOLT -> {
                val path = Path().apply {
                    moveTo(13f * s, 2f * s)
                    lineTo(5f * s, 13f * s)
                    lineTo(11f * s, 13f * s)
                    lineTo(10f * s, 22f * s)
                    lineTo(19f * s, 10f * s)
                    lineTo(13f * s, 10f * s)
                    close()
                }
                drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round))
            }

            Glyph.NAV -> {
                val path = Path().apply {
                    moveTo(3f * s, 11f * s)
                    lineTo(21f * s, 3f * s)
                    lineTo(13f * s, 21f * s)
                    lineTo(11f * s, 13f * s)
                    close()
                }
                drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round))
            }

            Glyph.CHECK -> {
                line(5f, 12.5f, 10f, 17.5f)
                line(10f, 17.5f, 19f, 7f)
            }

            Glyph.CLOSE -> {
                line(6f, 6f, 18f, 18f)
                line(18f, 6f, 6f, 18f)
            }

            Glyph.CHEVRON -> {
                line(9f, 5f, 16f, 12f)
                line(16f, 12f, 9f, 19f)
            }

            Glyph.MIC -> {
                drawRoundRect(
                    color, p(9f, 3f), Size(6f * s, 11f * s),
                    androidx.compose.ui.geometry.CornerRadius(3f * s), style = Stroke(sw)
                )
                arc(12f, 12f, 6f, 0f, 180f)
                line(12f, 18f, 12f, 21f)
                line(9f, 21f, 15f, 21f)
            }

            Glyph.CLOUD -> {
                val path = Path().apply {
                    moveTo(7f * s, 18f * s)
                    cubicTo(4f * s, 18f * s, 2.5f * s, 16f * s, 2.5f * s, 14f * s)
                    cubicTo(2.5f * s, 11.8f * s, 4.2f * s, 10f * s, 6.4f * s, 10f * s)
                    cubicTo(7f * s, 6.8f * s, 9.6f * s, 4.5f * s, 13f * s, 4.5f * s)
                    cubicTo(17f * s, 4.5f * s, 20.2f * s, 7.6f * s, 20.5f * s, 11.5f * s)
                    cubicTo(21.6f * s, 12.4f * s, 22f * s, 13.4f * s, 22f * s, 14.6f * s)
                    cubicTo(22f * s, 16.6f * s, 20.4f * s, 18f * s, 18.4f * s, 18f * s)
                    close()
                }
                drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round))
            }

            Glyph.BT -> {
                val path = Path().apply {
                    moveTo(8f * s, 7f * s)
                    lineTo(16f * s, 17f * s)
                    lineTo(12f * s, 21f * s)
                    lineTo(12f * s, 3f * s)
                    lineTo(16f * s, 7f * s)
                    lineTo(8f * s, 17f * s)
                }
                drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round))
            }

            Glyph.SEND -> {
                val path = Path().apply {
                    moveTo(3f * s, 20f * s)
                    lineTo(21f * s, 12f * s)
                    lineTo(3f * s, 4f * s)
                    lineTo(6f * s, 12f * s)
                    close()
                }
                drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round))
            }

            Glyph.REFRESH -> {
                arc(12f, 12f, 8f, -40f, 290f)
                line(19f, 5f, 19f, 10f)
                line(19f, 10f, 14f, 10f)
            }

            Glyph.KEY -> {
                circle(8f, 12f, 4f)
                line(12f, 12f, 21f, 12f)
                line(17f, 12f, 17f, 16f)
                line(20f, 12f, 20f, 15f)
            }

            Glyph.SHARE -> {
                drawCircle(color, 2.2f * s, p(6f, 12f))
                drawCircle(color, 2.2f * s, p(18f, 6f))
                drawCircle(color, 2.2f * s, p(18f, 18f))
                line(8f, 11f, 16f, 7f)
                line(8f, 13f, 16f, 17f)
            }

            Glyph.UPDATE -> {
                line(12f, 3f, 12f, 15f)
                line(8f, 11f, 12f, 15f)
                line(16f, 11f, 12f, 15f)
                line(4f, 19f, 20f, 19f)
            }

            Glyph.WIND -> {
                val path = Path().apply {
                    moveTo(3f * s, 9f * s)
                    lineTo(15f * s, 9f * s)
                    cubicTo(19f * s, 9f * s, 19f * s, 4f * s, 15.5f * s, 4f * s)
                    cubicTo(13.8f * s, 4f * s, 13.2f * s, 5.2f * s, 13f * s, 6f * s)
                }
                drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round))
                val p2 = Path().apply {
                    moveTo(3f * s, 15f * s)
                    lineTo(18f * s, 15f * s)
                    cubicTo(21f * s, 15f * s, 21f * s, 20f * s, 17.5f * s, 20f * s)
                }
                drawPath(p2, color, style = Stroke(sw, cap = StrokeCap.Round))
            }

            Glyph.HDC -> {
                line(2f, 19f, 22f, 19f)
                line(4f, 8f, 14f, 8f)
                line(14f, 8f, 14f, 19f)
                line(16f, 4f, 20f, 19f)
            }

            Glyph.INFO -> {
                circle(12f, 12f, 9f)
                drawCircle(color, 1.3f * s, p(12f, 8f))
                line(12f, 11.5f, 12f, 17f)
            }

            Glyph.PLUS -> {
                line(12f, 5f, 12f, 19f)
                line(5f, 12f, 19f, 12f)
            }

            Glyph.MINUS -> line(5f, 12f, 19f, 12f)

            Glyph.HOME -> {
                val path = Path().apply {
                    moveTo(3f * s, 11f * s)
                    lineTo(12f * s, 4f * s)
                    lineTo(21f * s, 11f * s)
                    lineTo(21f * s, 20f * s)
                    lineTo(3f * s, 20f * s)
                    close()
                }
                drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round))
            }

            Glyph.CYCLE -> {
                arc(12f, 12f, 7f, 20f, 300f)
                line(12f, 3f, 16f, 6f)
                line(12f, 3f, 9f, 6.5f)
            }

            Glyph.TUNE -> {
                line(4f, 8f, 20f, 8f)
                line(4f, 16f, 20f, 16f)
                drawCircle(color, 2.4f * s, p(9f, 8f))
                drawCircle(color, 2.4f * s, p(15f, 16f))
            }

            Glyph.GRID -> {
                line(4f, 4f, 20f, 4f)
                line(4f, 12f, 20f, 12f)
                line(4f, 20f, 20f, 20f)
            }

            Glyph.MAP -> {
                val path = Path().apply {
                    moveTo(3f * s, 6f * s)
                    lineTo(9f * s, 3f * s)
                    lineTo(15f * s, 6f * s)
                    lineTo(21f * s, 3f * s)
                    lineTo(21f * s, 18f * s)
                    lineTo(15f * s, 21f * s)
                    lineTo(9f * s, 18f * s)
                    lineTo(3f * s, 21f * s)
                    close()
                }
                drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round))
                line(9f, 3f, 9f, 18f)
                line(15f, 6f, 15f, 21f)
            }

            Glyph.STAR -> {
                val path = Path().apply {
                    moveTo(12f * s, 3f * s)
                    lineTo(14.6f * s, 9.2f * s)
                    lineTo(21f * s, 9.8f * s)
                    lineTo(16.2f * s, 14f * s)
                    lineTo(17.6f * s, 20.5f * s)
                    lineTo(12f * s, 17f * s)
                    lineTo(6.4f * s, 20.5f * s)
                    lineTo(7.8f * s, 14f * s)
                    lineTo(3f * s, 9.8f * s)
                    lineTo(9.4f * s, 9.2f * s)
                    close()
                }
                drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round))
            }

            Glyph.PHONE -> {
                drawRoundRect(
                    color, p(7f, 2.5f), Size(10f * s, 19f * s),
                    androidx.compose.ui.geometry.CornerRadius(2.4f * s), style = Stroke(sw)
                )
                line(10.5f, 18.5f, 13.5f, 18.5f)
            }
        }
    }
}

/** 卡片：圆角 20，1px 描边，可选 glass 渐变 */
@Composable
fun YCard(
    modifier: Modifier = Modifier,
    padding: Dp = 14.dp,
    radius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val t = LocalTokens.current
    val base = modifier
        .clip(RoundedCornerShape(radius))
        .background(t.card)
        .border(1.dp, t.line, RoundedCornerShape(radius))
        .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
    Column(modifier = base.padding(padding), content = content)
}

@Composable
fun YLabel(text: String, color: Color = LocalTokens.current.dim, size: Int = 10) {
    Text(
        text = text,
        color = color,
        fontSize = size.sp,
        letterSpacing = 1.2.sp,
        fontWeight = FontWeight.Normal
    )
}

@Composable
fun YPill(
    text: String,
    color: Color = LocalTokens.current.pri,
    dot: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.3f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dot) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = color, fontSize = 11.sp)
    }
}

@Composable
fun YChip(text: String, color: Color = LocalTokens.current.pri, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.3f), CircleShape)
            .padding(horizontal = 7.dp, vertical = 2.5.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp)
    }
}

@Composable
fun YSwitch(checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val t = LocalTokens.current
    Box(
        modifier = modifier
            .width(42.dp)
            .height(24.dp)
            .clip(CircleShape)
            .background(if (checked) t.priDim else t.card3)
            .border(1.dp, if (checked) t.priLine else t.line2, CircleShape)
            .clickable { onChange(!checked) }
    ) {
        Box(
            Modifier
                .padding(top = 2.5.dp)
                .padding(start = if (checked) 20.dp else 2.5.dp)
                .size(17.dp)
                .clip(CircleShape)
                .background(if (checked) t.pri else t.dim)
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier
) {
    val t = LocalTokens.current
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = t.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        if (trailing != null) Text(trailing, color = t.dim, fontSize = 10.sp)
    }
}

/** 周/月/年 切换 */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val t = LocalTokens.current
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(t.card2)
            .border(1.dp, t.line, CircleShape)
            .padding(3.dp)
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (on) t.card3 else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 13.dp, vertical = 5.dp)
            ) {
                Text(label, color = if (on) t.text else t.dim, fontSize = 11.sp)
            }
        }
    }
}

/** 设置行：标题 + 副标题 + 右侧内容 */
@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    glyph: Glyph? = null,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val t = LocalTokens.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (glyph != null) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(t.card2)
                    .border(1.dp, t.line2, CircleShape),
                contentAlignment = Alignment.Center
            ) { YIcon(glyph, 16.dp, t.sub) }
            Spacer(Modifier.width(11.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = t.text, fontSize = 12.5.sp)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = t.dim, fontSize = 10.sp)
            }
        }
        trailing()
    }
}

/** 柱状图 + 折线叠加（能耗与里程趋势） */
@Composable
fun BarsWithLine(
    bars: List<Float>,
    line: List<Float>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    height: Dp = 96.dp,
    highlightFrom: Int = -1
) {
    val t = LocalTokens.current
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (bars.isEmpty()) return@Canvas
        val labelH = 14.dp.toPx()
        val chartH = size.height - labelH
        val gap = 8.dp.toPx()
        val barW = (size.width - gap * (bars.size - 1)) / bars.size
        val maxV = (bars.maxOrNull() ?: 1f).coerceAtLeast(0.01f)

        bars.forEachIndexed { i, v ->
            val h = chartH * (v / maxV) * 0.92f
            val x = i * (barW + gap)
            val active = highlightFrom >= 0 && i >= highlightFrom
            drawRoundRect(
                color = if (active) t.pri else t.card3,
                topLeft = Offset(x, chartH - h),
                size = Size(barW, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
            )
        }

        // 折线
        if (line.size == bars.size) {
            val maxL = (line.maxOrNull() ?: 1f).coerceAtLeast(0.01f)
            val pts = line.mapIndexed { i, v ->
                Offset(
                    i * (barW + gap) + barW / 2f,
                    chartH - chartH * (v / maxL) * 0.86f - 4.dp.toPx()
                )
            }
            pts.zipWithNext().forEach { (a, b) ->
                drawLine(t.warm, a, b, 1.6.dp.toPx(), StrokeCap.Round)
            }
            pts.forEach { drawCircle(t.warm, 2.2.dp.toPx(), it) }
        }

    }
}

/** 圆环进度（SOH / 适配度） */
@Composable
fun ProgressRing(
    progress: Float,
    size: Dp = 64.dp,
    stroke: Dp = 6.dp,
    color: Color = LocalTokens.current.pri,
    trackColor: Color = LocalTokens.current.card3,
    content: @Composable () -> Unit = {}
) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val sw = stroke.toPx()
            val inset = sw / 2
            drawArc(
                trackColor, 135f, 270f, false,
                topLeft = Offset(inset, inset),
                size = Size(this.size.width - sw, this.size.height - sw),
                style = Stroke(sw, cap = StrokeCap.Round)
            )
            drawArc(
                color, 135f, 270f * progress.coerceIn(0f, 1f), false,
                topLeft = Offset(inset, inset),
                size = Size(this.size.width - sw, this.size.height - sw),
                style = Stroke(sw, cap = StrokeCap.Round)
            )
        }
        content()
    }
}

/** 电量条 */
@Composable
fun BatteryBar(soc: Int, modifier: Modifier = Modifier) {
    val t = LocalTokens.current
    val color = when {
        soc <= 15 -> t.danger
        soc <= 30 -> t.warm
        else -> t.pri
    }
    Box(
        modifier = modifier
            .height(7.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(t.card3)
    ) {
        Box(
            Modifier
                .fillMaxWidth(soc / 100f)
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color)
        )
    }
}

/** 迷你地图（复用 CityMap，四套主题共用一张底图） */
@Composable
fun MiniMap(
    modifier: Modifier = Modifier,
    route: Boolean = true,
    labels: Boolean = false
) {
    val t = LocalTokens.current
    Canvas(modifier) {
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            // 等比铺满（cover），不足的部分居中裁掉，别把地图拉变形
            val scale = maxOf(size.width / 1280f, size.height / 640f)
            val dx = (size.width - 1280f * scale) / 2f
            val dy = (size.height - 640f * scale) / 2f
            native.translate(dx, dy)
            native.scale(scale, scale)
            CityMap.draw(native, t, scale = 1f, route = route, labels = labels)
            native.restore()
        }
    }
}

/**
 * 真实轨迹图。
 *
 * 有高德底图（[basemap]，已在 [AmapClient.staticMap] 里叠好轨迹线）就直接画图，
 * 没有就按经纬包围盒投影自己画线。两种情况都不画假路网 ——
 * 之前这里是 MiniMap 的自绘城市图，和用户真实位置毫无关系。
 */
@Composable
fun TrackMap(
    points: List<TrackPoint>,
    modifier: Modifier = Modifier,
    basemap: android.graphics.Bitmap? = null,
    emptyHint: String = "还没有骑行轨迹"
) {
    val t = LocalTokens.current
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(t.card)) {
        if (basemap != null) {
            androidx.compose.foundation.Image(
                bitmap = basemap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else if (points.size >= 2) {
            Canvas(Modifier.fillMaxSize()) {
                val b = com.yadea.kit.core.cloud.AmapClient.Bounds.of(points, 0.14)
                    ?: return@Canvas
                // 内缩一圈，别让线贴边被裁
                val pad = 18.dp.toPx()
                val w = size.width - pad * 2
                val h = size.height - pad * 2
                fun px(p: TrackPoint) = Offset(
                    pad + b.xOf(p.lon, 1000) / 1000f * w,
                    pad + b.yOf(p.lat, 1000) / 1000f * h
                )
                val path = Path()
                points.forEachIndexed { i, p ->
                    val o = px(p)
                    if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                }
                drawPath(
                    path, t.pri,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                // 起点绿、终点暖色
                drawCircle(Color(0xFF2ECC71), 4.5.dp.toPx(), px(points.first()))
                drawCircle(t.warm, 4.5.dp.toPx(), px(points.last()))
            }
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(emptyHint, color = t.dim, fontSize = 10.5.sp)
            }
        }
    }
}

@Composable
fun KeyValue(label: String, value: String, valueColor: Color = LocalTokens.current.text) {    Column {
        Text(label, color = LocalTokens.current.dim, fontSize = 9.5.sp)
        Text(value, color = valueColor, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LocalTokens.current.line))
}

@Composable
fun CenteredHint(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, color = LocalTokens.current.dim, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}
