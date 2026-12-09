package com.zacksimpson.verses

import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
internal data class ApiBiblePassageData(val content: List<JsonElement> = emptyList())

@Serializable
internal data class ApiBiblePassageResponse(val data: ApiBiblePassageData = ApiBiblePassageData())

/**
 * parsing logic pulled out of [ApiBibleApi] so it's unit testable without network access.
 * api.bible's json content is a list of usfm-style paragraph blocks: style "q1"/"q2"/"q3"
 * is a poetry line at that indent, and bare "q" is indented too since csb uses it for the
 * lines under a "q1". "qr" is a refrain, indented the same. anything else is prose, and a block with
 * no verse tag at all (section headings, blank spacers) drops out on its own since it never
 * opens or extends a segment. a verse tag inside a block's items starts a new verse; any
 * other item continues whatever verse is currently open, whether that's earlier in the same
 * block or carried over from the block before. a verse only starts a new paragraph when its
 * tag is the first item of a prose block, since one block can hold more than one verse.
 */
internal object ApiBibleParsing {
    fun versesFromContent(content: List<JsonElement>): List<VerseSegment> {
        val segments = mutableListOf<VerseSegment>()

        for (blockElement in content) {
            val block = blockElement as? JsonObject ?: continue
            val items = block["items"] as? JsonArray ?: continue
            val style = block["attrs"]?.jsonObject?.get("style")?.jsonPrimitive?.contentOrNull.orEmpty()
            val isPoetic = style.startsWith("q")
            val indentLevel = when (style) { "q", "q2", "qr" -> 1; "q3" -> 2; else -> 0 }
            val line = StringBuilder()
            var firstItem = true

            fun flushLine() {
                if (line.isEmpty() || segments.isEmpty()) return
                val prefix = if (isPoetic) POETIC_LINE_MARKER + POETIC_INDENT_UNIT.repeat(indentLevel) else ""
                // csb glues words with non-breaking spaces, which stops lines wrapping between them
                val text = prefix + line.toString().replace('\u00a0', ' ').trim()
                line.clear()
                val last = segments.last()
                segments[segments.lastIndex] = last.copy(text = if (last.text.isEmpty()) text else "${last.text}\n$text")
            }

            for (item in items) {
                val obj = item as? JsonObject ?: continue
                val number = if (obj["name"]?.jsonPrimitive?.contentOrNull == "verse") {
                    obj["attrs"]?.jsonObject?.get("number")?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                } else {
                    null
                }
                if (number != null) {
                    flushLine()
                    segments.add(VerseSegment(number, "", startsNewParagraph = firstItem && !isPoetic))
                } else {
                    appendText(line, obj)
                }
                firstItem = false
            }
            flushLine()
        }
        return segments
    }

    // recurses into char-style tags (small caps, words-of-Jesus, ...) to flatten their
    // text, there's no styled-run support here so the style name itself is dropped. a
    // note tag's own text is a footnote marker, never part of the verse.
    private fun appendText(line: StringBuilder, obj: JsonObject) {
        if (obj["name"]?.jsonPrimitive?.contentOrNull == "note") return
        obj["text"]?.jsonPrimitive?.contentOrNull?.let(line::append)
        (obj["items"] as? JsonArray)?.forEach { (it as? JsonObject)?.let { child -> appendText(line, child) } }
    }
}

/**
 * client for api.bible (NLT, CSB, NKJV), hit with one shared key across all three since
 * they're licensed on the same account. content-type=json keeps paragraph/poetry structure
 * instead of a flattened blob; include-titles and include-notes are off since this app
 * doesn't show section headings or footnotes for any translation.
 */
internal class ApiBibleApi {
    private val client = createBibleApiHttpClient()

    suspend fun fetchVerseText(apiKey: String, bibleId: String, reference: String): Result<String> =
        fetchVerses(apiKey, bibleId, reference).mapCatching { verses -> joinVerseTexts(verses.map { it.text }) }

    /** same passage as [fetchVerseText] but keeps verse numbers and paragraph structure
     *  instead of flattening to one string. */
    suspend fun fetchVerses(apiKey: String, bibleId: String, reference: String): Result<List<VerseSegment>> = runCatching {
        val passageId = UsfmReference.toApiBiblePassageId(reference)
        val response = client.get(
            "https://rest.api.bible/v1/bibles/$bibleId/passages/$passageId" +
                "?content-type=json&include-titles=false&include-notes=false",
        ) {
            header("api-key", apiKey)
        }

        response.throwIfNotSuccess("API.Bible")

        val parsed: ApiBiblePassageResponse = response.body()
        ApiBibleParsing.versesFromContent(parsed.data.content).ifEmpty {
            throw IllegalStateException("API.Bible returned no verse markers for '$reference'.")
        }
    }

    fun close() {
        client.close()
    }
}
