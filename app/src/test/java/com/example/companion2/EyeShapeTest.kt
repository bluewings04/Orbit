package com.example.companion2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The eye shapes (Eyes → Eye shape): the ring look stays the default so existing settings keep
// working, and any odd saved value falls back to it instead of breaking the eyes.
class EyeShapeTest {
    @Test fun thereAreFourCuteShapesPlusTheRingDefault() {
        assertEquals("ring", EYE_SHAPE_RING)
        assertEquals(listOf("ring", "squircle", "sparkle", "pixel", "cat"), EYE_SHAPES)
        for (shape in EYE_SHAPES) assertEquals(shape, normalizeEyeShape(shape))
    }

    @Test fun unknownOrMessyNamesFallBackToRing() {
        assertEquals("ring", normalizeEyeShape(""))
        assertEquals("ring", normalizeEyeShape("   "))
        assertEquals("ring", normalizeEyeShape("diamond"))
        assertEquals("ring", normalizeEyeShape("ring<script>"))
    }

    @Test fun namesIgnoreCaseAndSpaces() {
        assertEquals("squircle", normalizeEyeShape(" Squircle "))
        assertEquals("sparkle", normalizeEyeShape("SPARKLE"))
        assertEquals("pixel", normalizeEyeShape("Pixel"))
        assertEquals("cat", normalizeEyeShape("Cat"))
    }

    @Test fun everyShapeHasALabel() {
        for (shape in EYE_SHAPES) {
            val label = EYE_SHAPE_LABELS[shape]
            assertNotNull("missing label for $shape", label)
            assertTrue("blank label for $shape", label!!.isNotBlank())
        }
        assertEquals(EYE_SHAPES.size, EYE_SHAPE_LABELS.size)
    }
}
