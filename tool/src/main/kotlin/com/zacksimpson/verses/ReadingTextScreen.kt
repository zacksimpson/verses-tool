package com.zacksimpson.verses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.Preferences
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightScrollView
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import kotlinx.coroutines.launch

private val SAMPLE_VERSES = listOf(
    VerseSegment(1, "In the beginning God created the heavens and the earth."),
    VerseSegment(2, "The earth was without form and void, and darkness was over the face of the deep."),
    VerseSegment(3, "And God said, \"Let there be light,\" and there was light.", startsNewParagraph = true),
)

// tap a row to step to the next option, wraps around. preview is live.
// initialPrefs is the caller's settled read, shown until our own read lands
class ReadingTextScreen(
    sealedActivity: SealedLightActivity,
    private val initialPrefs: Preferences,
) : SimpleLightScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val themeColors by LightThemeController.colors.collectAsState()
        val prefs by lightContext.dataStore.data.collectAsState(initial = initialPrefs)
        val scope = rememberCoroutineScope()
        val settings = prefs.readingTextSettings()

        fun cycle(setting: StepSetting<*>) {
            val next = if (setting.stepFrom(prefs) >= setting.lastStep) 0 else setting.stepFrom(prefs) + 1
            scope.launch { lightContext.dataStore.edit { it[setting.key] = next } }
        }

        LightTheme(colors = themeColors) {
            SwipeBackContainer(onSwipeBack = { goBack(Unit) }) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LightThemeTokens.colors.background),
                ) {
                    LightTopBar(
                        leftButton = LightBarButton.LightIcon(LightIcons.BACK, onClick = { goBack(Unit) }),
                        center = LightTopBarCenter.Text("Layout"),
                        modifier = Modifier.padding(bottom = 0.5f.gridUnitsAsDp()),
                    )

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LightScrollView(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 1.5f.gridUnitsAsDp()),
                        ) {
                            Column {
                                SettingsValueRow(
                                    label = "Font Size",
                                    value = ReadingText.font.labels[ReadingText.font.stepFrom(prefs)],
                                    onClick = { cycle(ReadingText.font) },
                                )
                                SettingsValueRow(
                                    label = "Line Spacing",
                                    value = ReadingText.line.labels[ReadingText.line.stepFrom(prefs)],
                                    onClick = { cycle(ReadingText.line) },
                                )
                                SettingsValueRow(
                                    label = "Paragraph Spacing",
                                    value = ReadingText.paragraph.labels[ReadingText.paragraph.stepFrom(prefs)],
                                    onClick = { cycle(ReadingText.paragraph) },
                                )
                                SettingsValueRow(
                                    label = "Font",
                                    value = ReadingText.typeface.labels[ReadingText.typeface.stepFrom(prefs)],
                                    onClick = { cycle(ReadingText.typeface) },
                                )
                                LightText(
                                    text = "Preview",
                                    variant = LightTextVariant.Paragraph,
                                    modifier = Modifier.padding(top = 1f.gridUnitsAsDp(), bottom = 0.5f.gridUnitsAsDp()),
                                )
                                NumberedVerseText(
                                    verses = SAMPLE_VERSES,
                                    settings = settings,
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 1.5f.gridUnitsAsDp()),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
