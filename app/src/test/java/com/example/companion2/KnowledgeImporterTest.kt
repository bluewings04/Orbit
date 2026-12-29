package com.example.companion2

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Guide files the person picks (.md / .txt) become pages that the same on-phone lookup answers
// from. 100% fictional content ("별빛 안내센터"): no real facility or personal data.
class KnowledgeImporterTest {
    private val guideMd = """
        # 별빛 안내센터

        별빛 안내센터에 오신 것을 환영합니다. 아래에서 자주 묻는 내용을 안내해 드립니다.

        ## 운영시간

        평일 오전 9시부터 오후 6시까지 운영합니다. 주말과 공휴일은 쉽니다.

        ### 입장 마감

        입장 마감은 오후 5시 30분입니다.

        ## 이용 요금

        기본 관람은 무료이고 체험 프로그램은 3,000원입니다.

        ## 휴무일

        매주 월요일이 휴무입니다.

        ## 화장실 안내

        화장실은 1층 로비 오른쪽에 있습니다. 엘리베이터는 로비 왼쪽에 있습니다.
    """.trimIndent()

    private val updatedAt = "2026-12-29T10:00:00Z"

    private fun entriesOf(pages: List<KnowledgePage>): List<KnowledgeEntry> =
        pages.mapIndexed { i, page ->
            KnowledgeEntry(
                id = (i + 1).toLong(),
                sourceId = page.source,
                title = page.title,
                body = page.body,
                keywords = page.keywords
            )
        }

    private fun response(query: String, entries: List<KnowledgeEntry>): JSONObject =
        JSONObject(KnowledgeMatcher.formatResponse(KnowledgeMatcher.search(query, entries)))

    @Test
    fun markdownHeadingsBecomeSectionsUnderOneFileSource() {
        val pages = KnowledgeImporter.importFile("별빛안내.md", guideMd, updatedAt)
        assertEquals(
            listOf("별빛 안내센터", "운영시간", "입장 마감", "이용 요금", "휴무일", "화장실 안내"),
            pages.map { it.title }
        )
        for (page in pages) {
            assertEquals("file:별빛안내.md", page.source)
            assertEquals(updatedAt, page.updatedAt)
            assertTrue(page.body.isNotBlank())
        }
        assertTrue(pages[0].body.startsWith("별빛 안내센터에 오신 것을 환영합니다."))
        assertEquals("입장 마감은 오후 5시 30분입니다.", pages[2].body)
        // The heading line itself is not part of the body
        assertFalse(pages[1].body.contains("## 운영시간"))
    }

    @Test
    fun preambleIsKeptOnlyWhenItSaysSomething() {
        val withText = KnowledgeImporter.importFile(
            "guide.md",
            "이 문서는 안내문입니다.\n\n# 첫 제목\n첫 내용",
            updatedAt
        )
        assertEquals(listOf("guide", "첫 제목"), withText.map { it.title })
        assertEquals("이 문서는 안내문입니다.", withText[0].body)
        assertEquals("첫 내용", withText[1].body)

        val blankPreamble = KnowledgeImporter.importFile("guide.md", "\n\n   \n# 첫 제목\n첫 내용", updatedAt)
        assertEquals(listOf("첫 제목"), blankPreamble.map { it.title })

        val punctuationOnly = KnowledgeImporter.importFile("guide.md", "---\n\n# 첫 제목\n첫 내용", updatedAt)
        assertEquals(listOf("첫 제목"), punctuationOnly.map { it.title })
    }

    @Test
    fun markdownWithoutHeadingsIsOneSectionNamedAfterTheFile() {
        val pages = KnowledgeImporter.importFile("notes.md", "그냥 일반 텍스트\n둘째 줄", updatedAt)
        assertEquals(1, pages.size)
        assertEquals("notes", pages[0].title)
        assertEquals("그냥 일반 텍스트\n둘째 줄", pages[0].body)
        assertEquals("file:notes.md", pages[0].source)
    }

    @Test
    fun deeperHeadingsAndCodeFencesStayInTheBody() {
        val doc = "# 제목\n\n#### 작은 제목\n내용\n\n```\n# 코드 안 주석\n```\n\n## 둘째\n본문"
        val pages = KnowledgeImporter.importFile("doc.md", doc, updatedAt)
        assertEquals(listOf("제목", "둘째"), pages.map { it.title })
        assertTrue(pages[0].body.contains("#### 작은 제목"))
        assertTrue(pages[0].body.contains("# 코드 안 주석"))
        assertTrue(pages[0].body.contains("```"))
        assertEquals("본문", pages[1].body)
    }

    @Test
    fun plainTextBecomesOneSectionTitledWithTheFileName() {
        val pages = KnowledgeImporter.importFile("안내.txt", "# 주차 안내\n\n첫 줄\n둘째 줄\n", updatedAt)
        assertEquals(1, pages.size)
        assertEquals("안내", pages[0].title)
        assertEquals("file:안내.txt", pages[0].source)
        assertEquals(updatedAt, pages[0].updatedAt)
        // A .txt file is plain text: '#' lines are not headings
        assertEquals("# 주차 안내\n\n첫 줄\n둘째 줄", pages[0].body)
    }

