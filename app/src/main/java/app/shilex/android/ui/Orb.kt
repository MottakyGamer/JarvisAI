package app.shilex.android.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import app.shilex.android.assistant.Phase
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val Cyan = Color(0xFF00E5FF)
private val CyanDeep = Color(0xFF003B4A)
private val Gold = Color(0xFFFFB300)
private val GoldDeep = Color(0xFF5A3A00)
private val Steel = Color(0xFF7FA7B3)

/**
 * Iron Man-style Arc Reactor / JARVIS core HUD.
 * States: Off (static core), Connecting (fast radar scan), Listening (cyan pulse + voice ring),
 * Speaking (gold-cyan energy wave).
 */
@Composable
fun Orb(phase: Phase, modifier: Modifier = Modifier, level: Float = 0f) {
    val dark = isSystemInDarkTheme()
    val voice by animateFloatAsState(level.coerceIn(0f, 1f), spring(stiffness = Spring.StiffnessLow), label = "voice")
    val energy by animateFloatAsState(
        when (phase) {
            Phase.Off -> 0.08f
            Phase.Connecting -> 0.45f
            Phase.Listening -> 0.65f
            Phase.Speaking -> 1f
        },
        tween(500),
        label = "energy",
    )
    val reactor = rememberInfiniteTransition(label = "reactor")
    val tRaw = reactor.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(if (phase == Phase.Connecting) 2200 else 6000, easing = LinearEasing),
            RepeatMode.Restart,
        ),
        label = "t",
    ).value
    val pulseRaw = reactor.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "p",
    ).value
    val t = if (phase == Phase.Off) 0f else tRaw
    val pulse = if (phase == Phase.Listening || phase == Phase.Speaking) pulseRaw else 0f

    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f
        val coreR = r * 0.34f
        val innerR = r * 0.52f
        val midR = r * 0.68f
        val outerR = r * 0.84f
        val a = t * 360f
        val active = phase != Phase.Off
        val main = when (phase) {
            Phase.Speaking -> Gold
            else -> Cyan
        }
        val alt = when (phase) {
            Phase.Speaking -> Cyan
            Phase.Connecting -> Gold
            else -> Gold
        }

        // Outer glow
        drawCircle(
            Brush.radialGradient(
                listOf(
                    main.copy(alpha = if (active) 0.18f + 0.18f * energy + 0.20f * voice else 0.06f),
                    Color.Transparent,
                ),
                c, r,
            ),
            radius = r,
            center = c,
        )

        // Core
        drawCircle(
            Brush.radialGradient(
                listOf(
                    Color.White.copy(alpha = if (active) 0.90f else 0.25f),
                    main.copy(alpha = if (active) 0.95f else 0.25f),
                    (if (phase == Phase.Speaking) GoldDeep else CyanDeep).copy(alpha = if (active) 0.9f else 0.2f),
                    Color.Transparent,
                ),
                c, coreR * 1.3f,
            ),
            radius = coreR * (1f + 0.06f * voice + 0.04f * sin(pulse * PI.toFloat() * 2f)),
            center = c,
        )

        // Inner reactor ring
        drawCircle(
            color = main.copy(alpha = if (active) 0.75f else 0.20f),
            radius = innerR,
            center = c,
            style = Stroke(width = r * 0.025f),
        )

        // Segmented arc reactor ring
        val segCount = 18
        for (i in 0 until segCount) {
            val gap = if (i % 3 == 0) 10f else 5f
            val sweep = 20f - gap
            val start = a + i * (360f / segCount)
            val color = when {
                i % 6 == 0 -> alt.copy(alpha = if (active) 0.95f else 0.18f)
                i % 2 == 0 -> main.copy(alpha = if (active) 0.75f else 0.15f)
                else -> main.copy(alpha = if (active) 0.25f else 0.08f)
            }
            drawArc(
                color = color,
                startAngle = start,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(c.x - midR, c.y - midR),
                size = Size(midR * 2, midR * 2),
                style = Stroke(width = r * 0.055f, cap = StrokeCap.Butt),
            )
        }

        // Outer HUD ring
        drawCircle(
            color = Steel.copy(alpha = if (active) 0.35f else 0.12f),
            radius = outerR,
            center = c,
            style = Stroke(width = r * 0.012f),
        )

        // Radar ticks
        for (i in 0 until 36) {
            val angle = i * 10f
            val longTick = i % 3 == 0
            val len = if (longTick) r * 0.08f else r * 0.04f
            val rad = Math.toRadians(angle.toDouble())
            val x1 = c.x + cos(rad).toFloat() * (outerR - len)
            val y1 = c.y + sin(rad).toFloat() * (outerR - len)
            val x2 = c.x + cos(rad).toFloat() * outerR
            val y2 = c.y + sin(rad).toFloat() * outerR
            drawLine(
                color = (if (longTick) main else Steel).copy(alpha = if (active) 0.55f else 0.12f),
                start = Offset(x1, y1),
                end = Offset(x2, y2),
                strokeWidth = if (longTick) r * 0.012f else r * 0.007f,
                cap = StrokeCap.Round,
            )
        }

        if (phase == Phase.Connecting) {
            // Fast radar scan
            rotate(a * 2.2f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(Color.Transparent, Color.Transparent, main.copy(alpha = 0.0f), main.copy(alpha = 0.7f)),
                        c,
                    ),
                    startAngle = 0f,
                    sweepAngle = 100f,
                    useCenter = true,
                    topLeft = Offset(c.x - outerR, c.y - outerR),
                    size = Size(outerR * 2, outerR * 2),
                )
            }
            // rotating arc
            rotate(-a * 1.5f) {
                drawArc(
                    color = Gold.copy(alpha = 0.9f),
                    startAngle = 20f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(c.x - outerR, c.y - outerR),
                    size = Size(outerR * 2, outerR * 2),
                    style = Stroke(width = r * 0.018f, cap = StrokeCap.Round),
                )
            }
        }

        if (phase == Phase.Listening) {
            // Pulse ring
            val p = 1f + (pulse * 0.22f)
            drawCircle(
                color = Cyan.copy(alpha = (1f - pulse) * 0.35f),
                radius = innerR * p,
                center = c,
                style = Stroke(width = r * 0.015f),
            )
            // Voice reactive ring
            val vr = innerR * (1.05f + voice * 0.45f)
            drawCircle(
                color = Cyan.copy(alpha = 0.25f + voice * 0.55f),
                radius = vr,
                center = c,
                style = Stroke(width = r * (0.012f + voice * 0.02f)),
            )
            // Small waveform dots
            for (i in 0 until 24) {
                val ang = (i * 15f + a * 0.3f)
                val rad = Math.toRadians(ang.toDouble())
                val bump = 0.5f + 0.5f * sin((i * 0.7f + t * 18f).toDouble()).toFloat()
                val amp = r * 0.02f + r * 0.10f * voice * bump
                val rr = midR + amp
                val x = c.x + cos(rad).toFloat() * rr
                val y = c.y + sin(rad).toFloat() * rr
                drawCircle(
                    color = Cyan.copy(alpha = 0.35f + 0.55f * voice * bump),
                    radius = r * (0.008f + 0.01f * voice),
                    center = Offset(x, y),
                )
            }
        }

        if (phase == Phase.Speaking) {
            // Gold-cyan energy waves
            for (w in 0 until 3) {
                val wp = ((pulse + w / 3f) % 1f)
                val wr = coreR + (outerR - coreR) * wp
                drawCircle(
                    color = (if (w % 2 == 0) Gold else Cyan).copy(alpha = (1f - wp) * 0.35f),
                    radius = wr,
                    center = c,
                    style = Stroke(width = r * 0.018f),
                )
            }
            // rotating energy arcs
            rotate(a * 1.4f) {
                drawArc(
                    color = Gold.copy(alpha = 0.85f),
                    startAngle = 0f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = Offset(c.x - outerR, c.y - outerR),
                    size = Size(outerR * 2, outerR * 2),
                    style = Stroke(width = r * 0.02f, cap = StrokeCap.Round),
                )
            }
            rotate(-a * 1.1f) {
                drawArc(
                    color = Cyan.copy(alpha = 0.75f),
                    startAngle = 180f,
                    sweepAngle = 80f,
                    useCenter = false,
                    topLeft = Offset(c.x - innerR, c.y - innerR),
                    size = Size(innerR * 2, innerR * 2),
                    style = Stroke(width = r * 0.016f, cap = StrokeCap.Round),
                )
            }
        }

        // Center status dot
        drawCircle(
            color = when (phase) {
                Phase.Off -> Steel.copy(alpha = 0.35f)
                Phase.Connecting -> Gold
                Phase.Listening -> Cyan
                Phase.Speaking -> Gold
            },
            radius = r * 0.035f,
            center = c,
        )
    }
}
