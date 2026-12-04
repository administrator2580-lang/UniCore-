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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SystemSettings
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.DeepVioletCard
import com.example.ui.theme.DeepVioletGlow
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.LiveOrangeStart
import com.example.ui.theme.LiveRedEnd
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.OrangeFlame
import com.example.ui.theme.SilkscreenFontFamily
import com.example.ui.theme.SleekDarkBorder
import com.example.ui.theme.SleekDarkCard
import com.example.ui.theme.VioletAccent
import kotlinx.coroutines.delay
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
 * Sleek dark card (#13172A) with subtle 1.dp rgba(245,158,11,0.20) border and soft elevation.
 */
@Composable
fun GlowingBorderCard(
    modifier: Modifier = Modifier,
    useVioletBackdrop: Boolean = false,
    onClick: (() -> Unit)? = null,
    cornerRadius: Dp = 20.dp,
    borderColors: List<Color> = listOf(SleekDarkBorder, SleekDarkBorder),
    content: @Composable ColumnScope.() -> Unit
) {
    val isDarkBg = MaterialTheme.colorScheme.background == MidnightVoid
    val bgBrush = when {
        !isDarkBg && useVioletBackdrop -> Brush.verticalGradient(
            listOf(DeepVioletCard.copy(alpha = 0.94f), SleekDarkCard)
        )
        !isDarkBg -> Brush.verticalGradient(
            listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
        )
        useVioletBackdrop -> Brush.verticalGradient(
            listOf(Color(0xFF1A1735), SleekDarkCard)
        )
        else -> Brush.verticalGradient(
            listOf(SleekDarkCard, SleekDarkCard)
        )
    }

    val shape = RoundedCornerShape(cornerRadius)
    val effectiveBorderBrush = if (!isDarkBg && !useVioletBackdrop) {
        Brush.linearGradient(listOf(GoldGlow.copy(alpha = 0.24f), MaterialTheme.colorScheme.outlineVariant))
    } else if (borderColors.size >= 2) {
        Brush.linearGradient(borderColors)
    } else {
        Brush.linearGradient(listOf(SleekDarkBorder, SleekDarkBorder))
    }

    val baseMod = modifier
        .shadow(
            elevation = if (isDarkBg) 10.dp else 4.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.35f),
            spotColor = Color.Black.copy(alpha = 0.35f)
        )
        .clip(shape)
        .background(bgBrush)
        .border(
            width = 1.dp,
            brush = effectiveBorderBrush,
            shape = shape
        )
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

    Column(
        modifier = baseMod.padding(18.dp),
        content = content
    )
}

/**
 * Full-width sleek Progress Hero Card with a clean circular progress ring and clear stats
 * (sparkline intentionally removed per modern dashboard redesign).
 */
