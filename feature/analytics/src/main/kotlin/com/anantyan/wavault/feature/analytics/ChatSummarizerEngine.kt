package com.anantyan.wavault.feature.analytics

import androidx.compose.runtime.Immutable
import com.anantyan.wavault.core.database.dao.MessageScanRow
import kotlinx.coroutines.flow.Flow
import java.io.Closeable
import java.text.SimpleDateFormat
import java.util.Date

enum class SummaryEngineSource {
    GEMINI_NANO,
    LOCAL_ON_DEVICE,
}

enum class GenAiAvailability {
    AVAILABLE,
    DOWNLOADABLE,
    DOWNLOADING,
    UNAVAILABLE,
}

sealed interface GenAiDownloadProgress {
    data class Started(val totalBytes: Long) : GenAiDownloadProgress
    data class InProgress(val downloadedBytes: Long) : GenAiDownloadProgress
    data object Completed : GenAiDownloadProgress
    data class Failed(val message: String) : GenAiDownloadProgress
}

@Immutable
data class ChatSummaryResult(
    val scopeTitle: String,
    val longText: String,
    val keyTopics: List<String>,
    val source: SummaryEngineSource,
    val analyzedMessageCount: Int,
    val totalMessageCount: Int,
    val genAiAvailability: GenAiAvailability,
)

data class FullHistoryDigest(
    val scannedMessageCount: Int,
    val cleanedTextMessageCount: Int,
    val keyTopics: List<String>,
    val highlights: List<String>,
    val hasUrls: Boolean,
    val hasPhones: Boolean,
    val hasSchedules: Boolean,
    val transcriptExcerpts: List<Pair<String?, String>>,
)

data class ChatSummaryInput(
    val roomId: Long?,
    val scopeTitle: String,
    val totalMessages: Int,
    val textMessages: Int,
    val mediaMessages: Int,
    val firstTimestampEpoch: Long,
    val lastTimestampEpoch: Long,
    val peakHourShort: String?,
    val topSenders: List<SenderStat>,
    val sampledMessages: List<ExtractionInputMessage>,
    val fullHistoryDigest: FullHistoryDigest? = null,
)

interface ChatSummarizerEngine : Closeable {
    suspend fun summarize(input: ChatSummaryInput): ChatSummaryResult
    fun downloadGenAiModel(): Flow<GenAiDownloadProgress>
}

