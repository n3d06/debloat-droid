package io.github.n3d06.debloatdroid.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * Takes over from the system splash screen: the same logo, in the same place and size.
 *
 * @param animate false while the splash screen still covers this one, so both show the same picture
 */
@Composable
fun LoadingScreen(@StringRes message: Int, animate: Boolean) {
    // A quick connection shows no text at all.
    var showMessage by remember { mutableStateOf(false) }
    LaunchedEffect(animate) {
        if (animate) {
            delay(500)
            showMessage = true
        }
    }
    val messageAlpha by animateFloatAsState(if (showMessage) 1f else 0f, tween(300), label = "message")

    Surface(Modifier.fillMaxSize()) {
        Box(contentAlignment = Alignment.Center) {
            Logo(animate, Modifier.size(SPLASH_ICON_SIZE))
            Text(
                stringResource(message),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 220.dp, start = 24.dp, end = 24.dp)
                    .graphicsLayer { alpha = messageAlpha }
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** What Android uses for a splash icon without a background. */
private val SPLASH_ICON_SIZE = 288.dp

// Same geometry as ic_launcher_foreground.xml, on its 108 unit grid
private val LOGO_GREEN = Color(0xFF3DDC84)
private const val HEAD = "M37,51.5 a0.8,0.8 0 0 1 -0.8,-0.8 a17.8,17.8 0 0 1 35.6,0 a0.8,0.8 0 0 1 -0.8,0.8 z"
private const val CAN = "M37,54 h34 a0.8,0.8 0 0 1 0.8,0.9 l-2.3,19.9 a3.6,3.6 0 0 1 -3.6,3.2 h-23.8 " +
    "a3.6,3.6 0 0 1 -3.6,-3.2 l-2.3,-19.9 a0.8,0.8 0 0 1 0.8,-0.9 z"
private val eyes = listOf(46.5f, 61.5f)
private val ribs = listOf(46.8f, 54f, 61.2f)

/** The robot blinks while the ribs of its can shrink and grow in a wave. */
@Composable
private fun Logo(animate: Boolean, modifier: Modifier) {
    // Read only while drawing, so a frame costs no recomposition.
    val time = if (animate) {
        rememberInfiniteTransition(label = "logo").animateFloat(
            0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "time",
        )
    } else {
        remember { mutableStateOf(0f) }
    }
    val body = remember { listOf(HEAD, CAN).map { PathParser().parsePathString(it).toPath() } }
    val hole = MaterialTheme.colorScheme.surface
    Canvas(modifier) {
        scale(size.width / 108f, pivot = Offset.Zero) {
            drawLine(LOGO_GREEN, Offset(46.4f, 36.6f), Offset(42f, 29.2f), 2.3f, StrokeCap.Round)
            drawLine(LOGO_GREEN, Offset(61.6f, 36.6f), Offset(66f, 29.2f), 2.3f, StrokeCap.Round)
            body.forEach { drawPath(it, LOGO_GREEN) }
            val eyeHeight = 4f * (1f - 0.85f * bump((time.value - 0.7f) / 0.15f))
            eyes.forEach { drawOval(hole, Offset(it - 2f, 43.6f - eyeHeight / 2), Size(4f, eyeHeight)) }
            ribs.forEachIndexed { index, x ->
                val height = 13f * (1f - 0.55f * bump((time.value - index * 0.12f) / 0.5f))
                drawRoundRect(hole, Offset(x - 1.3f, 66f - height / 2), Size(2.6f, height), CornerRadius(1.3f))
            }
        }
    }
}

/** Rises smoothly from 0 to 1 and back while [x] goes from 0 to 1; 0 elsewhere. */
private fun bump(x: Float): Float {
    if (x <= 0f || x >= 1f) return 0f
    val wave = sin(PI * x).toFloat()
    return wave * wave
}