@Composable
fun OverallProgressHeroCard(
    title: String,
    percent: Int,
    subtitle: String? = null,
    summaryMetrics: List<Pair<String, String>> = emptyList(),
    modifier: Modifier = Modifier
) {
    val clamped = percent.coerceIn(0, 100)
    GlowingBorderCard(
        modifier = modifier.fillMaxWidth(),
        useVioletBackdrop = true,
        cornerRadius = 22.dp,
        borderColors = listOf(GoldGlow.copy(alpha = 0.26f), VioletAccent.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier.size(104.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(104.dp)) {
                    val strokeW = 10.dp.toPx()
                    val inset = strokeW / 2f + 2.dp.toPx()
                    val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)

                    drawArc(
                        color = Color.White.copy(alpha = 0.10f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )

                    val sweep = (clamped / 100f) * 360f
                    if (sweep > 0f) {
                        drawArc(
                            color = OrangeFlame.copy(alpha = 0.20f),
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeW + 5.dp.toPx(), cap = StrokeCap.Round)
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
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$clamped%",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 24.sp
                        ),
                        color = AmberSpark
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (summaryMetrics.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        summaryMetrics.forEach { (metricLabel, metricVal) ->
                            Surface(
                                color = Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.16f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = metricVal,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = AmberSpark,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = metricLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.74f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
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
    icon: ImageVector? = null,
    accentColor: Color = OrangeFlame,
    onClick: (() -> Unit)? = null
) {
    GlowingBorderCard(
        modifier = modifier,
        onClick = onClick,
        cornerRadius = 18.dp,
        borderColors = listOf(GoldGlow.copy(alpha = 0.20f), GoldGlow.copy(alpha = 0.20f))
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.14f))
                    .border(1.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
        Text(
            text = countText,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp
            ),
            color = accentColor,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

object UniCoreCreditsSession {
    var hasPlayedLoginTypewriter: Boolean = false
}

fun buildCreditsAnnotatedString(
    lines: List<String>,
    englishAccent: Color = AmberSpark,
    arabicAccent: Color = Color(0xFFE5E7EB)
): AnnotatedString {
    val joined = lines.joinToString("\n")
    return buildAnnotatedString {
        var idx = 0
        while (idx < joined.length) {
            val ch = joined[idx]
            if (ch == '\n') {
                append('\n')
                idx++
                continue
            }
            val isAsciiRun = ch.code in 0x20..0x7E
            val start = idx
            while (idx < joined.length && joined[idx] != '\n' && (joined[idx].code in 0x20..0x7E) == isAsciiRun) {
                idx++
            }
            val segment = joined.substring(start, idx)
            if (isAsciiRun) {
                withStyle(
                    SpanStyle(
                        fontFamily = SilkscreenFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = englishAccent,
                        fontSize = 11.sp
                    )
                ) {
                    append(segment)
                }
            } else {
                withStyle(
                    SpanStyle(
                        fontFamily = CairoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = arabicAccent,
                        fontSize = 11.sp
                    )
                ) {
                    append(segment)
                }
            }
        }
    }
}

@Composable
fun UniCoreCreditsBanner(
    settings: SystemSettings,
    placement: String,
    modifier: Modifier = Modifier,
    animateTypewriterOnce: Boolean = false
) {
    if (!settings.showsCreditsAt(placement)) return

    val lines = remember(
        settings.footerDevelopedBy,
        settings.footerPoweredBy,
        settings.footerDirectedBy
    ) {
        listOfNotNull(
            settings.footerDevelopedBy?.trim()?.takeIf { it.isNotBlank() },
            settings.footerPoweredBy?.trim()?.takeIf { it.isNotBlank() } ?: "Powered by UniCore",
            settings.footerDirectedBy?.trim()?.takeIf { it.isNotBlank() }
        )
    }
    if (lines.isEmpty()) return

    val fullText = remember(lines) { lines.joinToString("\n") }
    val shouldAnimate = animateTypewriterOnce &&
        settings.creditsTypewriterEnabled &&
        !UniCoreCreditsSession.hasPlayedLoginTypewriter

    var revealedCount by remember(fullText, shouldAnimate) {
        mutableIntStateOf(if (shouldAnimate) 0 else fullText.length)
    }
    var animationDone by remember(fullText, shouldAnimate) {
        mutableStateOf(!shouldAnimate)
    }

    LaunchedEffect(fullText, shouldAnimate) {
        if (shouldAnimate && !animationDone) {
            for (count in 1..fullText.length) {
                revealedCount = count
                delay(28L)
            }
            animationDone = true
            UniCoreCreditsSession.hasPlayedLoginTypewriter = true
        } else {
            revealedCount = fullText.length
            animationDone = true
        }
    }

    val visibleText = if (animationDone) fullText else fullText.take(revealedCount)
    val visibleLines = visibleText.split('\n')
    val styled = buildCreditsAnnotatedString(
        lines = visibleLines,
        englishAccent = if (MaterialTheme.colorScheme.background == MidnightVoid) AmberSpark else MaterialTheme.colorScheme.primary,
        arabicAccent = MaterialTheme.colorScheme.onSurfaceVariant
    )

    val cursorSuffix = if (!animationDone) " ▌" else ""

    Surface(
        color = if (MaterialTheme.colorScheme.background == MidnightVoid) {
            SleekDarkCard.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.18f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = buildAnnotatedString {
                append(styled)
                if (cursorSuffix.isNotEmpty()) {
                    withStyle(SpanStyle(color = OrangeFlame, fontWeight = FontWeight.Bold)) {
                        append(cursorSuffix)
                    }
                }
            },
            textAlign = TextAlign.Center,
            lineHeight = 18.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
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