internal class FullHistorySummaryAccumulator(
    private val totalExpectedMessages: Int,
) {
    private data class CandidateTurn(
        val sequenceIndex: Int,
        val sender: String?,
        val text: String,
        val baseScore: Double,
    )

    private var scannedMessages = 0
    private var cleanedTextMessages = 0
    private var hasUrls = false
    private var hasPhones = false
    private var hasSchedules = false

    private val unigramTotal = HashMap<String, Int>()
    private val unigramDocs = HashMap<String, Int>()
    private val bigramCounts = HashMap<String, Int>()

    private val earlyCandidates = ArrayList<CandidateTurn>(EARLY_CANDIDATE_CAP + 1)
    private val midCandidates = ArrayList<CandidateTurn>(MID_CANDIDATE_CAP + 1)
    private val recentCandidates = ArrayList<CandidateTurn>(RECENT_CANDIDATE_CAP + 1)
    private val latestTurns = ArrayDeque<Pair<String?, String>>(LATEST_TURNS_CAP + 1)

    fun ingest(batch: List<MessageScanRow>) {
        val denom = totalExpectedMessages.coerceAtLeast(1).toFloat()
        for (row in batch) {
            scannedMessages++
            val cleaned = LocalChatSummaryAnalyzer.cleanMessageContent(row.content)
            if (cleaned.isEmpty()) continue

            cleanedTextMessages++
            if (!hasUrls && LocalChatSummaryAnalyzer.containsUrl(cleaned)) hasUrls = true
            if (!hasPhones && LocalChatSummaryAnalyzer.containsPhone(cleaned)) hasPhones = true
            if (!hasSchedules && LocalChatSummaryAnalyzer.containsSchedule(cleaned)) hasSchedules = true

            val tokens = LocalChatSummaryAnalyzer.tokenize(cleaned)
            if (tokens.isNotEmpty()) {
                val seenInDoc = HashSet<String>()
                for (token in tokens) {
                    unigramTotal[token] = (unigramTotal[token] ?: 0) + 1
                    if (seenInDoc.add(token)) {
                        unigramDocs[token] = (unigramDocs[token] ?: 0) + 1
                    }
                }
                val seenBigrams = HashSet<String>()
                for (i in 0 until tokens.lastIndex) {
                    val first = tokens[i]
                    val second = tokens[i + 1]
                    if (first == second) continue
                    val bigram = "$first $second"
                    if (seenBigrams.add(bigram)) {
                        bigramCounts[bigram] = (bigramCounts[bigram] ?: 0) + 1
                    }
                }
                if (unigramTotal.size > MAX_UNIGRAM_MAP_SIZE) {
                    val iterator = unigramTotal.entries.iterator()
                    while (iterator.hasNext()) {
                        val entry = iterator.next()
                        if (entry.value <= 1) {
                            unigramDocs.remove(entry.key)
                            iterator.remove()
                        }
                    }
                }
                if (bigramCounts.size > MAX_BIGRAM_MAP_SIZE) {
                    bigramCounts.entries.removeAll { it.value <= 1 }
                }
            }

            latestTurns.addLast(row.sender to cleaned)
            if (latestTurns.size > LATEST_TURNS_CAP) {
                latestTurns.removeFirst()
            }

            if (LocalChatSummaryAnalyzer.isHighlightEligible(cleaned)) {
                val baseScore = LocalChatSummaryAnalyzer.baseHighlightScore(cleaned)
                val candidate = CandidateTurn(row.sequenceIndex, row.sender, cleaned, baseScore)
                val ratio = row.sequenceIndex.toFloat() / denom
                when {
                    ratio < 0.20f -> addTopCandidate(earlyCandidates, candidate, EARLY_CANDIDATE_CAP)
                    ratio <= 0.80f -> addTopCandidate(midCandidates, candidate, MID_CANDIDATE_CAP)
                    else -> addTopCandidate(recentCandidates, candidate, RECENT_CANDIDATE_CAP)
                }
            }
        }
    }

    fun buildDigest(): FullHistoryDigest {
        val topics = LocalChatSummaryAnalyzer.selectTopics(
            unigramTotal = unigramTotal,
            unigramDocs = unigramDocs,
            bigramCounts = bigramCounts,
            maxTopics = 5,
        )
        val topicWords = topics.flatMap { it.split(' ') }.toSet()

        val highlights = ArrayList<String>(3)
        val seenHighlights = HashSet<String>()
        for (bucket in listOf(earlyCandidates, midCandidates, recentCandidates)) {
            val best = bucket
                .filter { it.text.lowercase() !in seenHighlights }
                .maxByOrNull { LocalChatSummaryAnalyzer.scoreWithTopics(it.text, topicWords) }
                ?: continue
            seenHighlights += best.text.lowercase()
            highlights += LocalChatSummaryAnalyzer.formatHighlight(best.sender, best.text)
        }

        val excerpts = ArrayList<Pair<String?, String>>(32)
        val seenExcerpt = HashSet<String>()
        fun appendUnique(sender: String?, text: String) {
            val key = "${sender.orEmpty()}:$text".lowercase()
            if (seenExcerpt.add(key)) {
                excerpts += sender to text
            }
        }
        earlyCandidates
            .sortedByDescending { LocalChatSummaryAnalyzer.scoreWithTopics(it.text, topicWords) }
            .take(6)
            .sortedBy { it.sequenceIndex }
            .forEach { appendUnique(it.sender, it.text) }
        midCandidates
            .sortedByDescending { LocalChatSummaryAnalyzer.scoreWithTopics(it.text, topicWords) }
            .take(10)
            .sortedBy { it.sequenceIndex }
            .forEach { appendUnique(it.sender, it.text) }
        latestTurns.takeLast(16).forEach { (sender, text) -> appendUnique(sender, text) }

        return FullHistoryDigest(
            scannedMessageCount = scannedMessages,
            cleanedTextMessageCount = cleanedTextMessages,
            keyTopics = topics,
            highlights = highlights,
            hasUrls = hasUrls,
            hasPhones = hasPhones,
            hasSchedules = hasSchedules,
            transcriptExcerpts = excerpts,
        )
    }

    private fun addTopCandidate(
        bucket: MutableList<CandidateTurn>,
        candidate: CandidateTurn,
        cap: Int,
    ) {
        if (bucket.size < cap) {
            bucket += candidate
            return
        }
        var minIdx = 0
        var minScore = bucket[0].baseScore
        for (i in 1 until bucket.size) {
            if (bucket[i].baseScore < minScore) {
                minScore = bucket[i].baseScore
                minIdx = i
            }
        }
        if (candidate.baseScore > minScore) {
            bucket[minIdx] = candidate
        }
    }

    private companion object {
        const val EARLY_CANDIDATE_CAP = 12
        const val MID_CANDIDATE_CAP = 16
        const val RECENT_CANDIDATE_CAP = 12
        const val LATEST_TURNS_CAP = 18
        const val MAX_UNIGRAM_MAP_SIZE = 30_000
        const val MAX_BIGRAM_MAP_SIZE = 40_000
    }
}

