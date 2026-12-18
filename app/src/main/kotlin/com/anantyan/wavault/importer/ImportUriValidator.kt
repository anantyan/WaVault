package com.anantyan.wavault.importer

import android.net.Uri
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImportUriValidator @Inject constructor() {

    fun isValidContentUri(uri: Uri?): Boolean =
        uri?.scheme?.equals(CONTENT_SCHEME, ignoreCase = true) == true

    fun requireContentUri(uri: Uri?): Uri {
        if (!isValidContentUri(uri)) {
            throw SecurityException("Only content:// URIs are allowed, got: ${uri?.scheme}")
        }
        return requireNotNull(uri)
    }

    fun sanitizeFileName(rawName: String?, fallback: String): String {
        val leaf = rawName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.replace(Regex("[\\u0000-\\u001F]"), "")
            ?.trim()
            .orEmpty()
        if (leaf.isEmpty() || leaf == "." || leaf == "..") return fallback
        return leaf.replace("..", "_")
    }

    companion object {
        private const val CONTENT_SCHEME = "content"
    }
}