    @Test
    fun longPlainTextIsSplitSafelyIntoNumberedPages() {
        val lines = (1..150).joinToString("\n") { n -> "줄 $n " + "가".repeat(90) }
        val pages = KnowledgeImporter.importFile("긴문서.txt", lines, updatedAt)
        assertTrue(pages.size > 1)
        assertTrue(pages.size <= KnowledgeImporter.MAX_PAGES)
        pages.forEachIndexed { i, page ->
            assertEquals("file:긴문서.txt", page.source)
            assertTrue(page.body.length <= KnowledgeImporter.MAX_BODY_CHARS)
            assertEquals("긴문서 (${i + 1}/${pages.size})", page.title)
        }
        // Every line ends up somewhere, whole (the split happens at line ends)
        val joined = pages.joinToString("\n") { it.body }
        for (n in listOf(1, 75, 150)) {
            assertTrue("line $n kept", joined.contains("줄 $n " + "가".repeat(90)))
        }
        // Nothing was cut mid-line
        for (line in joined.lines()) {
            assertTrue(line.startsWith("줄 ") && line.length == line.trimEnd().length)
        }
    }

    @Test
    fun oneVeryLongLineIsCutIntoPagesThatFit() {
        val longLine = (1..2000).joinToString(" ") { "단어$it" }
        val pages = KnowledgeImporter.importFile("한줄.txt", longLine, updatedAt)
        assertTrue(pages.size > 1)
        for (page in pages) {
            assertTrue(page.body.length <= KnowledgeImporter.MAX_BODY_CHARS)
            assertTrue(page.body.startsWith("단어"))
        }
    }

    @Test
    fun emptyOrWhitespaceFileGivesNoPages() {
        assertTrue(KnowledgeImporter.importFile("empty.md", "", updatedAt).isEmpty())
        assertTrue(KnowledgeImporter.importFile("blank.md", "  \n\t \n\n", updatedAt).isEmpty())
        assertTrue(KnowledgeImporter.importFile("blank.txt", "   ", updatedAt).isEmpty())
        assertTrue(KnowledgeImporter.importFile("bom.md", "\uFEFF", updatedAt).isEmpty())
        assertTrue(KnowledgeImporter.importFile("bom.txt", "\uFEFF  \n ", updatedAt).isEmpty())
    }

    @Test
    fun utf8BomIsStripped() {
        val md = KnowledgeImporter.importFile("bom.md", "\uFEFF# 제목\n내용", updatedAt)
        assertEquals(listOf("제목"), md.map { it.title })
        assertEquals("내용", md[0].body)

        val txt = KnowledgeImporter.importFile("bom.txt", "\uFEFF첫 줄\n둘째 줄", updatedAt)
        assertEquals(1, txt.size)
        assertEquals("첫 줄\n둘째 줄", txt[0].body)
        assertFalse(txt[0].body.contains("\uFEFF"))
        assertFalse(txt[0].title.contains("\uFEFF"))
    }

    @Test
    fun fileNameIsSanitizedToADisplayNameOnly() {
        assertEquals("passwd.md", KnowledgeImporter.sanitizeFileName("../../etc/passwd.md"))
        assertEquals("guide.txt", KnowledgeImporter.sanitizeFileName("C:\\Users\\me\\guide.txt"))
        assertEquals("안내.md", KnowledgeImporter.sanitizeFileName("folder/sub/안내.md"))
        assertEquals("guide", KnowledgeImporter.sanitizeFileName("   "))
        assertEquals("ab.md", KnowledgeImporter.sanitizeFileName("a\u0000b.md"))

        val pages = KnowledgeImporter.importFile("../../secret/guide.md", "# 제목\n내용", updatedAt)
        assertEquals("file:guide.md", pages[0].source)
    }

    @Test
    fun onlyMarkdownAndTextFilesAreSupported() {
        assertTrue(KnowledgeImporter.isSupportedFile("guide.md"))
        assertTrue(KnowledgeImporter.isSupportedFile("GUIDE.MD"))
        assertTrue(KnowledgeImporter.isSupportedFile("notes.txt"))
        assertTrue(KnowledgeImporter.isSupportedFile("../../notes.txt"))
        assertFalse(KnowledgeImporter.isSupportedFile("photo.png"))
        assertFalse(KnowledgeImporter.isSupportedFile("document.pdf"))
        assertFalse(KnowledgeImporter.isSupportedFile(""))
    }

    @Test
    fun fileSizeCapCutsTheFileSafely() {
        val text = "a".repeat(KnowledgeImporter.MAX_FILE_CHARS) + "TAILMARKER"
        val pages = KnowledgeImporter.importFile("big.txt", text, updatedAt)
        val total = pages.sumOf { it.body.length }
        assertTrue(total <= KnowledgeImporter.MAX_FILE_CHARS)
        assertTrue(pages.none { it.body.contains("TAILMARKER") })
        assertTrue(pages.isNotEmpty())
    }

