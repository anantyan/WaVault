package com.anantyan.wavault.core.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun ChatBubbleSurface(
    isOutgoing: Boolean,
    modifier: Modifier = Modifier,
    isGroupedWithPrevious: Boolean = false,
    isGroupedWithNext: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val outer = 16.dp
    val tail = 4.dp
    val shape = if (isOutgoing) {
        RoundedCornerShape(
            topStart = outer,
            topEnd = if (isGroupedWithPrevious) tail else outer,
            bottomEnd = if (isGroupedWithNext) tail else outer,
            bottomStart = outer,
        )
    } else {
        RoundedCornerShape(
            topStart = if (isGroupedWithPrevious) tail else outer,
            topEnd = outer,
            bottomEnd = outer,
            bottomStart = if (isGroupedWithNext) tail else outer,
        )
    }

    val containerColor = if (isOutgoing) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (isOutgoing) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            content = content,
        )
    }
}