internal object LocalChatSummaryAnalyzer {

    private val editedTagRegex = Regex(
        pattern = """<(?:pesan ini diedit|this message was edited)>""",
        option = RegexOption.IGNORE_CASE,
    )
    private val fileAttachedTagRegex = Regex(
        pattern = """\(file (?:terlampir|attached)\)""",
        option = RegexOption.IGNORE_CASE,
    )
    private val waMediaPrefixRegex = Regex(
        pattern = """\b(?:IMG|VID|STK|PTT|AUD|DOC|WA)-?\d{6,}[^\s]*""",
        option = RegexOption.IGNORE_CASE,
    )
    private val mediaFilenameRegex = Regex(
        pattern = """\S+\.(?:webp|jpe?g|png|gif|mp4|mkv|mov|opus|mp3|m4a|ogg|pdf|docx?|xlsx?|pptx?|zip|vcf)\b""",
        option = RegexOption.IGNORE_CASE,
    )
    private val whitespaceRegex = Regex("""\s+""")
    private val urlRegex = Regex("""https?://\S+|www\.\S+""", RegexOption.IGNORE_CASE)
    private val phoneRegex = Regex("""(?:\+62|62|08)\d{7,}""")
    private val scheduleRegex = Regex(
        pattern = """\b(?:besok|lusa|senin|selasa|rabu|kamis|jumat|sabtu|minggu|januari|februari|maret|april|mei|juni|juli|agustus|september|oktober|november|desember|jadwal|rapat|meeting|deadline|acara|pukul|jam)\b""",
        option = RegexOption.IGNORE_CASE,
    )
    private val wordRegex = Regex("""[a-z\u00C0-\u024F]{4,}""")

    private val placeholderSubstrings = listOf(
        "<media tidak disertakan>",
        "<media omitted>",
        "pesan ini dihapus",
        "this message was deleted",
        "anda menghapus pesan ini",
        "you deleted this message",
        "pesan dan panggilan terenkripsi secara end-to-end",
        "messages and calls are end-to-end encrypted",
        "menunggu pesan ini",
        "waiting for this message",
    )

