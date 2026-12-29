package app.etsprivate.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.debugLog
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.shared.resources.Res
import app.etsprivate.shared.resources.app_mark
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.delay

@Composable
fun CaptureOffscreen(content: @Composable () -> Unit, onCaptured: suspend (ImageBitmap?) -> Unit) {
    class Shot { var bitmap: ImageBitmap? = null; var frames = 0 }
    val shot = remember { Shot() }
    val done = rememberUpdatedState(onCaptured)
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } - GroupMargin * 2

    Box(
        modifier = Modifier.layout { measurable, _ ->
            val placeable = measurable.measure(Constraints())
            layout(1, 1) { placeable.place(0, 0) }
        },
    ) {
        Box(
            modifier = Modifier
                .requiredWidth(width)
                .drawWithContent {
                    val w = size.width.toInt()
                    val h = size.height.toInt()
                    if (w <= 0 || h <= 0) return@drawWithContent

                    val image = ImageBitmap(w, h)
                    draw(this, layoutDirection, Canvas(image), size) {
                        this@drawWithContent.drawContent()
                    }
                    shot.bitmap = image
                    shot.frames++
                },
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) { content() }
        }
    }
    LaunchedEffect(shot) {
        var waited = 0
        while (shot.frames < 4 && waited < 60) {
            delay(50)
            waited++
        }
        debugLog("Capture", "frames=${shot.frames} bitmap=${shot.bitmap?.width}x${shot.bitmap?.height}")
        done.value(shot.bitmap)
    }
}

@Composable
fun AppMark(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(groupColor)
            .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(24.dp).clip(CircleShape)
                .background(Color(0xFFE4022C)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                org.jetbrains.compose.resources.painterResource(Res.drawable.app_mark),
                contentDescription = null,

                modifier = Modifier.requiredSize(36.dp),
            )
        }
        Text(
            stringResource(R.string.shared_from_app),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = Spacing.half),
        )
    }
}

expect suspend fun sharePicture(context: PlatformContext, image: ImageBitmap, name: String): Boolean
