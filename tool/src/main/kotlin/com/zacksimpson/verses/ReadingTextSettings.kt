package com.zacksimpson.verses

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import kotlin.math.roundToInt
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeTokens

internal object ReadingTextPreferences {
    val FONT_STEP = intPreferencesKey("reading_font_step")
    val LINE_STEP = intPreferencesKey("reading_line_step")
    val PARAGRAPH_STEP = intPreferencesKey("reading_paragraph_step")
    val TYPEFACE_STEP = intPreferencesKey("reading_typeface_step")
}

// stored as a step index so a bad value just clamps. defaultStep is the old look
internal class StepSetting<T>(
    val key: Preferences.Key<Int>,
    val labels: List<String>,
    val values: List<T>,
    val defaultStep: Int,
) {
    val lastStep: Int get() = values.lastIndex

    fun clamp(step: Int): Int = step.coerceIn(0, lastStep)

    fun stepFrom(prefs: Preferences): Int = clamp(prefs[key] ?: defaultStep)

    fun valueAt(step: Int): T = values[clamp(step)]
}

internal object ReadingText {
    // multiplier on the theme's paragraph size
    val font = StepSetting(
        key = ReadingTextPreferences.FONT_STEP,
        labels = listOf("Smaller", "Small", "Default", "Large", "Larger", "Largest"),
        values = listOf(0.8f, 0.9f, 1f, 1.15f, 1.3f, 1.5f),
        defaultStep = 2,
    )

    // gap between wrapped lines
    val line = StepSetting(
        key = ReadingTextPreferences.LINE_STEP,
        labels = listOf("Tight", "Default", "Relaxed", "Loose"),
        values = listOf(0.dp, VERSE_WORD_VERTICAL_GAP, 8.dp, 12.dp),
        defaultStep = 1,
    )

    // extra gap above a paragraph break
    val typeface = StepSetting(
        key = ReadingTextPreferences.TYPEFACE_STEP,
        labels = ReadingTypeface.entries.map { it.label },
        values = ReadingTypeface.entries.toList(),
        defaultStep = 0,
    )

    val paragraph = StepSetting(
        key = ReadingTextPreferences.PARAGRAPH_STEP,
        labels = listOf("Small", "Default", "Large"),
        values = listOf(8.dp, PARAGRAPH_VERTICAL_GAP, 22.dp),
        defaultStep = 1,
    )
}

// default is the phone font, serif is bundled literata
internal enum class ReadingTypeface(val label: String) {
    Default("Default"),
    Serif("Serif"),
}

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(resId: Int): FontFamily = FontFamily(
    Font(resId, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(resId, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

private fun ReadingTypeface.family(): FontFamily? = when (this) {
    ReadingTypeface.Default -> null
    ReadingTypeface.Serif -> variableFamily(R.font.literata)
}

// resolved settings the renderers read
internal data class ReadingTextSettings(
    val fontScale: Float = ReadingText.font.valueAt(ReadingText.font.defaultStep),
    val lineGap: Dp = ReadingText.line.valueAt(ReadingText.line.defaultStep),
    val paragraphGap: Dp = ReadingText.paragraph.valueAt(ReadingText.paragraph.defaultStep),
    val typeface: ReadingTypeface = ReadingTypeface.Default,
)

internal fun Preferences.readingTextSettings(): ReadingTextSettings = ReadingTextSettings(
    fontScale = ReadingText.font.valueAt(ReadingText.font.stepFrom(this)),
    lineGap = ReadingText.line.valueAt(ReadingText.line.stepFrom(this)),
    paragraphGap = ReadingText.paragraph.valueAt(ReadingText.paragraph.stepFrom(this)),
    typeface = ReadingText.typeface.valueAt(ReadingText.typeface.stepFrom(this)),
)

// literata's line box is 1.485em vs akkurat's 1.2em, so it reads way looser. x heights
// already match. the text view ignores a line height override, so shrink each word's
// box and shift it up to land the baseline where akkurat's would
private const val LITERATA_BOX_HEIGHT = 1.2f / 1.485f
private const val LITERATA_BOX_SHIFT_UP = (1.177f - 0.955f) / 1.485f

// same line pitch as the default font, no-op for default
internal fun Modifier.matchingDefaultLineHeight(typeface: ReadingTypeface): Modifier =
    if (typeface == ReadingTypeface.Default) this
    else layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val height = (placeable.height * LITERATA_BOX_HEIGHT).roundToInt()
        val shiftUp = (placeable.height * LITERATA_BOX_SHIFT_UP).roundToInt()
        layout(placeable.width, height) { placeable.placeRelative(0, -shiftUp) }
    }

// last value seen, so later screens start with the real font instead of waiting on a read
private var lastTypeface: ReadingTypeface? = null

// null only before the very first read in this process
@Composable
internal fun rememberReadingTypeface(dataStore: DataStore<Preferences>): ReadingTypeface? {
    val prefs by dataStore.data.collectAsState(initial = null)
    prefs?.readingTextSettings()?.typeface?.let { lastTypeface = it }
    return prefs?.readingTextSettings()?.typeface ?: lastTypeface
}

// no font family override on the text view, so swap it through a nested theme
@Composable
internal fun WithTypeface(typeface: ReadingTypeface, content: @Composable () -> Unit) {
    val base = LightThemeTokens.typography
    val family = remember(typeface) { typeface.family() }
    val typography = remember(base, family) {
        if (family == null) base
        else base.copy(
            heading = base.heading.copy(fontFamily = family),
            paragraph = base.paragraph.copy(fontFamily = family),
            detail = base.detail.copy(fontFamily = family),
        )
    }
    LightTheme(colors = LightThemeTokens.colors, typography = typography, content = content)
}

// no font size override either, so scale sp through the density. dp spacing is untouched
@Composable
internal fun WithReadingText(settings: ReadingTextSettings, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val scaled = remember(density, settings.fontScale) {
        Density(density.density, density.fontScale * settings.fontScale)
    }
    CompositionLocalProvider(LocalDensity provides scaled) {
        WithTypeface(settings.typeface, content)
    }
}
