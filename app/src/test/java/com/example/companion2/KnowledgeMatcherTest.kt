package com.example.companion2

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The guide lookup must find short keywords, misspelled or spoken words, and say "no match"
// (never guess) for anything the sample pages don't cover.
class KnowledgeMatcherTest {
    private val sample = SAMPLE_GUIDE

    private fun response(query: String, entries: List<KnowledgeEntry> = sample): JSONObject =
        JSONObject(KnowledgeMatcher.formatResponse(KnowledgeMatcher.search(query, entries)))

    @Test
    fun oneOrTwoLetterKeywordsMatchTheirPage() {
        val expected = mapOf(
            "주차" to "sample:parking",
            "층수" to "sample:floors",
            "입구" to "sample:location",
            "요금" to "sample:fees",
            "휴무" to "sample:closed",
            "예약" to "sample:booking",
            "위치" to "sample:location"
        )
        for ((query, sourceId) in expected) {
            val json = response(query)
            assertTrue("'$query' should be found", json.getBoolean("found"))
            val matches = json.getJSONArray("matches")
            assertEquals("'$query' best match", sourceId, matches.getJSONObject(0).getString("sourceId"))
        }
    }

    @Test
    fun typosAndSynonymsMatch() {
        val expected = mapOf(
            "주타장 있어?" to "sample:parking",
            "화장실 몆층?" to "sample:floors",
            "오르비, 문닫는시간?" to "sample:closed",
            "차 댈 데 있어?" to "sample:parking",
            "언제 문 열어요?" to "sample:hours",
            "엘베 어디 쪽이에요?" to "sample:floors",
            "정문이 어디예요?" to "sample:location",
            "가격 얼마예요?" to "sample:fees",
            "접수는 어떻게 해요?" to "sample:booking",
            "쉬는 날이 언제예요?" to "sample:closed",
            "화장실 위치" to "sample:floors",
            "출입구가 어디죠?" to "sample:location"
        )
        for ((query, sourceId) in expected) {
            val json = response(query)
            assertTrue("'$query' should be found", json.getBoolean("found"))
            val matches = json.getJSONArray("matches")
            assertEquals("'$query' best match", sourceId, matches.getJSONObject(0).getString("sourceId"))
        }
    }

    @Test
    fun normalizationRemovesParticlesAndFixesSpokenWords() {
        assertEquals("주차", KnowledgeMatcher.normalizeQuery("주타장 있어?"))
        assertEquals("화장실 층수", KnowledgeMatcher.normalizeQuery("화장실 몆층?"))
        assertEquals("휴무", KnowledgeMatcher.normalizeQuery("오르비, 문닫는시간?"))
        assertEquals("주차", KnowledgeMatcher.normalizeQuery("차 댈 데 있어?"))
    }

    @Test
    fun noMatchNeverHallucinates() {
        val questions = listOf(
            "내일 세미나 강사 이름 뭐야?",
            "식권은 어디서 사요?",
            "지난달 매출 얼마예요?",
            "오늘 날씨 어때?",
            "점심 메뉴 추천해 줘",
            "3층 주차장 어디야?"
        )
        for (query in questions) {
            assertTrue("'$query' should not match", KnowledgeMatcher.search(query, sample).isEmpty())
            val json = response(query)
            assertFalse("'$query' found must be false", json.getBoolean("found"))
            assertFalse("'$query' must not carry matches", json.has("matches"))
            assertEquals(KnowledgeMatcher.NO_MATCH_INSTRUCTION, json.getString("instruction"))
        }
    }

    @Test
    fun responseHasAtMostThreeMatchesWithTitleBodyAndSource() {
        val json = response("1층")
        assertTrue(json.getBoolean("found"))
        val matches = json.getJSONArray("matches")
        assertTrue(matches.length() in 1..KnowledgeMatcher.DEFAULT_LIMIT)
        for (i in 0 until matches.length()) {
            val match = matches.getJSONObject(i)
            assertTrue(match.getString("title").isNotEmpty())
            assertTrue(match.getString("body").isNotEmpty())
            assertTrue(match.getString("sourceId").startsWith("sample:"))
        }
    }

    @Test
    fun searchKeepsAtMostTheLimit() {
        val entries = (1..5).map { n ->
            KnowledgeEntry(id = n.toLong(), sourceId = "sample:$n", title = "안내 $n", body = "안내문 $n", keywords = "안내")
        }
        assertEquals(3, KnowledgeMatcher.search("안내", entries).size)
        assertEquals(2, KnowledgeMatcher.search("안내", entries, limit = 2).size)
    }

    @Test
    fun purgeRemovesAPageImmediately() {
        val index = KnowledgeIndex()
        for (entry in sample) index.upsert(entry)
        assertEquals(sample.size, index.count())
        assertTrue(JSONObject(index.formatResponse("주차")).getBoolean("found"))

        index.purgeSource("sample:parking")
        assertEquals(sample.size - 1, index.count())
        assertFalse(JSONObject(index.formatResponse("주차")).getBoolean("found"))
        assertFalse(JSONObject(index.formatResponse("주타장 있어?")).getBoolean("found"))
        // The other pages stay
        assertTrue(JSONObject(index.formatResponse("예약")).getBoolean("found"))

        index.purgeAll()
        assertEquals(0, index.count())
        assertFalse(JSONObject(index.formatResponse("예약")).getBoolean("found"))
    }

    @Test
    fun sameSourceReplacesTheOldPage() {
        val index = KnowledgeIndex()
        index.upsert(KnowledgeEntry(sourceId = "sample:parking", title = "주차 안내", body = "지상 주차장이 있습니다.", keywords = "주차"))
        assertTrue(JSONObject(index.formatResponse("주차")).getBoolean("found"))
        index.replace("sample:parking", "주차 안내", "주차장이 없어졌습니다.", "주차")
        assertEquals(1, index.count())
        val json = JSONObject(index.formatResponse("주차"))
        assertTrue(json.getBoolean("found"))
        assertEquals("주차장이 없어졌습니다.", json.getJSONArray("matches").getJSONObject(0).getString("body"))
    }
}
