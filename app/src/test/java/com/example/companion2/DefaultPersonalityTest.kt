package com.example.companion2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The default personality is a safe, generic Korean visitor guide: no real place or office
// names and no personal details (this is a public repository), polite and short for voice,
// grounded in the loaded guide, and clear about emergencies and refusals.
class DefaultPersonalityTest {
    @Test fun theDefaultIsTheGenericKoreanGuide() {
        assertEquals(PERSONALITIES.getValue("Guide"), DEFAULT_PERSONALITY)
        assertTrue(DEFAULT_PERSONALITY.contains("존댓말"))
        assertTrue(DEFAULT_PERSONALITY.contains("search_knowledge"))
        assertTrue(DEFAULT_PERSONALITY.contains("119"))
        assertTrue(DEFAULT_PERSONALITY.contains("불이 났어요"))
        assertTrue(DEFAULT_PERSONALITY.contains("쓰러졌어요"))
        for (word in listOf("거절", "개인정보", "비밀번호", "한국어")) {
            assertTrue("missing: $word", DEFAULT_PERSONALITY.contains(word))
        }
    }

    @Test fun theDefaultNamesNoRealPlaceOrPersonalDetails() {
        val forbidden = listOf(
            "교육청", "교육원", "연수원", "학교", "세종", "조치원", "1단계", "테스트",
            "조대현", "대현", "010-", "korea.kr"
        )
        for (word in forbidden) {
            assertFalse("must not contain: $word", DEFAULT_PERSONALITY.contains(word))
        }
    }

    @Test fun everyPersonalityHasAKoreanChipLabel() {
        assertEquals(PERSONALITIES.keys, PERSONALITY_LABELS.keys)
        for ((key, label) in PERSONALITY_LABELS) {
            assertTrue("blank label for $key", label.isNotBlank())
            assertTrue("label for $key should be Korean: $label", label.any { it in '가'..'힣' })
        }
    }

    @Test fun eyeShapeChipsAreKorean() {
        assertEquals(
            linkedMapOf("ring" to "링", "squircle" to "둥근 네모", "sparkle" to "반짝이", "pixel" to "픽셀", "cat" to "고양이"),
            EYE_SHAPE_LABELS
        )
    }
}
