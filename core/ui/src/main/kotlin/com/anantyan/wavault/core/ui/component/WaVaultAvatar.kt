package com.anantyan.wavault.core.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object WaVaultAvatarHelper {

    fun isPhoneLike(title: String): Boolean {
        val trimmed = title.trim().removePrefix("~").trim()
        if (trimmed.isEmpty()) return false
        var digitCount = 0
        for (ch in trimmed) {
            if (ch.isLetter()) return false
            if (ch.isDigit()) digitCount++
        }
        return digitCount >= 5
    }

    fun extractInitials(title: String): String? {
        val cleaned = title.trim().removePrefix("~").trim()
        if (cleaned.isEmpty() || isPhoneLike(cleaned)) return null

        val words = cleaned.split(Regex("[\\s._-]+"))
            .mapNotNull { token ->
                val alnum = token.firstOrNull { it.isLetterOrDigit() }
                if (alnum != null) token else null
            }

        return when {
            words.size >= 2 -> {
                val first = words[0].first { it.isLetterOrDigit() }
                val second = words[1].first { it.isLetterOrDigit() }
                "$first$second".uppercase()
            }

            words.size == 1 -> {
                val alnumChars = words[0].filter { it.isLetterOrDigit() }
                if (alnumChars.isEmpty()) null else alnumChars.take(2).uppercase()
            }

            else -> null
        }
    }

    fun toneIndex(title: String, bucketCount: Int): Int {
        if (bucketCount <= 0) return 0
        return (title.hashCode() and 0x7FFFFFFF) % bucketCount
    }
}

@Composable
fun WaVaultAvatar(
    title: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    val tones = listOf(
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer,
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer,
        MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurface,
    )
    val (bgColor, fgColor) = tones[WaVaultAvatarHelper.toneIndex(title, tones.size)]
    val initials = WaVaultAvatarHelper.extractInitials(title)
    val isPhone = WaVaultAvatarHelper.isPhoneLike(title)

    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = bgColor,
        contentColor = fgColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            when {
                isPhone -> Icon(
                    imageVector = Icons.Rounded.Phone,
                    contentDescription = null,
                    modifier = Modifier.size(size * 0.48f),
                )

                initials != null -> Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (size.value * 0.36f).sp,
                    ),
                    maxLines = 1,
                )

                else -> Icon(
                    imageVector = Icons.Rounded.Forum,
                    contentDescription = null,
                    modifier = Modifier.size(size * 0.48f),
                )
            }
        }
    }
}