    private val stopWords = setOf(
        // Indonesian common words
        "yang", "tidak", "dengan", "untuk", "sudah", "belum", "kalau", "kalo", "banget",
        "sama", "dari", "atau", "juga", "tapi", "tetapi", "bisa", "jadi", "akan", "karena",
        "dalam", "masih", "cuma", "cuman", "lagi", "buat", "terus", "biar", "dong", "udah",
        "nggak", "enggak", "kamu", "saya", "kita", "mereka", "kami", "halo", "selamat",
        "terima", "kasih", "maaf", "tolong", "siap", "pada", "oleh", "sebagai", "seperti",
        "bukan", "saja", "lebih", "paling", "sangat", "cukup", "antara", "sebelum", "sesudah",
        "ketika", "sampai", "saat", "sini", "situ", "sana", "mana", "siapa", "kapan",
        "kenapa", "mengapa", "bagaimana", "gimana", "berapa", "semua", "setiap", "beberapa",
        "banyak", "sedikit", "hanya", "memang", "mungkin", "pasti", "harus", "perlu", "boleh",
        "dapat", "ingin", "mau", "punya", "kasih", "bilang", "kata", "tahu", "lihat",
        "ambil", "pergi", "datang", "pulang", "makan", "minum", "tidur", "jalan", "balik",
        "nanti", "tadi", "kemarin", "sekarang", "hari", "malam", "pagi", "siang", "sore",
        "besok", "minggu", "bulan", "tahun", "baru", "lama", "baik", "bagus", "kurang",
        "bantu", "coba", "tanya", "jawab", "kirim", "kasi", "gitu", "gini", "kayak",
        "soalnya", "padahal", "malah", "atuh", "dong", "sihh", "bang", "mbak", "kakak",
        "adek", "mas", "bro", "cuy", "guys", "hehe", "haha", "hahaha", "hehehe", "wkwk",
        "wkwkwk", "wkwkwkwk", "okay", "oke", "okee", "iya", "iyaa", "yess", "sip", "sipp",
        "nahh", "nihh", "tuhh", "dong", "sebentar", "dulu", "duluan", "langsung", "barusan",
        "kira", "agak", "emang", "mending", "soale", "pokoknya", "biarin", "bener", "beneran",
        "orang", "kali", "waktu", "lain", "awal", "akhir", "atas", "bawah", "depan",
        // English common words
        "that", "this", "with", "from", "have", "will", "your", "about", "just", "like",
        "what", "when", "where", "which", "would", "could", "should", "there", "their",
        "they", "them", "been", "being", "were", "into", "over", "also", "then", "than",
        "some", "more", "very", "here", "make", "made", "know", "take", "come", "good",
        "please", "thanks", "thank", "sorry", "hello", "sure", "okay", "yeah", "nope",
        "need", "want", "will", "cant", "dont", "didnt", "wont",
        // WhatsApp artifacts
        "pesan", "media", "disertakan", "omitted", "edited", "deleted", "null", "image",
        "video", "audio", "sticker", "stiker", "file", "dokumen", "document", "https",
        "http", "www", "gmail", "whatsapp", "chat", "grup", "group",
        "terlampir", "attached", "webp", "jpeg", "opus",
        // Colloquial Indonesian abbreviations
        "nnti", "ntar", "dlu", "udh", "blm", "skrg", "bsk", "kmrn", "klo", "klu",
        "bgt", "bgtt", "gtu", "gni", "kyk", "kaya", "bkn", "tdk", "jga", "pke",
        "pake", "okai", "okaii", "iyaaa", "yaaa", "lho", "loh", "hih", "alhamdulillah",
        "insyaallah",
    )

