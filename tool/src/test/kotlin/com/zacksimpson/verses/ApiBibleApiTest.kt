package com.zacksimpson.verses

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** tests ApiBibleParsing against shapes confirmed live against rest.api.bible
 *  (content-type=json), trimmed of the verseId/verseOrgIds noise every item otherwise
 *  carries, rather than hitting the network. */
class ApiBibleApiTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun versesFrom(body: String): List<VerseSegment> {
        val parsed = json.decodeFromString<ApiBiblePassageResponse>(body)
        return ApiBibleParsing.versesFromContent(parsed.data.content)
    }

    @Test
    fun `a title and a blank spacer drop out without leaving an empty verse behind`() {
        // nlt psalm 23:1-3, include-titles left on for this one to prove the "d" and "b"
        // blocks never leak into the verse list even though they carry real text
        val body = """
            {"data":{"content":[
                {"name":"para","type":"tag","attrs":{"style":"d"},"items":[{"text":"A psalm of David.","type":"text"}]},
                {"name":"para","type":"tag","attrs":{"style":"b"},"items":[]},
                {"name":"para","type":"tag","attrs":{"style":"q1"},"items":[
                    {"name":"verse","type":"tag","attrs":{"number":"1"},"items":[{"text":"1","type":"text"}]},
                    {"text":"The ","type":"text"},
                    {"name":"char","type":"tag","attrs":{"style":"nd"},"items":[{"text":"Lord","type":"text"}]},
                    {"text":" is my shepherd;","type":"text"}
                ]},
                {"name":"para","type":"tag","attrs":{"style":"q2","vid":"PSA 23:1"},"items":[
                    {"text":"I have all that I need.","type":"text"}
                ]},
                {"name":"para","type":"tag","attrs":{"style":"q2"},"items":[
                    {"name":"verse","type":"tag","attrs":{"number":"3"},"items":[{"text":"3","type":"text"}]},
                    {"text":"He renews my strength.","type":"text"}
                ]},
                {"name":"para","type":"tag","attrs":{"style":"q1","vid":"PSA 23:3"},"items":[
                    {"text":"He guides me along right paths,","type":"text"}
                ]},
                {"name":"para","type":"tag","attrs":{"style":"q2","vid":"PSA 23:3"},"items":[
                    {"text":"bringing honor to his name.","type":"text"}
                ]}
            ]}}
        """.trimIndent()

        val verses = versesFrom(body)

        assertEquals(listOf(1, 3), verses.map { it.number })
        for (verse in verses) assertFalse("A psalm of David." in verse.text, "the title leaked into verse ${verse.number}")

        // "nd" (small caps LORD) flattens straight into the line, no style markup kept
        assertEquals(
            listOf(VerseLine(0, "The Lord is my shepherd;"), VerseLine(1, "I have all that I need.")),
            linesFromVerseText(verses[0].text),
        )
        // verse 3 starts one indent level deeper (q2) than it continues at (q1), the real
        // print layout, not a simplified always-level-0 assumption
        assertEquals(
            listOf(
                VerseLine(1, "He renews my strength."),
                VerseLine(0, "He guides me along right paths,"),
                VerseLine(1, "bringing honor to his name."),
            ),
            linesFromVerseText(verses[1].text),
        )
    }

    @Test
    fun `two verses sharing one prose block keep only the first as a new paragraph`() {
        // nlt john 3:1-2, a real shared "p" block: verse 2's tag sits mid-block right
        // after verse 1's own text, not at the start of its own block
        val body = """
            {"data":{"content":[
                {"name":"para","type":"tag","attrs":{"style":"p"},"items":[
                    {"name":"verse","type":"tag","attrs":{"number":"1"},"items":[{"text":"1","type":"text"}]},
                    {"text":"There was a man named Nicodemus, a Jewish religious leader who was a Pharisee. ","type":"text"},
                    {"name":"verse","type":"tag","attrs":{"number":"2"},"items":[{"text":"2","type":"text"}]},
                    {"text":"After dark one evening, he came to speak with Jesus.","type":"text"}
                ]}
            ]}}
        """.trimIndent()

        val verses = versesFrom(body)

        assertEquals(listOf(1, 2), verses.map { it.number })
        assertTrue(verses[0].startsNewParagraph, "verse 1 opens the block")
        assertFalse(verses[1].startsNewParagraph, "verse 2 continues verse 1's own block")
        assertEquals("There was a man named Nicodemus, a Jewish religious leader who was a Pharisee.", verses[0].text)
        assertEquals("After dark one evening, he came to speak with Jesus.", verses[1].text)
        for (verse in verses) assertFalse(isPoeticText(verse.text))
    }

    @Test
    fun `a words-of-Jesus run flattens into the verse with no leftover markup`() {
        // nlt john 3:3, "wj" is a char-style tag the same way "nd" is, just a different
        // style name, confirms appendText recurses generically rather than special-casing nd
        val body = """
            {"data":{"content":[
                {"name":"para","type":"tag","attrs":{"style":"p"},"items":[
                    {"name":"verse","type":"tag","attrs":{"number":"3"},"items":[{"text":"3","type":"text"}]},
                    {"text":"Jesus replied, ","type":"text"},
                    {"name":"char","type":"tag","attrs":{"style":"wj"},"items":[{"text":"“unless you are born again,","type":"text"}]},
                    {"text":" ","type":"text"},
                    {"name":"char","type":"tag","attrs":{"style":"wj"},"items":[{"text":"you cannot see the Kingdom of God.”","type":"text"}]}
                ]}
            ]}}
        """.trimIndent()

        val verses = versesFrom(body)

        assertEquals(
            "Jesus replied, “unless you are born again, you cannot see the Kingdom of God.”",
            verses.single().text,
        )
    }

    @Test
    fun `csb bare q lines indent under q1 and lose their non-breaking spaces`() {
        // csb psalm 23:1
        val body = """
            {"data":{"content":[
                {"name":"para","type":"tag","attrs":{"style":"q1"},"items":[
                    {"name":"verse","type":"tag","attrs":{"number":"1"},"items":[{"text":"1","type":"text"}]},
                    {"text":"The Lord is my\u00a0shepherd;\u00a0","type":"text"}
                ]},
                {"name":"para","type":"tag","attrs":{"style":"q"},"items":[
                    {"text":"I have what I\u00a0need.\u00a0","type":"text"}
                ]}
            ]}}
        """.trimIndent()

        assertEquals(
            listOf(VerseLine(0, "The Lord is my shepherd;"), VerseLine(1, "I have what I need.")),
            linesFromVerseText(versesFrom(body).single().text),
        )
    }

    @Test
    fun `a qr refrain indents under its line`() {
        // csb psalm 136:1
        val body = """
            {"data":{"content":[
                {"name":"para","type":"tag","attrs":{"style":"q1"},"items":[
                    {"name":"verse","type":"tag","attrs":{"number":"1"},"items":[{"text":"1","type":"text"}]},
                    {"text":"Give thanks to the Lord, for he is good.","type":"text"}
                ]},
                {"name":"para","type":"tag","attrs":{"style":"qr"},"items":[
                    {"text":"His faithful love endures forever.","type":"text"}
                ]}
            ]}}
        """.trimIndent()

        assertEquals(listOf(0, 1), linesFromVerseText(versesFrom(body).single().text).map { it.indentLevel })
    }
}
