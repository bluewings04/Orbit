package com.example.companion2

import java.util.Locale

// One section of an imported guide file, ready to be stored on the phone.
// source is "file:<sanitized file name>", shared by every section of that file so a second import
// of the same file replaces the first one.
data class KnowledgePage(
    val source: String,
    val title: String,
    val body: String,
    val updatedAt: String,
    val keywords: String = ""
)

// Turns a .md or .txt file the person picked into guide pages.
// Kept free of Android code on purpose: KnowledgeImporterTest runs it directly on the JVM.
// Nothing here touches the network: the text stays on the phone.
object KnowledgeImporter {
    // At most this many characters of one file are looked at; a bigger file is cut off here
    // instead of risking the phone's memory (about 256 KB of text).
    const val MAX_FILE_CHARS = 256 * 1024
    // One file adds at most this many pages, however many headings it has.
    const val MAX_PAGES = 200
    // One page's body is kept to this many characters, so a lookup answer never grows without bound.
    const val MAX_BODY_CHARS = 4000

    // A markdown heading (#, ## or ###) at the start of a line
    private val HEADING = Regex("""^\s{0,3}(#{1,3})\s+(.+)$""")
    // A closing run of # (as in "## Hours ##")
    private val CLOSING_HASHES = Regex("""\s+#+\s*$""")
    // Control characters never belong in a display name
    private val CONTROLS = Regex("[\\x00-\\x1F\\x7F]")

    // Only .md and .txt files are imported (the picker asks for those too)
    fun isSupportedFile(fileName: String): Boolean {
        val lower = sanitizeFileName(fileName).lowercase(Locale.ROOT)
        return lower.endsWith(".md") || lower.endsWith(".txt")
    }

    // The display name only: any folder part and ".." are dropped so the name can never be a path.
    fun sanitizeFileName(rawName: String): String {
        val base = rawName.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base.replace("..", "").replace(CONTROLS, "").trim()
        return cleaned.ifBlank { "guide" }
    }

    // The pages one file becomes. An empty or whitespace-only file gives an empty list.
    fun importFile(fileName: String, content: String, updatedAt: String): List<KnowledgePage> {
        val name = sanitizeFileName(fileName)
        val source = "file:$name"
        // A leading UTF-8 BOM is not part of the text
        val text = content.trimStart('\uFEFF').take(MAX_FILE_CHARS)
        if (text.isBlank()) return emptyList()
        val lower = name.lowercase(Locale.ROOT)
        return if (lower.endsWith(".md") || lower.endsWith(".markdown")) {
            parseMarkdown(name, source, text, updatedAt)
        } else {
            parsePlainText(name, source, text, updatedAt)
        }
    }

    private fun titleFromFileName(name: String): String {
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        return base.trim().ifBlank { name }
    }

    // Some text worth keeping as a page: at least one letter or digit
    private fun meaningful(text: String): Boolean = text.any { it.isLetterOrDigit() }

    // Cuts a body to the length limit, at a line break when there is one near the end
    private fun capBody(body: String): String {
        if (body.length <= MAX_BODY_CHARS) return body
        val cut = body.lastIndexOf('\n', MAX_BODY_CHARS)
        val kept = if (cut >= MAX_BODY_CHARS / 2) body.substring(0, cut) else body.substring(0, MAX_BODY_CHARS)
        return kept.trimEnd()
    }

    // .md: one section per #, ## or ### heading. Text before the first heading is kept as its own
    // section under the file name, but only when it actually says something.
    private fun parseMarkdown(name: String, source: String, text: String, updatedAt: String): List<KnowledgePage> {
        val sections = ArrayList<Pair<String, String>>()
        val preamble = StringBuilder()
        var title: String? = null
        var body = StringBuilder()
        var inFence = false

        fun finish() {
            val t = title
            if (t != null) {
                if (sections.size < MAX_PAGES) sections.add(t to body.toString())
            } else {
                preamble.append(body)
            }
            body = StringBuilder()
        }

        var stopped = false
        for (line in text.lines()) {
            val trimmed = line.trimStart()
            val fence = trimmed.startsWith("```") || trimmed.startsWith("~~~")
            val heading = if (inFence || fence) null else HEADING.matchEntire(line)
            if (fence) inFence = !inFence
            if (heading != null) {
                finish()
                if (sections.size >= MAX_PAGES) {
                    stopped = true
                    break
                }
                title = heading.groupValues[2].replace(CLOSING_HASHES, "").trim().ifBlank { null }
                continue
            }
            body.append(line).append('\n')
        }
        if (!stopped) finish()

        val pages = ArrayList<KnowledgePage>()
        val before = capBody(preamble.toString().trim())
        if (meaningful(before) && pages.size < MAX_PAGES) {
            val heading = titleFromFileName(name)
            pages.add(KnowledgePage(source = source, title = heading, body = before, updatedAt = updatedAt, keywords = heading))
        }
        for ((rawTitle, rawBody) in sections) {
            if (pages.size >= MAX_PAGES) break
            val sectionTitle = rawTitle.trim()
            if (sectionTitle.isEmpty()) continue
            pages.add(
                KnowledgePage(
                    source = source,
                    title = sectionTitle,
                    body = capBody(rawBody.trim()),
                    updatedAt = updatedAt,
                    keywords = sectionTitle
                )
            )
        }
        return pages
    }

    // .txt (or anything without markdown headings): the whole text as one section titled with the
    // file name, split into numbered pages when it is longer than one page's body may hold.
    private fun parsePlainText(name: String, source: String, text: String, updatedAt: String): List<KnowledgePage> {
        val title = titleFromFileName(name)
        val chunks = chunkText(text, MAX_BODY_CHARS)
        if (chunks.isEmpty()) return emptyList()
        return chunks.take(MAX_PAGES).mapIndexed { i, chunk ->
            val pageTitle = if (chunks.size == 1) title else "$title (${i + 1}/${chunks.size})"
            KnowledgePage(
                source = source,
                title = pageTitle,
                body = chunk,
                updatedAt = updatedAt,
                keywords = if (chunks.size == 1) title else "$title ${pageTitle}"
            )
        }
    }

    // Splits text into pieces of at most maxChars, breaking at line ends (or spaces) where possible
    private fun chunkText(text: String, maxChars: Int): List<String> {
        val chunks = ArrayList<String>()
        val current = StringBuilder()

        fun push() {
            val piece = current.toString().trim()
            current.setLength(0)
            if (piece.isNotEmpty() && chunks.size < MAX_PAGES) chunks.add(piece)
        }

        for (rawLine in text.lines()) {
            var line = rawLine
            // A single very long line is cut into pieces that fit
            while (line.length > maxChars) {
                push()
                if (chunks.size >= MAX_PAGES) return chunks
                val at = line.lastIndexOf(' ', maxChars)
                val cut = if (at > maxChars / 2) at else maxChars
                val piece = line.substring(0, cut).trim()
                if (piece.isNotEmpty()) chunks.add(piece)
                line = line.substring(cut)
                if (chunks.size >= MAX_PAGES) return chunks
            }
            if (current.isNotEmpty() && current.length + 1 + line.length > maxChars) push()
            if (line.isNotEmpty()) {
                if (current.isNotEmpty()) current.append('\n')
                current.append(line)
            } else if (current.isNotEmpty()) {
                current.append('\n')
            }
        }
        push()
        return chunks
    }
}