    fun cleanMessageContent(raw: String): String {
        val stripped = raw
            .replace(editedTagRegex, " ")
            .replace(fileAttachedTagRegex, " ")
            .replace(waMediaPrefixRegex, " ")
            .replace(mediaFilenameRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()
        if (stripped.isEmpty()) return ""
        val lower = stripped.lowercase()
        if (lower == "null") return ""
        if (placeholderSubstrings.any { lower.contains(it) }) return ""
        return stripped
    }

    fun containsUrl(text: String): Boolean = urlRegex.containsMatchIn(text)
    fun containsPhone(text: String): Boolean = phoneRegex.containsMatchIn(text)
    fun containsSchedule(text: String): Boolean = scheduleRegex.containsMatchIn(text)
    fun isHighlightEligible(cleaned: String): Boolean = urlRegex.replace(cleaned, " ").trim().length >= 18
    fun baseHighlightScore(text: String): Double = scoreHighlight(text, emptySet())
    fun scoreWithTopics(text: String, topicWords: Set<String>): Double = scoreHighlight(text, topicWords)

    fun formatHighlight(sender: String?, rawText: String): String {
        val snippet = truncateAtWordBoundary(rawText, maxChars = 115)
        return if (!sender.isNullOrBlank()) {
            "$sender: \"$snippet\""
        } else {
            "\"$snippet\""
        }
    }

    fun tokenize(cleanedText: String): List<String> {
        val withoutUrls = urlRegex.replace(cleanedText, " ").lowercase()
        return wordRegex.findAll(withoutUrls)
            .map { it.value }
            .filter { it !in stopWords }
            .toList()
    }

    fun selectTopics(
        unigramTotal: Map<String, Int>,
        unigramDocs: Map<String, Int>,
        bigramCounts: Map<String, Int>,
        maxTopics: Int,
    ): List<String> {
        val scoredBigrams = bigramCounts.entries
            .filter { it.value >= 3 }
            .sortedByDescending { it.value }
            .take(2)
            .map { it.key to (it.value * 2.4) }

        val scoredUnigrams = unigramTotal.entries
            .sortedByDescending { (word, count) ->
                val docCount = unigramDocs[word] ?: 1
                count + (docCount * 0.5)
            }
            .map { (word, count) ->
                val docCount = unigramDocs[word] ?: 1
                word to (count + (docCount * 0.5))
            }

        val selected = ArrayList<String>(maxTopics)
        val coveredWords = HashSet<String>()

        for ((bigram, _) in scoredBigrams) {
            if (selected.size >= maxTopics) break
            selected += bigram
            coveredWords.addAll(bigram.split(' '))
        }
        for ((word, _) in scoredUnigrams) {
            if (selected.size >= maxTopics) break
            if (word in coveredWords) continue
            selected += word
            coveredWords += word
        }
        return selected
    }

    fun extractKeyTopics(
        cleanedMessages: List<Pair<String?, String>>,
        maxTopics: Int = 5,
    ): List<String> {
        if (cleanedMessages.isEmpty() || maxTopics <= 0) return emptyList()

        val unigramTotal = HashMap<String, Int>()
        val unigramDocs = HashMap<String, Int>()
        val bigramCounts = HashMap<String, Int>()

        for ((_, text) in cleanedMessages) {
            val tokens = tokenize(text)
            if (tokens.isEmpty()) continue

            val seenInDoc = HashSet<String>()
            for (token in tokens) {
                unigramTotal[token] = (unigramTotal[token] ?: 0) + 1
                if (seenInDoc.add(token)) {
                    unigramDocs[token] = (unigramDocs[token] ?: 0) + 1
                }
            }

            val seenBigrams = HashSet<String>()
            for (i in 0 until tokens.lastIndex) {
                val first = tokens[i]
                val second = tokens[i + 1]
                if (first == second) continue
                val bigram = "$first $second"
                if (seenBigrams.add(bigram)) {
                    bigramCounts[bigram] = (bigramCounts[bigram] ?: 0) + 1
                }
            }
        }

        return selectTopics(unigramTotal, unigramDocs, bigramCounts, maxTopics)
    }

    fun selectRepresentativeHighlights(
        messages: List<ExtractionInputMessage>,
        topics: List<String>,
        maxHighlights: Int = 3,
    ): List<String> {
        if (messages.isEmpty() || maxHighlights <= 0) return emptyList()

        val cleaned = messages.mapNotNull { msg ->
            val text = cleanMessageContent(msg.content)
            val withoutUrls = urlRegex.replace(text, " ").trim()
            if (withoutUrls.length < 18) return@mapNotNull null
            msg to text
        }
        if (cleaned.isEmpty()) return emptyList()

        val topicWords = topics.flatMap { it.split(' ') }.toSet()
        val segments = partitionIntoSegments(cleaned, segmentCount = maxHighlights)
        val picked = ArrayList<String>(maxHighlights)
        val seenNormalized = HashSet<String>()

        for (segment in segments) {
            val best = segment
                .maxByOrNull { (_, text) -> scoreHighlight(text, topicWords) }
                ?: continue
            val (msg, rawText) = best
            val normalized = rawText.lowercase()
            if (!seenNormalized.add(normalized)) continue
            val snippet = truncateAtWordBoundary(rawText, maxChars = 115)
            val formatted = if (!msg.sender.isNullOrBlank()) {
                "${msg.sender}: \"$snippet\""
            } else {
                "\"$snippet\""
            }
            picked += formatted
        }
        return picked
    }

    fun summarizeLocally(
        input: ChatSummaryInput,
        genAiAvailability: GenAiAvailability,
    ): ChatSummaryResult {
        if (input.totalMessages <= 0) {
            return ChatSummaryResult(
                scopeTitle = input.scopeTitle,
                longText = "Belum ada pesan pada ${input.scopeTitle} untuk dirangkum. Impor arsip chat WhatsApp terlebih dahulu agar ringkasan percakapan dapat ditampilkan di sini.",
                keyTopics = emptyList(),
                source = SummaryEngineSource.LOCAL_ON_DEVICE,
                analyzedMessageCount = 0,
                totalMessageCount = 0,
                genAiAvailability = genAiAvailability,
            )
        }

        val digest = input.fullHistoryDigest
        val topics: List<String>
        val highlights: List<String>
        val hasUrls: Boolean
        val hasPhones: Boolean
        val hasSchedules: Boolean
        val hasCleanedText: Boolean
        val analyzedCount: Int

        if (digest != null) {
            topics = digest.keyTopics
            highlights = digest.highlights
            hasUrls = digest.hasUrls
            hasPhones = digest.hasPhones
            hasSchedules = digest.hasSchedules
            hasCleanedText = digest.cleanedTextMessageCount > 0
            analyzedCount = digest.scannedMessageCount
        } else {
            val cleanedPairs = input.sampledMessages.mapNotNull { msg ->
                val cleaned = cleanMessageContent(msg.content)
                if (cleaned.isEmpty()) null else msg.sender to cleaned
            }
            topics = extractKeyTopics(cleanedPairs, maxTopics = 5)
            highlights = selectRepresentativeHighlights(input.sampledMessages, topics, maxHighlights = 3)
            hasUrls = cleanedPairs.any { urlRegex.containsMatchIn(it.second) }
            hasPhones = cleanedPairs.any { phoneRegex.containsMatchIn(it.second) }
            hasSchedules = cleanedPairs.any { scheduleRegex.containsMatchIn(it.second) }
            hasCleanedText = cleanedPairs.isNotEmpty()
            analyzedCount = input.sampledMessages.size
        }

        val dateRange = formatDateRange(input.firstTimestampEpoch, input.lastTimestampEpoch)
        val totalFormatted = formatIndonesianCount(input.totalMessages)
        val topSenderNames = input.topSenders.take(3).map { it.sender }

        val sentences = ArrayList<String>(5)

        // Sentence 1: scope, participants, timeframe, and message count.
        val intro = when {
            input.roomId == null -> buildString {
                append("Ringkasan gabungan pada seluruh arsip mencakup $totalFormatted pesan")
                if (dateRange != null) append(" selama periode $dateRange")
                if (topSenderNames.isNotEmpty()) {
                    append(", dengan kontributor paling aktif yaitu ${joinIndonesianList(topSenderNames)}")
                }
                append(".")
            }

            input.topSenders.size >= 3 -> buildString {
                append("Obrolan grup ${input.scopeTitle} melibatkan ${input.topSenders.size} partisipan aktif dengan total $totalFormatted pesan")
                if (dateRange != null) append(" selama periode $dateRange")
                append(", dipimpin oleh ${joinIndonesianList(topSenderNames.take(2))}.")
            }

            topSenderNames.size == 2 -> buildString {
                append("Percakapan pada ${input.scopeTitle} berlangsung antara ${topSenderNames[0]} dan ${topSenderNames[1]} dengan total $totalFormatted pesan")
                if (dateRange != null) append(" pada periode $dateRange")
                append(".")
            }

            else -> buildString {
                append("Percakapan pada ${input.scopeTitle} memuat $totalFormatted pesan")
                if (dateRange != null) append(" selama periode $dateRange")
                if (topSenderNames.size == 1) append(" dengan pengirim utama ${topSenderNames[0]}")
                append(".")
            }
        }
        sentences += intro

        // Sentence 2: main discussion topics.
        val topicSentence = when {
            topics.isNotEmpty() -> {
                "Pembahasan utama berfokus pada ${joinIndonesianList(topics)}."
            }

            !hasCleanedText && input.mediaMessages > 0 -> {
                "Mayoritas isi arsip berupa berbagi media, lampiran, atau pesan singkat tanpa banyak teks deskriptif."
            }

            else -> {
                "Percakapan didominasi pertukaran pesan singkat sehari-hari tanpa satu topik kata kunci yang mendominasi."
            }
        }
        sentences += topicSentence

        // Sentence 3: representative discussion highlights across the timeline.
        if (highlights.isNotEmpty()) {
            val joinedHighlights = when (highlights.size) {
                1 -> highlights[0]
                2 -> "${highlights[0]} serta ${highlights[1]}"
                else -> "${highlights[0]}, ${highlights[1]}, dan pembahasan terbaru ${highlights[2]}"
            }
            sentences += "Beberapa cuplikan penting yang terangkum di antaranya $joinedHighlights."
        }

        // Sentence 4: activity rhythm & text/media composition.
        val activityParts = ArrayList<String>(2)
        input.peakHourShort?.let { peak ->
            activityParts += "jam paling aktif berada di sekitar pukul $peak"
        }
        val mediaShare = formatSharePercent(input.mediaMessages, input.totalMessages)
        if (input.mediaMessages > 0) {
            activityParts += "komposisi terdiri dari ${formatIndonesianCount(input.textMessages)} teks dan ${formatIndonesianCount(input.mediaMessages)} media ($mediaShare)"
        } else {
            activityParts += "seluruh pesan berbentuk teks"
        }
        sentences += "Dari sisi aktivitas, ${activityParts.joinToString(" dengan ")}."

        // Sentence 5: detected actionable cues (links, schedules, contacts).
        val cues = ArrayList<String>(3)
        if (hasSchedules) cues += "koordinasi waktu atau jadwal"
        if (hasUrls) cues += "tautan referensi"
        if (hasPhones) cues += "kontak nomor telepon"
        if (cues.isNotEmpty()) {
            sentences += "Di dalam percakapan juga ditemukan ${joinIndonesianList(cues)} yang dapat ditelusuri lebih rinci lewat tab Info Penting."
        }

        return ChatSummaryResult(
            scopeTitle = input.scopeTitle,
            longText = sentences.joinToString(" "),
            keyTopics = topics,
            source = SummaryEngineSource.LOCAL_ON_DEVICE,
            analyzedMessageCount = analyzedCount,
            totalMessageCount = input.totalMessages,
            genAiAvailability = genAiAvailability,
        )
    }

    fun buildGeminiNanoPrompt(
        input: ChatSummaryInput,
        localResult: ChatSummaryResult,
        maxChars: Int = DEFAULT_MAX_PROMPT_CHARS,
    ): String {
        val dateRange = formatDateRange(input.firstTimestampEpoch, input.lastTimestampEpoch) ?: "tidak diketahui"
        val sendersLine = input.topSenders.take(4)
            .joinToString(", ") { "${it.sender} (${it.count})" }
            .ifEmpty { "tidak diketahui" }
        val topicsLine = localResult.keyTopics.joinToString(", ").ifEmpty { "umum" }

        val header = buildString {
            appendLine("Rangkum keseluruhan obrolan WhatsApp berikut menjadi SATU paragraf panjang deskriptif dalam Bahasa Indonesia yang alami (4-6 kalimat).")
            appendLine("Jelaskan obrolan ini tentang apa, topik utama, rencana/keputusan penting, dan konteks terbarunya.")
            appendLine("Aturan: tanpa heading, tanpa bullet list, tanpa markdown, hanya berdasarkan isi chat tanpa mengarang fakta.")
            appendLine("Judul: ${input.scopeTitle}")
            appendLine("Total pesan: ${input.totalMessages} | Periode: $dateRange")
            appendLine("Partisipan utama: $sendersLine")
            appendLine("Kata kunci dominan: $topicsLine")
            appendLine("Cuplikan percakapan:")
        }

        val remainingBudget = (maxChars - header.length).coerceAtLeast(0)
        if (remainingBudget == 0) {
            return header.take(maxChars)
        }

        val cleanedLines = if (input.fullHistoryDigest != null) {
            input.fullHistoryDigest.transcriptExcerpts.map { (sender, cleaned) ->
                val senderPrefix = sender?.takeIf { it.isNotBlank() }?.let { "$it: " } ?: ""
                truncateAtWordBoundary("$senderPrefix$cleaned", maxChars = 180)
            }
        } else {
            input.sampledMessages.mapNotNull { msg ->
                val cleaned = cleanMessageContent(msg.content)
                if (cleaned.isEmpty()) return@mapNotNull null
                val senderPrefix = msg.sender?.takeIf { it.isNotBlank() }?.let { "$it: " } ?: ""
                truncateAtWordBoundary("$senderPrefix$cleaned", maxChars = 180)
            }
        }

        val transcript = buildBalancedTranscript(cleanedLines, remainingBudget)
        val combined = header + transcript
        return if (combined.length <= maxChars) combined else combined.take(maxChars)
    }

    private fun buildBalancedTranscript(
        lines: List<String>,
        budgetChars: Int,
    ): String {
        if (lines.isEmpty() || budgetChars <= 0) return ""

        val totalJoinedLength = lines.sumOf { it.length + 1 }
        if (totalJoinedLength <= budgetChars) {
            return lines.joinToString("\n")
        }

        val separator = "\n[...]\n"
        val usableBudget = (budgetChars - separator.length).coerceAtLeast(0)
        val earliestBudget = (usableBudget * 0.4).toInt()
        val recentBudget = usableBudget - earliestBudget

        val head = ArrayList<String>()
        var headLen = 0
        var headEndIndex = 0
        for (i in lines.indices) {
            val line = lines[i]
            val needed = line.length + if (head.isEmpty()) 0 else 1
            if (headLen + needed > earliestBudget) break
            head += line
            headLen += needed
            headEndIndex = i + 1
        }

        val tail = ArrayDeque<String>()
        var tailLen = 0
        for (i in lines.lastIndex downTo headEndIndex) {
            val line = lines[i]
            val needed = line.length + if (tail.isEmpty()) 0 else 1
            if (tailLen + needed > recentBudget) break
            tail.addFirst(line)
            tailLen += needed
        }

        return buildString {
            if (head.isNotEmpty()) append(head.joinToString("\n"))
            if (head.isNotEmpty() && tail.isNotEmpty()) append(separator)
            if (tail.isNotEmpty()) append(tail.joinToString("\n"))
        }.take(budgetChars)
    }

    private fun partitionIntoSegments(
        items: List<Pair<ExtractionInputMessage, String>>,
        segmentCount: Int,
    ): List<List<Pair<ExtractionInputMessage, String>>> {
        if (items.size <= segmentCount) return items.map { listOf(it) }
        val result = ArrayList<List<Pair<ExtractionInputMessage, String>>>(segmentCount)
        for (i in 0 until segmentCount) {
            val start = (i * items.size) / segmentCount
            val end = ((i + 1) * items.size) / segmentCount
            if (start < end) {
                result += items.subList(start, end)
            }
        }
        return result
    }

    private fun scoreHighlight(text: String, topicWords: Set<String>): Double {
        val lower = text.lowercase()
        val topicHits = topicWords.count { word -> lower.contains(word) }
        val idealLengthBonus = when (text.length) {
            in 32..140 -> 3.0
            in 24..180 -> 1.5
            else -> 0.2
        }
        val questionOrActionBonus = if (
            lower.contains("?") || scheduleRegex.containsMatchIn(lower)
        ) {
            1.2
        } else {
            0.0
        }
        val urlPenalty = if (urlRegex.replace(text, "").trim().length < 20) -2.0 else 0.0
        return (topicHits * 2.5) + idealLengthBonus + questionOrActionBonus + urlPenalty
    }

    private fun truncateAtWordBoundary(text: String, maxChars: Int): String {
        val trimmed = text.trim()
        if (trimmed.length <= maxChars) return trimmed
        val cut = trimmed.take(maxChars - 1)
        val lastSpace = cut.lastIndexOf(' ')
        val cleanCut = if (lastSpace >= maxChars / 2) cut.substring(0, lastSpace) else cut
        return cleanCut.trimEnd(',', ';', ':', ' ', '.', '!') + "…"
    }

    private fun formatDateRange(firstEpoch: Long, lastEpoch: Long): String? {
        if (firstEpoch <= 0L || lastEpoch <= 0L) return null
        val fmt = SimpleDateFormat("MMM yyyy", indonesianLocale)
        val start = fmt.format(Date(firstEpoch))
        val end = fmt.format(Date(lastEpoch))
        return if (start == end) start else "$start – $end"
    }

    private fun joinIndonesianList(items: List<String>): String = when (items.size) {
        0 -> ""
        1 -> items[0]
        2 -> "${items[0]} dan ${items[1]}"
        else -> items.dropLast(1).joinToString(", ") + ", dan " + items.last()
    }

    internal const val DEFAULT_MAX_PROMPT_CHARS = 2_000
}
