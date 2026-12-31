package io.github.n3d06.debloatdroid.ui

import android.content.Context
import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.n3d06.debloatdroid.core.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ICON_PX = 128
private val iconCache = LruCache<String, ImageBitmap>(300)

/** Decorative: the label next to it says the same. */
@Composable
fun AppIcon(app: AppEntry, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val icon by produceState<ImageBitmap?>(iconCache.get(app.packageName), app.packageName) {
        value = iconCache.get(app.packageName)
            ?: withContext(Dispatchers.IO) { loadIcon(context, app) }
    }
    val bitmap = icon
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = modifier.size(40.dp))
    } else {
        Surface(
            modifier = modifier.size(40.dp).clearAndSetSemantics {},
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(app.label.take(1).uppercase(), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Suppress("DEPRECATION") // The flags overload with a long only exists from Android 13.
private fun loadIcon(context: Context, app: AppEntry): ImageBitmap? = try {
    val pm = context.packageManager
    val info = try {
        pm.getApplicationInfo(app.packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES)
    } catch (e: PackageManager.NameNotFoundException) {
        val path = app.apkPath ?: throw e
        pm.getPackageArchiveInfo(path, 0)?.applicationInfo?.apply {
            sourceDir = path
            publicSourceDir = path
        } ?: throw e
    }
    pm.getApplicationIcon(info).toBitmap(ICON_PX, ICON_PX).asImageBitmap()
        .also {
            it.prepareToDraw()
            iconCache.put(app.packageName, it)
        }
} catch (_: Exception) { // Broken or missing resources in another app: show its initial instead.
    null
}
