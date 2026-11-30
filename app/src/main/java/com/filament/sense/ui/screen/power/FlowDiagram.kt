package com.filament.sense.ui.screen.power

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.filament.sense.domain.model.PowerStatus

private val NODE = 48.dp
private val RING = 104.dp
private val SIDE = 84.dp
private val ROW = 100.dp

/**
 * Energy flow: sources (left) → station ring with the charge → outputs (right). Lines that carry
 * power have moving dots, available ones are solid, absent ones dashed.
 */
@Composable
internal fun FlowDiagram(s: PowerStatus, modifier: Modifier = Modifier) {
    val accent = if (s.onBattery) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    val inColor = MaterialTheme.colorScheme.secondary
    val idle = MaterialTheme.colorScheme.outline
    val flowing = s.fresh && s.inWatts + s.outWatts > 0
    // No endless animation (and redraws) while nothing flows.
    val phase by if (flowing) {
        rememberInfiniteTransition(label = "flow").animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "phase",
        )
    } else remember { mutableFloatStateOf(0f) }

    Box(modifier.fillMaxWidth().height(ROW * 2)) {
        Canvas(Modifier.fillMaxSize()) {
            val rows = listOf(NODE.toPx() / 2 + 4.dp.toPx(), ROW.toPx() + NODE.toPx() / 2 + 4.dp.toPx())
            val center = Offset(size.width / 2, size.height / 2)
            val r = RING.toPx() / 2
            val xL = SIDE.toPx() / 2 + NODE.toPx() / 2
            val xR = size.width - xL
            val dy = 16.dp.toPx()
            fun port(left: Boolean, row: Int) =
                Offset(center.x + (if (left) -r else r) * 0.96f, center.y + (if (row == 0) -dy else dy))
            link(Offset(xL, rows[0]), port(true, 0), s.acInWatts, s.gridPresent, inColor, idle, phase, s.fresh)
            link(Offset(xL, rows[1]), port(true, 1), s.dcInWatts, s.dcInWatts > 0, inColor, idle, phase, s.fresh)
            link(port(false, 0), Offset(xR, rows[0]), s.acOutWatts, s.acOn, accent, idle, phase, s.fresh)
            link(port(false, 1), Offset(xR, rows[1]), s.dcOutWatts, s.dcOn, accent, idle, phase, s.fresh)

            val w = 10.dp.toPx()
            val topLeft = Offset(center.x - r + w / 2, center.y - r + w / 2)
            val arc = Size(2 * r - w, 2 * r - w)
            drawArc(idle.copy(alpha = 0.25f), -90f, 360f, false, topLeft, arc, style = Stroke(w))
            drawArc(
                accent, -90f, 360f * s.socPercent / 100f, false, topLeft, arc,
                style = Stroke(w, cap = StrokeCap.Round),
            )
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${s.socPercent} %", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                when {
                    s.onBattery -> "розряд"
                    s.charging -> "заряд"
                    s.gridPresent -> "готова"
                    else -> "батарея"
                },
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        NodeColumn(Modifier.align(Alignment.CenterStart)) {
            FlowNode("⚡", "Мережа", s.acInWatts, s.gridPresent, inColor)
            FlowNode("☀️", "Сонце", s.dcInWatts, s.dcInWatts > 0, inColor)
        }
        NodeColumn(Modifier.align(Alignment.CenterEnd)) {
            FlowNode("🔌", "AC", s.acOutWatts, s.acOn, accent)
            FlowNode("🔋", "DC", s.dcOutWatts, s.dcOn, accent)
        }
    }
}

private fun DrawScope.link(
    from: Offset, to: Offset, watts: Int, available: Boolean, color: Color, idle: Color, phase: Float, fresh: Boolean,
) {
    val mid = (from.x + to.x) / 2
    val path = Path().apply {
        moveTo(from.x, from.y)
        cubicTo(mid, from.y, mid, to.y, to.x, to.y)
    }
    val active = fresh && watts > 0
    val dash = if (available) null else PathEffect.dashPathEffect(floatArrayOf(8f, 12f))
    val tint = if (active) color.copy(alpha = 0.45f) else if (available) color.copy(alpha = 0.3f) else idle.copy(alpha = 0.35f)
    drawPath(path, tint, style = Stroke(if (active) 4.dp.toPx() else 2.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
    if (!active) return
    repeat(3) { i ->
        val t = (phase + i / 3f) % 1f
        val u = 1 - t
        val x = u * u * u * from.x + 3 * u * t * mid + t * t * t * to.x
        val y = (u * u * u + 3 * u * u * t) * from.y + (3 * u * t * t + t * t * t) * to.y
        drawCircle(color, 4.dp.toPx(), Offset(x, y))
    }
}

@Composable
private fun NodeColumn(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.width(SIDE).fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
private fun FlowNode(icon: String, label: String, watts: Int, available: Boolean, color: Color) {
    Column(
        Modifier.width(SIDE).height(ROW).alpha(if (available) 1f else 0.5f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        Box(Modifier.height(NODE + 8.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(NODE).background(color.copy(alpha = if (available) 0.22f else 0.1f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text(icon, fontSize = 20.sp) }
        }
        Text("$watts Вт", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp)
        Text(label, fontSize = 11.sp, lineHeight = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
