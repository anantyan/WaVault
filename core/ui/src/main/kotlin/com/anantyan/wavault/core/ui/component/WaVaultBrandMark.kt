package com.anantyan.wavault.core.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun WaVaultBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
) {
    val containerColor = MaterialTheme.colorScheme.primaryContainer
    val strokeColor = MaterialTheme.colorScheme.primary
    val accentColor = MaterialTheme.colorScheme.onPrimaryContainer

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeWidth = w * 0.085f

        val shieldPath = Path().apply {
            moveTo(w * 0.5f, h * 0.08f)
            lineTo(w * 0.88f, h * 0.22f)
            lineTo(w * 0.88f, h * 0.52f)
            cubicTo(w * 0.88f, h * 0.74f, w * 0.68f, h * 0.87f, w * 0.5f, h * 0.93f)
            cubicTo(w * 0.32f, h * 0.87f, w * 0.12f, h * 0.74f, w * 0.12f, h * 0.52f)
            lineTo(w * 0.12f, h * 0.22f)
            close()
        }

        drawPath(path = shieldPath, color = containerColor)
        drawPath(
            path = shieldPath,
            color = strokeColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Geometric chat-archive vault card inside shield
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(w * 0.31f, h * 0.36f),
            size = Size(w * 0.38f, h * 0.26f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = strokeWidth * 0.85f),
        )
        drawCircle(
            color = strokeColor,
            radius = w * 0.055f,
            center = Offset(w * 0.5f, h * 0.49f),
        )
    }
}
