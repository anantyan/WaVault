package com.anantyan.wavault.core.parser

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

data class ExtractedArchive(
    val chatTxtFile: File,
    val mediaFiles: List<File>,
)

class SafeZipExtractor {

    fun extract(zipFile: File, destDir: File): ExtractedArchive =
        FileInputStream(zipFile).use { input -> extract(input, destDir) }

    fun extract(inputStream: InputStream, destDir: File): ExtractedArchive {
        val canonicalDestDir = destDir.canonicalFile
        canonicalDestDir.mkdirs()
        val destPrefix = canonicalDestDir.path + File.separator

        val txtCandidates = mutableListOf<File>()
        val mediaFiles = mutableListOf<File>()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val entryName = entry.name

                if (isAbsoluteOrUnsafeName(entryName)) {
                    throw SecurityException("Zip Slip entry rejected: $entryName")
                }

                val outFile = File(canonicalDestDir, entryName)
                val canonicalOutFile = outFile.canonicalFile
                val isInside = if (entry.isDirectory) {
                    canonicalOutFile.path == canonicalDestDir.path ||
                        canonicalOutFile.path.startsWith(destPrefix)
                } else {
                    canonicalOutFile.path.startsWith(destPrefix)
                }

                if (!isInside) {
                    throw SecurityException("Zip Slip entry rejected: $entryName")
                }

                val normalizedSegments = entryName.replace('\\', '/').split('/')
                if (normalizedSegments.any { it == "__MACOSX" }) {
                    zis.closeEntry()
                    continue
                }

                if (entry.isDirectory) {
                    canonicalOutFile.mkdirs()
                } else {
                    canonicalOutFile.parentFile?.mkdirs()
                    FileOutputStream(canonicalOutFile).use { fos ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read == -1) break
                            fos.write(buffer, 0, read)
                        }
                    }
                    if (canonicalOutFile.extension.equals("txt", ignoreCase = true)) {
                        txtCandidates.add(canonicalOutFile)
                    } else {
                        mediaFiles.add(canonicalOutFile)
                    }
                }
                zis.closeEntry()
            }
        }

        val chatTxtFile = selectPrimaryChatFile(txtCandidates)
            ?: throw IllegalStateException("No WhatsApp .txt transcript found in ZIP archive.")

        val attachmentFiles = mediaFiles + txtCandidates.filter { it.path != chatTxtFile.path }
        return ExtractedArchive(
            chatTxtFile = chatTxtFile,
            mediaFiles = attachmentFiles,
        )
    }

    private fun isAbsoluteOrUnsafeName(entryName: String): Boolean {
        if (entryName.isBlank()) return true
        if (entryName.startsWith("/") || entryName.startsWith("\\")) return true
        if (File(entryName).isAbsolute) return true
        // Reject Windows drive-prefixed relative tricks like "C:evil.txt"
        return entryName.length >= 2 && entryName[1] == ':'
    }

    private fun selectPrimaryChatFile(candidates: List<File>): File? {
        if (candidates.isEmpty()) return null
        return candidates.firstOrNull { it.name.equals("_chat.txt", ignoreCase = true) }
            ?: candidates.firstOrNull {
                val lower = it.name.lowercase(Locale.ENGLISH)
                lower.startsWith("whatsapp chat") || lower.startsWith("chat whatsapp")
            }
            ?: candidates.maxByOrNull { it.length() }
    }
}
