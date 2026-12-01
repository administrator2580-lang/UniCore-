package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.DeepVioletCard
import com.example.ui.theme.DeepVioletGlow
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.LiveOrangeStart
import com.example.ui.theme.LiveRedEnd
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.OrangeFlame
import com.example.ui.theme.VioletAccent
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom Canvas emblem matching 57963.png:
 * Golden graduation cap + tassel + glowing interconnected hexagon node core.
 */
@Composable
fun UniCoreBrandEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
    showOuterHalo: Boolean = true
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h * 0.57f

        if (showOuterHalo) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        GoldGlow.copy(alpha = 0.24f),
                        OrangeFlame.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(cx, h * 0.50f),
                    radius = w * 0.52f
                ),
                radius = w * 0.52f,
                center = Offset(cx, h * 0.50f)
            )
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        GoldGlow.copy(alpha = 0.85f),
                        AmberSpark.copy(alpha = 0.45f),
                        OrangeFlame.copy(alpha = 0.22f),
                        GoldGlow.copy(alpha = 0.85f)
                    )
                ),
                radius = w * 0.45f,
                center = Offset(cx, h * 0.50f),
                style = Stroke(width = w * 0.022f)
            )
        }

        // Graduation cap mortarboard diamond
        val capGrad = Brush.linearGradient(
            colors = listOf(AmberSpark, GoldGlow, OrangeFlame),
            start = Offset(cx - w * 0.28f, h * 0.14f),
            end = Offset(cx + w * 0.28f, h * 0.38f)
        )
        val capPath = Path().apply {
            moveTo(cx, h * 0.14f)
            lineTo(cx + w * 0.30f, h * 0.28f)
            lineTo(cx, h * 0.39f)
            lineTo(cx - w * 0.30f, h * 0.28f)
            close()
        }
        drawPath(capPath, brush = capGrad)

        // Chevron base under cap
        val archPath = Path().apply {
            moveTo(cx, h * 0.34f)
            lineTo(cx + w * 0.17f, h * 0.42f)
            lineTo(cx + w * 0.17f, h * 0.49f)
            lineTo(cx, h * 0.415f)
            lineTo(cx - w * 0.17f, h * 0.49f)
            lineTo(cx - w * 0.17f, h * 0.42f)
            close()
        }
        drawPath(archPath, color = GoldGlow)

        // Left hanging tassel
        val tasselX = cx - w * 0.20f
        drawLine(
            color = AmberSpark,
            start = Offset(tasselX, h * 0.31f),
            end = Offset(tasselX, h * 0.46f),
            strokeWidth = w * 0.024f,
            cap = StrokeCap.Round
        )
        val tasselTip = Path().apply {
            moveTo(tasselX - w * 0.026f, h * 0.46f)
            lineTo(tasselX + w * 0.026f, h * 0.46f)
            lineTo(tasselX + w * 0.036f, h * 0.56f)
            lineTo(tasselX - w * 0.036f, h * 0.56f)
            close()
        }
        drawPath(tasselTip, color = GoldGlow)

        // Hexagon neural network core
        val hexR = w * 0.175f
        val nodes = (0 until 6).map { idx ->
            val angle = Math.toRadians((-90 + idx * 60).toDouble())
            Offset(
                cx + (hexR * cos(angle)).toFloat(),
                cy + (hexR * sin(angle)).toFloat()
            )
        }
        val centerNode = Offset(cx, cy)

        for (i in nodes.indices) {
            val a = nodes[i]
            val b = nodes[(i + 1) % nodes.size]
            drawLine(
                color = GoldGlow.copy(alpha = 0.92f),
                start = a,
                end = b,
                strokeWidth = w * 0.018f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = AmberSpark.copy(alpha = 0.85f),
                start = centerNode,
                end = a,
                strokeWidth = w * 0.016f,
                cap = StrokeCap.Round
            )
        }
        // Cross triangle connections
        drawLine(AmberSpark.copy(alpha = 0.55f), nodes[0], nodes[2], strokeWidth = w * 0.012f)
        drawLine(AmberSpark.copy(alpha = 0.55f), nodes[2], nodes[4], strokeWidth = w * 0.012f)
        drawLine(AmberSpark.copy(alpha = 0.55f), nodes[4], nodes[0], strokeWidth = w * 0.012f)
        drawLine(GoldGlow.copy(alpha = 0.55f), nodes[1], nodes[3], strokeWidth = w * 0.012f)
        drawLine(GoldGlow.copy(alpha = 0.55f), nodes[3], nodes[5], strokeWidth = w * 0.012f)
        drawLine(GoldGlow.copy(alpha = 0.55f), nodes[5], nodes[1], strokeWidth = w * 0.012f)

        nodes.forEach { pt ->
            drawCircle(color = AmberSpark, radius = w * 0.025f, center = pt)
        }
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, AmberSpark, GoldGlow.copy(alpha = 0f)),
                center = centerNode,
                radius = w * 0.075f
            ),
            radius = w * 0.075f,
            center = centerNode
        )
        drawCircle(color = Color.White, radius = w * 0.026f, center = centerNode)
    }
}

