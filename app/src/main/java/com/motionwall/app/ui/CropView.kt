package com.motionwall.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

class CropState {
    var zoom by mutableFloatStateOf(1f)
    var ox by mutableFloatStateOf(0f)
    var oy by mutableFloatStateOf(0f)
    var vw by mutableIntStateOf(1)
    var vh by mutableIntStateOf(1)

    fun clamp(bw: Int, bh: Int) {
        val s = max(vw / bw.toFloat(), vh / bh.toFloat()) * zoom
        val mx = max(0f, (bw * s - vw) / 2f)
        val my = max(0f, (bh * s - vh) / 2f)
        ox = ox.coerceIn(-mx, mx)
        oy = oy.coerceIn(-my, my)
    }
}

/** Pinch to zoom, drag to position. The viewport has the phone's screen aspect ratio. */
@Composable
fun CropView(bitmap: Bitmap, state: CropState, modifier: Modifier = Modifier) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val bw = bitmap.width
    val bh = bitmap.height
    Canvas(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, Violet, RoundedCornerShape(20.dp))
            .onSizeChanged { state.vw = it.width; state.vh = it.height; state.clamp(bw, bh) }
            .pointerInput(bitmap) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    state.zoom = (state.zoom * gestureZoom).coerceIn(1f, 6f)
                    state.ox += pan.x
                    state.oy += pan.y
                    state.clamp(bw, bh)
                }
            }
    ) {
        val s = max(size.width / bw, size.height / bh) * state.zoom
        val dw = bw * s
        val dh = bh * s
        drawImage(
            image = image,
            srcSize = IntSize(bw, bh),
            dstOffset = IntOffset(
                (size.width / 2f + state.ox - dw / 2f).roundToInt(),
                (size.height / 2f + state.oy - dh / 2f).roundToInt()
            ),
            dstSize = IntSize(dw.roundToInt(), dh.roundToInt()),
            filterQuality = FilterQuality.Medium
        )
    }
}
