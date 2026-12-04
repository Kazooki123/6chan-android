package com.sixchan.client.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlin.math.abs

/** True when the URL points to built-in demo artwork rather than a real image. */
fun isMockImageUrl(url: String?): Boolean = url != null && url.startsWith("mock://")

/**
 * Image slot used across the app: URLs with the demo `mock://` scheme render
 * a themed gradient placeholder (so demo mode works fully offline), anything
 * else loads through Coil as usual.
 */
@Composable
fun SixChanImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    if (model is String && isMockImageUrl(model)) {
        MockPlaceholder(url = model, modifier = modifier)
    } else {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
        )
    }
}

/**
 * Deterministic themed placeholder for demo images: a gradient derived from
 * the URL plus a small image glyph and the file name.
 */
@Composable
fun MockPlaceholder(url: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val (start, end) = remember(url, scheme) { mockGradientFor(url, scheme) }

    Box(
        modifier = modifier.background(Brush.linearGradient(listOf(start, end))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Filled.Image,
                contentDescription = null,
                tint = scheme.onPrimaryContainer.copy(alpha = 0.9f),
                modifier = Modifier.size(26.dp),
            )
            val label = url.substringAfterLast('/')
            if (label.isNotBlank()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/** Picks one of three container-color gradients from the URL's hash. */
private fun mockGradientFor(url: String, scheme: ColorScheme): Pair<Color, Color> {
    val palettes = listOf(
        scheme.primaryContainer to scheme.secondaryContainer,
        scheme.secondaryContainer to scheme.tertiaryContainer,
        scheme.tertiaryContainer to scheme.primaryContainer,
    )
    return palettes[abs(url.hashCode()) % palettes.size]
}