@Composable
fun UniCoreWordmark(
    fontSize: TextUnit = 21.sp,
    showTagline: Boolean = false
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        brush = Brush.linearGradient(listOf(AmberSpark, GoldGlow, OrangeFlame)),
                        fontWeight = FontWeight.ExtraBold
                    )
                ) {
                    append("Uni")
                }
                withStyle(
                    SpanStyle(
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.ExtraBold
                    )
                ) {
                    append("Core")
                }
            },
            fontSize = fontSize,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (showTagline) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "LEARN  •  GROW  •  ACHIEVE",
                style = MaterialTheme.typography.labelMedium.copy(
                    letterSpacing = 2.4.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = AmberSpark.copy(alpha = 0.9f)
            )
        }
    }
}

/**
 * Elevated midnight/violet card with glowing gold-to-orange or purple-to-gold rim.
 */
@Composable
fun GlowingBorderCard(
    modifier: Modifier = Modifier,
    useVioletBackdrop: Boolean = false,
    onClick: (() -> Unit)? = null,
    cornerRadius: Dp = 22.dp,
    borderColors: List<Color> = listOf(GoldGlow.copy(alpha = 0.85f), OrangeFlame.copy(alpha = 0.72f)),
    content: @Composable ColumnScope.() -> Unit
) {
    val isDarkBg = MaterialTheme.colorScheme.background == MidnightVoid
    val bgBrush = when {
        !isDarkBg && useVioletBackdrop -> Brush.verticalGradient(
            listOf(DeepVioletGlow.copy(alpha = 0.95f), DeepVioletCard)
        )
        !isDarkBg -> Brush.verticalGradient(
            listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
        )
        useVioletBackdrop -> Brush.verticalGradient(
            listOf(DeepVioletGlow.copy(alpha = 0.92f), DeepVioletCard.copy(alpha = 0.96f), MidnightIndigo)
        )
        else -> Brush.verticalGradient(
            listOf(ElevatedSlate.copy(alpha = 0.96f), MidnightIndigo)
        )
    }

    val shape = RoundedCornerShape(cornerRadius)
    val baseMod = modifier
        .clip(shape)
        .background(bgBrush)
        .border(
            width = 1.25.dp,
            brush = Brush.linearGradient(borderColors),
            shape = shape
        )
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

    Column(
        modifier = baseMod.padding(16.dp),
        content = content
    )
}

/**
 * Left hero card in 57955.jpg: Deep violet surface, glowing gold/orange circular progress ring
 * with percentage inside + mini upward trend line chart beside it.
 */
