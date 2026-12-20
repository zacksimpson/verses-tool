package com.zacksimpson.verses

import androidx.datastore.preferences.core.preferencesOf
import kotlin.test.Test
import kotlin.test.assertEquals

class ReadingTextSettingsTest {

    @Test
    fun `nothing stored gives the original look`() {
        val settings = preferencesOf().readingTextSettings()
        assertEquals(ReadingTextSettings(), settings)
        assertEquals(1f, settings.fontScale)
        assertEquals(VERSE_WORD_VERTICAL_GAP, settings.lineGap)
        assertEquals(PARAGRAPH_VERTICAL_GAP, settings.paragraphGap)
        assertEquals(ReadingTypeface.Default, settings.typeface)
    }

    @Test
    fun `stored steps map to their values`() {
        val prefs = preferencesOf(
            ReadingTextPreferences.FONT_STEP to 5,
            ReadingTextPreferences.LINE_STEP to 0,
        )
        val settings = prefs.readingTextSettings()
        assertEquals(1.5f, settings.fontScale)
        assertEquals(0f, settings.lineGap.value)
    }

    @Test
    fun `out of range steps clamp`() {
        val prefs = preferencesOf(
            ReadingTextPreferences.FONT_STEP to 99,
            ReadingTextPreferences.PARAGRAPH_STEP to -3,
        )
        val settings = prefs.readingTextSettings()
        assertEquals(1.5f, settings.fontScale)
        assertEquals(8f, settings.paragraphGap.value)
    }

    @Test
    fun `stored typeface step maps to its typeface`() {
        val prefs = preferencesOf(ReadingTextPreferences.TYPEFACE_STEP to 1)
        assertEquals(ReadingTypeface.Serif, prefs.readingTextSettings().typeface)
    }
}
