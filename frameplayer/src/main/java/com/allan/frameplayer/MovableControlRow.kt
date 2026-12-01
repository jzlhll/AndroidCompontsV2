package com.allan.frameplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.au.module_gson.mmkv.mmkvGetInt
import com.au.module_gson.mmkv.mmkvSetAny
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 通过手柄拖动控制条，按可移动范围的比例记住位置，适配横竖屏切换。 */
@Composable
fun MovableControlRow(
    positionKey: String,
    defaultX: Float,
    defaultY: Float,
    onDragging: (Boolean) -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    var x by remember { mutableFloatStateOf(mmkvGetInt(positionKey + "_x", (defaultX * 1000).roundToInt()) / 1000f) }
    var y by remember { mutableFloatStateOf(mmkvGetInt(positionKey + "_y", (defaultY * 1000).roundToInt()) / 1000f) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rangeX = max(0, constraints.maxWidth - size.width)
        val rangeY = max(0, constraints.maxHeight - size.height)
        Row(
            Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset { IntOffset((rangeX * x).roundToInt(), (rangeY * y).roundToInt()) }
                .onSizeChanged { size = it }
                .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(12.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_preview_drag_handle), stringResource(R.string.preview_drag_controls),
                Modifier.size(width = 30.dp, height = 48.dp)
                    .pointerInput(rangeX, rangeY) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { onDragging(true) },
                            onDragCancel = { onDragging(false) },
                            onDragEnd = {
                                mmkvSetAny(positionKey + "_x", (x * 1000).roundToInt())
                                mmkvSetAny(positionKey + "_y", (y * 1000).roundToInt())
                                onDragging(false)
                            },
                        ) { change, delta ->
                            change.consume()
                            if (rangeX > 0) x = min(1f, max(0f, x + delta.x / rangeX))
                            if (rangeY > 0) y = min(1f, max(0f, y + delta.y / rangeY))
                        }
                    }.padding(3.dp),
                tint = Color.Unspecified,
            )
            content()
        }
    }
}
