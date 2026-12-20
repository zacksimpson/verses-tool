package com.zacksimpson.verses

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TranslationFamilyTest {

    @Test
    fun `nasb editions share a family and abbreviation, label adds the year`() {
        val nasb = Translation.families.single { it.first().family == "NASB" }
        assertEquals(listOf(Translation.NASB, Translation.NASB95), nasb)
        assertEquals("NASB", Translation.NASB.abbreviation)
        assertEquals("NASB", Translation.NASB95.abbreviation)
        assertEquals("NASB 2020", Translation.NASB.label)
        assertEquals("NASB 1995", Translation.NASB95.label)
    }

    @Test
    fun `nasb 1995 reads from youversion version 100`() {
        assertEquals(TranslationSource.YouVersion(versionId = 100), Translation.NASB95.source)
        assertNotEquals(Translation.NASB.source, Translation.NASB95.source)
    }

    @Test
    fun `translations without editions are their own family`() {
        assertEquals(listOf(Translation.ESV), Translation.families.single { it.first().family == "ESV" })
        assertNull(Translation.ESV.edition)
        assertEquals("ESV", Translation.ESV.family)
        assertEquals("ESV", Translation.ESV.label)
    }

    @Test
    fun `every translation lands in exactly one family`() {
        assertEquals(Translation.entries.toSet(), Translation.families.flatten().toSet())
        assertEquals(Translation.entries.size, Translation.families.sumOf { it.size })
    }

    @Test
    fun `stored names for both nasb editions still resolve`() {
        assertEquals(Translation.NASB, Translation.fromNameOrDefault("NASB"))
        assertEquals(Translation.NASB95, Translation.fromNameOrDefault("NASB95"))
    }

    @Test
    fun `multi edition families label every edition`() {
        Translation.families.filter { it.size > 1 }.flatten().forEach {
            assertTrue(it.edition != null, "${it.name} needs an edition label")
        }
    }
}
