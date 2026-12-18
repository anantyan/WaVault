package com.anantyan.wavault.core.model

import androidx.compose.runtime.Immutable

enum class ImportState {
    IDLE,
    EXTRACTING,
    PARSING,
    COMPLETED,
    FAILED,
}

@Immutable
data class ImportProgress(
    val state: ImportState = ImportState.IDLE,
    val processedLines: Int = 0,
    val savedMessages: Int = 0,
    val roomId: Long? = null,
    val errorMessage: String? = null,
)
