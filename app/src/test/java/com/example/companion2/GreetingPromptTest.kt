package com.example.companion2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The arrival greeting: the warm Korean hello Orbit says when a person walks up. The text can
// be changed in settings; a blank setting falls back to the default, and the prompt always
// keeps the stay-quiet rule so background talk isn't answered.
class GreetingPromptTest {
    @Test fun theDefaultGreetingIsTheKoreanHello() {
        assertEquals("안녕하세요! 혹시 찾으시는 곳이 있으신가요?", DEFAULT_GREETING)
        assertEquals(DEFAULT_GREETING, greetingTextOr(""))
        assertEquals(DEFAULT_GREETING, greetingTextOr("   "))
        assertEquals(DEFAULT_GREETING, greetingTextOr("\n\t "))
        assertEquals("안녕하세요!", greetingTextOr("  안녕하세요!  "))
    }

    @Test fun theDefaultPromptMatchesTheGreetingConstant() {
        assertEquals(GREETING, greetingPrompt(""))
        assertEquals(GREETING, greetingPrompt("  "))
        assertEquals(GREETING, greetingPrompt(DEFAULT_GREETING))
        assertTrue(GREETING.startsWith(GREETING_START))
    }

    @Test fun aCustomGreetingIsSpokenInKorean() {
        val prompt = greetingPrompt("어서 오세요, 반갑습니다!")
        assertTrue(prompt.contains("Warmly say in Korean"))
        assertTrue(prompt.contains("\"어서 오세요, 반갑습니다!\""))
        assertTrue(prompt.startsWith(GREETING_START))
        assertTrue(prompt.endsWith(")"))
    }

    @Test fun theStayQuietRuleAlwaysStays() {
        for (text in listOf("", "  ", DEFAULT_GREETING, "Hi there!")) {
            val prompt = greetingPrompt(text)
            assertTrue(prompt.contains("stay quiet until they actually speak to you"))
            assertTrue(prompt.contains("sounds around the room aren't for you"))
        }
    }

    @Test fun quotesAndNewlinesAreCleanedToKeepThePromptWhole() {
        val prompt = greetingPrompt("  안녕 \"하세요\"\n찾으시나요?  ")
        assertTrue(prompt.contains("\"안녕 '하세요' 찾으시나요?\""))
        assertFalse(prompt.contains("\n"))
    }
}
