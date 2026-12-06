package com.zacksimpson.verses

import kotlin.test.Test
import kotlin.test.assertEquals

class VersePickerScreenTest {

    @Test
    fun `tapping the anchor again resolves to a single verse`() {
        assertEquals("John 3:16", resolvePassageReference("John", 3, anchor = 16, tapped = 16))
    }

    @Test
    fun `tapping a later verse resolves to a range`() {
        assertEquals("John 3:16-18", resolvePassageReference("John", 3, anchor = 16, tapped = 18))
    }

    @Test
    fun `tapping an earlier verse still resolves lo-to-hi`() {
        assertEquals("John 3:16-18", resolvePassageReference("John", 3, anchor = 18, tapped = 16))
    }

    @Test
    fun `title is just the chapter before a verse is picked`() {
        assertEquals("John 3", pickerTitle("John", 3, null))
    }

    @Test
    fun `title trails a dash while the range is open`() {
        assertEquals("John 3:16 \u2014", pickerTitle("John", 3, 16))
    }
}