@Composable
fun CircularProgressWithTrendCard(
    title: String,
    percent: Int,
    trendPoints: List<Float>,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    val clamped = percent.coerceIn(0, 100)
    GlowingBorderCard(
        modifier = modifier,
        useVioletBackdrop = true,
        borderColors = listOf(VioletAccent.copy(alpha = 0.85f), GoldGlow.copy(alpha = 0.75f))
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier.size(96.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(96.dp)) {
                    val strokeW = 10.dp.toPx()
                    val inset = strokeW / 2f + 2.dp.toPx()
                    val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)

                    drawArc(
                        color = Color.White.copy(alpha = 0.14f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )

                    val sweep = (clamped / 100f) * 360f
                    if (sweep > 0f) {
                        // Outer soft glow halo
                        drawArc(
                            color = OrangeFlame.copy(alpha = 0.25f),
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeW + 6.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(AmberSpark, GoldGlow, OrangeFlame, AmberSpark)
                            ),
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                }
                Text(
                    text = "$clamped%",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp
                    ),
                    color = OrangeFlame
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Mini trend sparkline matching 57955.jpg
            val pts = if (trendPoints.size >= 2) trendPoints else listOf(0.25f, 0.55f, 0.42f, 0.85f)
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
            ) {
                val padX = 6.dp.toPx()
                val padY = 8.dp.toPx()
                val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                val usableH = (size.height - padY * 2).coerceAtLeast(1f)
                val coords = pts.mapIndexed { idx, value ->
                    val x = padX + (idx.toFloat() / (pts.size - 1).coerceAtLeast(1)) * usableW
                    val y = padY + (1f - value.coerceIn(0f, 1f)) * usableH
                    Offset(x, y)
                }
                val linePath = Path().apply {
                    coords.forEachIndexed { idx, pt ->
                        if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                }
                drawPath(
                    path = linePath,
                    brush = Brush.horizontalGradient(listOf(OrangeFlame, AmberSpark)),
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                coords.forEach { pt ->
                    drawCircle(color = OrangeFlame, radius = 3.5.dp.toPx(), center = pt)
                    drawCircle(color = DeepVioletCard, radius = 1.6.dp.toPx(), center = pt)
                }
            }
        }
    }
}

@Composable
fun CounterGlowCard(
    label: String,
    countText: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    GlowingBorderCard(
        modifier = modifier,
        onClick = onClick,
        cornerRadius = 18.dp,
        borderColors = listOf(GoldGlow.copy(alpha = 0.85f), OrangeFlame.copy(alpha = 0.78f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = countText,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = OrangeFlame
        )
    }
}

@Composable
fun LivePulsePill(
    label: String,
    isLive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val brush = if (isLive) {
        Brush.horizontalGradient(listOf(LiveOrangeStart, LiveRedEnd))
    } else {
        Brush.horizontalGradient(listOf(DeepVioletGlow, ElevatedSlate))
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(brush)
            .drawBehind {
                if (isLive) {
                    drawRoundRect(
                        color = LiveOrangeStart.copy(alpha = 0.25f),
                        size = size
                    )
                }
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (isLive) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = Color.White
            )
        }
    }
}

@Composable
fun GoldStopwatchIcon(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h * 0.56f
        val r = w * 0.34f

        // Glow behind stopwatch
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(GoldGlow.copy(alpha = 0.35f), Color.Transparent),
                center = Offset(cx, cy),
                radius = w * 0.48f
            ),
            radius = w * 0.48f,
            center = Offset(cx, cy)
        )

        // Top crown button
        drawRoundRect(
            color = AmberSpark,
            topLeft = Offset(cx - w * 0.08f, h * 0.08f),
            size = Size(w * 0.16f, h * 0.09f)
        )
        drawLine(
            color = GoldGlow,
            start = Offset(cx, h * 0.17f),
            end = Offset(cx, cy - r),
            strokeWidth = w * 0.055f
        )

        // Outer metallic ring
        drawCircle(
            brush = Brush.linearGradient(listOf(AmberSpark, GoldGlow, OrangeFlame)),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = w * 0.08f)
        )
        drawCircle(
            color = DeepVioletCard.copy(alpha = 0.82f),
            radius = r - w * 0.04f,
            center = Offset(cx, cy)
        )
        // Hands
        drawLine(
            color = AmberSpark,
            start = Offset(cx, cy),
            end = Offset(cx, cy - r * 0.55f),
            strokeWidth = w * 0.048f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = OrangeFlame,
            start = Offset(cx, cy),
            end = Offset(cx + r * 0.45f, cy + r * 0.25f),
            strokeWidth = w * 0.048f,
            cap = StrokeCap.Round
        )
        drawCircle(color = Color.White, radius = w * 0.04f, center = Offset(cx, cy))
    }
}

@Composable
fun SmallCircularProgressRing(
    percent: Int,
    size: Dp = 44.dp,
    isWarning: Boolean = false
) {
    val clamped = percent.coerceIn(0, 100)
    val accentStart = if (isWarning) LiveRedEnd else AmberSpark
    val accentEnd = if (isWarning) OrangeFlame else GoldGlow
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val strokeW = 4.5.dp.toPx()
            val inset = strokeW / 2f + 1.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2f, this.size.height - inset * 2f)
            drawArc(
                color = Color.White.copy(alpha = 0.15f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.linearGradient(listOf(accentStart, accentEnd)),
                startAngle = -90f,
                sweepAngle = (clamped / 100f) * 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }
        Text(
            text = "$clamped%",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            ),
            color = if (isWarning) LiveOrangeStart else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun TopBarCircularIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = ElevatedSlate.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, VioletAccent.copy(alpha = 0.35f)),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                content()
            }
        }
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(LiveRedEnd)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }
        }
    }
}
