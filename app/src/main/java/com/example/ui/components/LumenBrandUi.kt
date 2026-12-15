package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LumenEmerald
import kotlin.math.PI
import kotlin.math.sin

/**
 * Animated circular Lumen AI emblem featuring a breathing emerald glow and
 * a gently floating faceted crystal star inside a deep obsidian backdrop.
 */
@Composable
fun AnimatedLumenLogo(
    size: Dp,
    modifier: Modifier = Modifier,
    showBorder: Boolean = true
) {
    val infinite = rememberInfiniteTransition(label = "lumen_logo_inner")
    val motionPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "logo_motion"
    )

    val borderWidth = if (size >= 60.dp) 1.5.dp else 1.dp
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val minDim = this.size.minDimension
            val cx = w / 2f
            val cy = h / 2f

            // Deep obsidian-emerald backdrop
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF103F30),
                        Color(0xFF072118),
                        Color(0xFF03110C)
                    ),
                    center = Offset(cx, cy * 0.92f),
                    radius = minDim * 0.56f
                ),
                radius = minDim / 2f
            )

            // Subtle ambient emerald halo behind the crystal star
            val glowAlpha = 0.22f + 0.08f * sin(motionPhase.toDouble()).toFloat()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF34D399).copy(alpha = glowAlpha),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = minDim * 0.44f
                ),
                radius = minDim * 0.44f,
                center = Offset(cx, cy)
            )

            // Gentle float and tilt for the crystal star
            val bobY = sin(motionPhase.toDouble()).toFloat() * (minDim * 0.028f)
            val starAngle = sin(motionPhase.toDouble()).toFloat() * 3.8f
            val starCx = cx
            val starCy = cy + bobY
            val starR = minDim * 0.31f

            withTransform({
                rotate(degrees = starAngle, pivot = Offset(starCx, starCy))
            }) {
                // Upward emerald triangle
                val upTri = Path().apply {
                    moveTo(starCx, starCy - starR)
                    lineTo(starCx + starR * 0.866f, starCy + starR * 0.5f)
                    lineTo(starCx - starR * 0.866f, starCy + starR * 0.5f)
                    close()
                }
                drawPath(
                    path = upTri,
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF6EE7B7), Color(0xFF10A37F)),
                        start = Offset(starCx, starCy - starR),
                        end = Offset(starCx + starR * 0.7f, starCy + starR * 0.5f)
                    )
                )

                // Downward emerald triangle
                val downTri = Path().apply {
                    moveTo(starCx, starCy + starR)
                    lineTo(starCx + starR * 0.866f, starCy - starR * 0.5f)
                    lineTo(starCx - starR * 0.866f, starCy - starR * 0.5f)
                    close()
                }
                drawPath(
                    path = downTri,
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFFA7F3D0), Color(0xFF0E7C61)),
                        start = Offset(starCx - starR * 0.5f, starCy - starR * 0.5f),
                        end = Offset(starCx + starR * 0.5f, starCy + starR)
                    )
                )

                // Inner crystal facet diamond for 3D gem depth
                val innerR = starR * 0.52f
                val innerDiamond = Path().apply {
                    moveTo(starCx, starCy - innerR)
                    lineTo(starCx + innerR * 0.86f, starCy)
                    lineTo(starCx, starCy + innerR)
                    lineTo(starCx - innerR * 0.86f, starCy)
                    close()
                }
                drawPath(
                    path = innerDiamond,
                    color = Color(0xFFECFDF5).copy(alpha = 0.44f)
                )
                drawPath(
                    path = upTri,
                    color = Color(0xFF064E3B).copy(alpha = 0.50f),
                    style = Stroke(width = (minDim * 0.018f).coerceAtLeast(1f))
                )
                drawPath(
                    path = downTri,
                    color = Color(0xFF064E3B).copy(alpha = 0.50f),
                    style = Stroke(width = (minDim * 0.018f).coerceAtLeast(1f))
                )
            }

            if (showBorder) {
                drawCircle(
                    color = LumenEmerald.copy(alpha = 0.65f),
                    radius = minDim / 2f - borderWidth.toPx() / 2f,
                    style = Stroke(width = borderWidth.toPx())
                )
            }
        }
    }
}
