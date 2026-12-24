package com.example.mamale.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/** 用软件 Canvas 光栅化静态图形。缓存随尺寸和绘图参数失效，滚动时只合成位图。 */
@Composable
internal fun SmoothCanvas(modifier: Modifier, paint: DrawScope.() -> Unit) {
    Spacer(
        modifier.drawWithCache {
            // 边缘节点与折线圆点可以越过图形边界。
            val inset = 10.dp.roundToPx()
            val target = IntSize(size.width.toInt() + 2 * inset, size.height.toInt() + 2 * inset)
            val scale = if (target.width.toLong() * target.height <= 600_000L) 2 else 1
            val bitmap = ImageBitmap(target.width * scale, target.height * scale)
            val padding = (inset * scale).toFloat()
            val plot = Size(size.width * scale, size.height * scale)
            CanvasDrawScope().draw(
                density = Density(density * scale, fontScale),
                layoutDirection = layoutDirection,
                canvas = Canvas(bitmap),
                size = plot,
            ) {
                translate(padding, padding) { paint() }
            }
            onDrawBehind {
                drawImage(
                    bitmap,
                    dstOffset = IntOffset(-inset, -inset),
                    dstSize = target,
                    filterQuality = FilterQuality.Low,
                )
            }
        }
    )
}