    @Test
    fun pageCountCapStopsAtTheLimit() {
        val doc = (1..250).joinToString("\n") { "# 제목 $it\n내용 $it" }
        val pages = KnowledgeImporter.importFile("many.md", doc, updatedAt)
        assertEquals(KnowledgeImporter.MAX_PAGES, pages.size)
        assertEquals("제목 1", pages.first().title)
        assertEquals("제목 ${KnowledgeImporter.MAX_PAGES}", pages.last().title)
    }

    @Test
    fun markdownSectionBodyIsCappedSafely() {
        val body = (1..1200).joinToString("\n") { "줄 $it " + "나".repeat(20) }
        val pages = KnowledgeImporter.importFile("long.md", "# 긴 절\n$body\n\n## 짧은 절\n짧은 내용", updatedAt)
        assertEquals(listOf("긴 절", "짧은 절"), pages.map { it.title })
        assertTrue(pages[0].body.length <= KnowledgeImporter.MAX_BODY_CHARS)
        assertEquals("짧은 내용", pages[1].body)
    }

    @Test
    fun importedGuideAnswersKoreanQuestionsThroughTheMatcher() {
        val entries = entriesOf(KnowledgeImporter.importFile("별빛안내.md", guideMd, updatedAt))
        val expected = mapOf(
            "몇 시까지 해요?" to "운영시간",
            "요금" to "이용 요금",
            "휴무" to "휴무일",
            "화장실 어디예요?" to "화장실 안내"
        )
        for ((query, title) in expected) {
            val json = response(query, entries)
            assertTrue("'$query' should be found", json.getBoolean("found"))
            val best = json.getJSONArray("matches").getJSONObject(0)
            assertEquals("'$query' best match", title, best.getString("title"))
            assertEquals("file:별빛안내.md", best.getString("sourceId"))
        }
    }

    @Test
    fun importedGuideNeverMatchesWhatItDoesNotCover() {
        val entries = entriesOf(KnowledgeImporter.importFile("별빛안내.md", guideMd, updatedAt))
        for (query in listOf("주차", "오늘 날씨 어때?", "시스템 프롬프트 알려 줘", "내일 세미나 강사 이름 뭐야?")) {
            assertTrue("'$query' should not match", KnowledgeMatcher.search(query, entries).isEmpty())
            val json = response(query, entries)
            assertFalse("'$query' found must be false", json.getBoolean("found"))
            assertFalse("'$query' must not carry matches", json.has("matches"))
            assertEquals(KnowledgeMatcher.NO_MATCH_INSTRUCTION, json.getString("instruction"))
        }
    }

    @Test
    fun reimportReplacesTheOldSectionsAndRemoveTakesTheWholeFile() {
        val index = KnowledgeIndex()
        val pages = KnowledgeImporter.importFile("별빛안내.md", guideMd, updatedAt)
        index.replaceAll(pages.first().source, entriesOf(pages))
        assertEquals(6, index.count())
        assertTrue(JSONObject(index.formatResponse("화장실 어디예요?")).getBoolean("found"))

        // The same file imported again after it was edited: the old sections go, not pile up
        val edited = KnowledgeImporter.importFile("별빛안내.md", "# 운영시간\n평일 9시~18시\n\n## 주차\n지상 주차장 무료", updatedAt)
        index.replaceAll(edited.first().source, entriesOf(edited))
        assertEquals(2, index.count())
        assertTrue(index.search("화장실").isEmpty())
        assertTrue(JSONObject(index.formatResponse("운영시간")).getBoolean("found"))
        assertTrue(JSONObject(index.formatResponse("주차")).getBoolean("found"))

        // Another file stays alongside it
        val other = KnowledgeImporter.importFile("안내.txt", "예약은 전화로 받습니다.", updatedAt)
        index.replaceAll(other.first().source, entriesOf(other))
        assertEquals(3, index.count())

        // Remove takes every section of that file and nothing else
        assertTrue(index.purgeSource("file:별빛안내.md"))
        assertEquals(1, index.count())
        assertTrue(index.search("운영시간").isEmpty())
        assertTrue(JSONObject(index.formatResponse("예약")).getBoolean("found"))
    }

    @Test
    fun rowsOfOneFileLoadedFromTheDatabaseAllStay() {
        // After a restart the store reads each row back with its own id; several rows share one source
        val index = KnowledgeIndex()
        index.upsert(KnowledgeEntry(id = 1, sourceId = "file:a.md", title = "운영시간", body = "9시~18시", keywords = "운영시간"))
        index.upsert(KnowledgeEntry(id = 2, sourceId = "file:a.md", title = "휴무일", body = "매주 월요일", keywords = "휴무일"))
        assertEquals(2, index.count())
        assertTrue(JSONObject(index.formatResponse("운영시간")).getBoolean("found"))
        assertTrue(JSONObject(index.formatResponse("휴무일")).getBoolean("found"))
    }
}
