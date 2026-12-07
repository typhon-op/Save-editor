package com.typhon.peseditor.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun StadiumBackdrop(accent: Color = Cyber.Cyan) {
    val transition = rememberInfiniteTransition(label = "stadium")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep"
    )
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(
            Brush.verticalGradient(
                listOf(Cyber.Background, Cyber.BackgroundAlt, Color(0xFF04060A))
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(w * (0.2f + 0.6f * sweep), -h * 0.15f),
                radius = w * 0.7f
            ),
            radius = w * 0.7f,
            center = Offset(w * (0.2f + 0.6f * sweep), -h * 0.15f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Cyber.Purple.copy(alpha = 0.12f), Color.Transparent),
                center = Offset(w * 0.9f, h * 1.05f),
                radius = w * 0.55f
            ),
            radius = w * 0.55f,
            center = Offset(w * 0.9f, h * 1.05f)
        )
        // Pitch geometry
        val line = Color(0xFF12202E)
        val cx = w * 0.62f
        val cy = h * 0.55f
        val r = min(w, h) * 0.36f
        drawCircle(line.copy(alpha = 0.55f), radius = r, center = Offset(cx, cy), style = Stroke(1.5f))
        drawLine(line.copy(alpha = 0.5f), Offset(cx - r * 1.9f, cy), Offset(cx + r * 1.9f, cy), 1.5f)
        drawCircle(line.copy(alpha = 0.5f), radius = 4f, center = Offset(cx, cy))
        // Goal boxes
        drawRect(
            line.copy(alpha = 0.45f),
            topLeft = Offset(cx - r * 1.9f, cy - r * 0.55f),
            size = androidx.compose.ui.geometry.Size(r * 0.5f, r * 1.1f),
            style = Stroke(1.2f)
        )
        drawRect(
            line.copy(alpha = 0.45f),
            topLeft = Offset(cx + r * 1.4f, cy - r * 0.55f),
            size = androidx.compose.ui.geometry.Size(r * 0.5f, r * 1.1f),
            style = Stroke(1.2f)
        )
        // Scanline accent
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, accent.copy(alpha = 0.25f), Color.Transparent)
            ),
            start = Offset(0f, h * sweep),
            end = Offset(w, h * sweep),
            strokeWidth = 1.5f
        )
    }
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    accent: Color = Cyber.Cyan,
    glow: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Cyber.Panel.copy(alpha = 0.94f), Cyber.Surface.copy(alpha = 0.88f))
                )
            )
            .border(1.dp, if (glow) accent.copy(alpha = 0.55f) else Cyber.Border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        content = content
    )
}

@Composable
fun SectionHeader(title: String, subtitle: String? = null, accent: Color = Cyber.Cyan, trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(width = 4.dp, height = 22.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Brush.verticalGradient(listOf(accent, Cyber.Purple)))
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title.uppercase(), style = MaterialTheme.typography.labelLarge, color = Cyber.Text)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Cyber.TextMuted)
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun NeonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Cyber.Cyan,
    enabled: Boolean = true,
    filled: Boolean = false
) {
    val alpha = if (enabled) 1f else 0.35f
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (filled) Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.20f), accent.copy(alpha = 0.08f))
                ) else Brush.verticalGradient(listOf(Cyber.PanelHigh, Cyber.Surface))
            )
            .border(1.dp, accent.copy(alpha = alpha * 0.8f), RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
            color = if (enabled) accent else Cyber.TextFaint
        )
    }
}

@Composable
fun Chip(text: String, selected: Boolean, accent: Color = Cyber.Cyan, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) accent.copy(alpha = 0.16f) else Cyber.Panel)
            .border(1.dp, if (selected) accent.copy(alpha = 0.7f) else Cyber.Border, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) accent else Cyber.TextMuted
        )
    }
}

@Composable
fun StatBar(label: String, value: Int, max: Int = 127, accent: Color = Cyber.Cyan, editable: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = Cyber.TextMuted,
            modifier = Modifier.width(120.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            Modifier
                .weight(1f)
                .height(7.dp)
                .clip(RoundedCornerShape(50))
                .background(Cyber.PanelHigh)
        ) {
            Box(
                Modifier
                    .fillMaxWidth((value.toFloat() / max).coerceIn(0.02f, 1f))
                    .height(7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                accent.copy(alpha = 0.85f),
                                Cyber.Purple.copy(alpha = 0.9f)
                            )
                        )
                    )
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            value.toString(),
            style = NumberStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = if (value >= 90) Cyber.Lime else Cyber.Text,
            modifier = Modifier.width(30.dp)
        )
    }
}

@Composable
fun RadarChart(
    values: List<Pair<String, Int>>,
    modifier: Modifier = Modifier,
    accent: Color = Cyber.Cyan
) {
    if (values.isEmpty()) return
    Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width, size.height) * 0.42f
        val count = values.size
        fun point(index: Int, scale: Float): Offset {
            val angle = (-Math.PI / 2 + 2 * Math.PI * index / count).toFloat()
            return Offset(
                center.x + cos(angle) * radius * scale,
                center.y + sin(angle) * radius * scale
            )
        }
        for (ring in 1..4) {
            val path = Path()
            for (i in 0 until count) {
                val p = point(i, ring / 4f)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.close()
            drawPath(path, Cyber.Border.copy(alpha = 0.6f), style = Stroke(1f))
        }
        for (i in 0 until count) {
            drawLine(Cyber.Border.copy(alpha = 0.5f), center, point(i, 1f), 1f)
        }
        val shape = Path()
        values.forEachIndexed { i, (_, v) ->
            val p = point(i, (v / 127f).coerceIn(0.05f, 1f))
            if (i == 0) shape.moveTo(p.x, p.y) else shape.lineTo(p.x, p.y)
        }
        shape.close()
        drawPath(shape, Brush.radialGradient(listOf(accent.copy(alpha = 0.55f), Cyber.Purple.copy(alpha = 0.25f)), center, radius))
        drawPath(shape, accent, style = Stroke(2f))
        values.forEachIndexed { i, _ ->
            val p = point(i, (values[i].second / 127f).coerceIn(0.05f, 1f))
            drawCircle(accent, radius = 3f, center = p)
        }
        drawPoints(
            values.mapIndexed { i, _ -> point(i, 1.06f) },
            PointMode.Points,
            Color.Transparent,
            strokeWidth = 1f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun PlayerBadge(initials: String, overall: Int, accent: Color = Cyber.Cyan, size: Int = 54) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size.dp)) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.30f), Cyber.Purple.copy(alpha = 0.25f), Cyber.Panel)
                    )
                )
                .border(1.dp, accent.copy(alpha = 0.5f), CircleShape)
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                initials.take(2).uppercase(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                color = Cyber.Text
            )
            Text(
                overall.toString(),
                style = NumberStyle.copy(fontSize = 10.sp),
                color = accent
            )
        }
    }
}

@Composable
fun Metric(label: String, value: String, accent: Color = Cyber.Cyan, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Cyber.Panel.copy(alpha = 0.7f))
            .border(1.dp, Cyber.Border, RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Cyber.TextFaint)
        Spacer(Modifier.height(4.dp))
        Text(value, style = NumberStyle.copy(fontSize = 18.sp), color = accent)
    }
}

@Composable
fun Divider(alpha: Float = 0.6f) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Cyber.Border.copy(alpha = alpha))
    )
}

@Composable
fun EmptyState(title: String, body: String, action: (@Composable () -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = Cyber.Text)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Cyber.TextMuted)
        if (action != null) {
            Spacer(Modifier.height(18.dp))
            action()
        }
    }
}
