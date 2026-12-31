package io.github.n3d06.saca.ui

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
import androidx.compose.ui.graphics.graphicsLayer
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

private class Tile(val color: Color, val centerX: Float, val centerY: Float)

// Same geometry as ic_launcher_foreground.xml, on its 108 unit grid
private val tiles = listOf(
    Tile(Color(0xFF4285F4), 42.5f, 42.5f),
    Tile(Color(0xFFEA4335), 65.5f, 42.5f),
    Tile(Color(0xFF34A853), 42.5f, 65.5f),
    Tile(Color(0xFFFBBC04), 65.5f, 65.5f),
)
private const val RED = 1

/** The four tiles breathe in a wave while the red one opens to a tile and closes to a minus sign. */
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
    Canvas(modifier) {
        val unit = size.width / 108f
        tiles.forEachIndexed { index, tile ->
            val scale = 1f - 0.2f * bump((time.value - index * 0.09f) / 0.5f)
            val open = if (index == RED) bump((time.value - 0.25f) / 0.7f) else 1f
            val width = 19f * scale
            val height = (8f + 11f * open) * scale
            drawRoundRect(
                color = tile.color,
                topLeft = Offset((tile.centerX - width / 2) * unit, (tile.centerY - height / 2) * unit),
                size = Size(width * unit, height * unit),
                cornerRadius = CornerRadius((4f + open) * scale * unit),
            )
        }
    }
}

/** Rises smoothly from 0 to 1 and back while [x] goes from 0 to 1; 0 elsewhere. */
private fun bump(x: Float): Float {
    if (x <= 0f || x >= 1f) return 0f
    val wave = sin(PI * x).toFloat()
    return wave * wave
}
