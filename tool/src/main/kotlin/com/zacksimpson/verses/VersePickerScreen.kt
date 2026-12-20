package com.zacksimpson.verses

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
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
import com.thelightphone.sdk.ui.lightClickable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val VERSE_GRID_COLUMNS = 4

private sealed class ResolveState {
    data object Idle : ResolveState()
    data object Resolving : ResolveState()
    data class Error(val message: String) : ResolveState()
}

/** resolves the anchor and tapped verse into a reference string. order doesn't matter,
 *  and tapping the anchor again resolves to a single verse instead of a same-start range. */
internal fun resolvePassageReference(book: String, chapter: Int, anchor: Int, tapped: Int): String {
    val lo = minOf(anchor, tapped)
    val hi = maxOf(anchor, tapped)
    return if (lo == hi) "$book $chapter:$lo" else "$book $chapter:$lo-$hi"
}

/** "John 3", then "John 3:16" with a long trailing dash while the range is open. */
internal fun pickerTitle(book: String, chapter: Int, anchor: Int?): String =
    if (anchor == null) "$book $chapter" else "$book $chapter:$anchor \u2014"

/**
 * fourth screen of the lookup flow, a grid of verse numbers for [book] [chapter]. the
 * grid is static (BibleBooks' baked-in verse counts) so it renders instantly with no
 * network round trip. confirming a verse or range triggers one fetchVerses call using the
 * selected translation, then hands off to PassageScreen. LookupRateLimiter's
 * daily backstop runs before every fetch.
 *
 * tapping a verse number anchors a range start (underlined), tapping another closes the
 * range and resolves it. tapping the anchor again resolves to that single verse.
 * long-pressing a verse skips the range dance and resolves straight to that one verse.
 * once a verse is anchored the top bar shows an open ended reference.
 */
class VersePickerScreen(
    sealedActivity: SealedLightActivity,
    private val book: String,
    private val chapter: Int,
) : SimpleLightScreen<Boolean>(sealedActivity) {

    @Composable
    override fun Content() {
        val themeColors by LightThemeController.colors.collectAsState()
        val scope = rememberCoroutineScope()
        // scoped to the screen, not per-tap, so picking multiple verses reuses the same http client
        val fetcher = remember { VerseFetcher(lightContext.dataStore) }
        DisposableEffect(Unit) {
            onDispose { fetcher.close() }
        }
        val verseCount = remember(book, chapter) {
            BibleBooks.all.first { it.name == book }.versesPerChapter[chapter - 1]
        }
        val rows = remember(verseCount) { (1..verseCount).chunked(VERSE_GRID_COLUMNS) }
        var rangeStart by remember { mutableStateOf<Int?>(null) }
        var resolveState by remember { mutableStateOf<ResolveState>(ResolveState.Idle) }

        fun confirmSelection(anchor: Int, tapped: Int) {
            val reference = resolvePassageReference(book, chapter, anchor, tapped)
            resolveState = ResolveState.Resolving
            scope.launch {
                val prefs = lightContext.dataStore.data.first()
                val translation = prefs.selectedTranslation()
                if (!fetcher.isConfigured(translation)) {
                    resolveState = ResolveState.Error(fetcher.missingKeyMessage(translation))
                    return@launch
                }
                val rateLimiter = LookupRateLimiter(lightContext.dataStore)
                if (!rateLimiter.shouldAllowLookup(translation)) {
                    resolveState = ResolveState.Error(dailyLimitReachedMessage(translation))
                    return@launch
                }
                val result = fetcher.fetchVerses(translation, reference)
                result.fold(
                    onSuccess = { verses ->
                        rateLimiter.recordLookup(translation)
                        navigateTo(
                            screenFactory = { PassageScreen(it, reference, verses, translation) },
                        )
                        resolveState = ResolveState.Idle
                    },
                    onFailure = {
                        resolveState = ResolveState.Error("Couldn't load $reference. Try again shortly.")
                    },
                )
            }
        }

        LightTheme(colors = themeColors) {
            SwipeBackContainer(onSwipeBack = { goBack(false) }) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LightThemeTokens.colors.background),
                ) {
                    LightTopBar(
                        leftButton = LightBarButton.LightIcon(LightIcons.BACK, onClick = { goBack(false) }),
                        center = LightTopBarCenter.Text(pickerTitle(book, chapter, rangeStart)),
                        modifier = Modifier.padding(bottom = 1f.gridUnitsAsDp()),
                    )

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (val resolving = resolveState) {
                            is ResolveState.Resolving -> LightText(
                                text = "Loading…",
                                variant = LightTextVariant.Copy,
                                modifier = Modifier.padding(horizontal = 1.5f.gridUnitsAsDp()),
                            )

                            is ResolveState.Error -> LightText(
                                text = "${resolving.message}\n\nTap to try again.",
                                variant = LightTextVariant.Copy,
                                modifier = Modifier
                                    .padding(horizontal = 1.5f.gridUnitsAsDp())
                                    .lightClickable { resolveState = ResolveState.Idle },
                            )

                            is ResolveState.Idle -> {
                                LightScrollView(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(start = 1.5f.gridUnitsAsDp()),
                                ) {
                                    Column {
                                        rows.forEach { row ->
                                            Row(modifier = Modifier.fillMaxWidth()) {
                                                row.forEach { number ->
                                                    VerseCell(
                                                        number = number,
                                                        isAnchor = number == rangeStart,
                                                        onClick = {
                                                            val anchor = rangeStart
                                                            if (anchor == null) {
                                                                rangeStart = number
                                                            } else {
                                                                rangeStart = null
                                                                confirmSelection(anchor, number)
                                                            }
                                                        },
                                                        onLongClick = {
                                                            val anchor = rangeStart
                                                            if (anchor == null) {
                                                                confirmSelection(number, number)
                                                            } else {
                                                                // already mid-range-selection, so a long-press just
                                                                // closes the range like a normal tap would, never
                                                                // jumps to a single verse
                                                                rangeStart = null
                                                                confirmSelection(anchor, number)
                                                            }
                                                        },
                                                    )
                                                }
                                                repeat(VERSE_GRID_COLUMNS - row.size) {
                                                    Box(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // hidden while loading so it doesn't linger on the way to the passage
                    if (resolveState !is ResolveState.Resolving) {
                        LightBottomBar(
                            items = listOf(
                                LightBarButton.LightIcon(
                                    icon = LightIcons.CLOSE,
                                    onClick = { goBack(true) },
                                    contentDescription = "Close",
                                ),
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.VerseCell(number: Int, isAnchor: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Box(
        modifier = Modifier
            .weight(1f)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(vertical = 0.75f.gridUnitsAsDp()),
        contentAlignment = Alignment.Center,
    ) {
        // min intrinsic width so the underline matches the number
        Column(modifier = Modifier.width(IntrinsicSize.Min), horizontalAlignment = Alignment.CenterHorizontally) {
            LightText(text = number.toString(), variant = LightTextVariant.Subtitle)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.67.dp)
                    .background(if (isAnchor) LightThemeTokens.colors.content else Color.Transparent),
            )
        }
    }
}
