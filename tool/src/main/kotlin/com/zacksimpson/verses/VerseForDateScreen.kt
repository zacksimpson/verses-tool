package com.zacksimpson.verses

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.flow.first
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcon
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightScrollView
import com.thelightphone.sdk.ui.LightSurfaceScheme
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import java.time.LocalDate

/** shows the verse for a specific past date, looked up live with no caching since
 *  this is a low-frequency lookup. no back arrow, since it read as going to the previous
 *  day. the calendar icon goes back to the calendar and the x closes out to home. */
class VerseForDateScreen(
    sealedActivity: SealedLightActivity,
    private val dateStr: String,
) : SimpleLightScreen<Boolean>(sealedActivity) {

    @Composable
    override fun Content() {
        val themeColors by LightThemeController.colors.collectAsState()
        var state by remember { mutableStateOf<VerseUiState>(VerseUiState.Loading) }
        val notesRepo = remember { VerseNotesRepository(lightContext.dataStore) }
        val notes by notesRepo.notes.collectAsState(initial = emptyList())
        val hasNote = remember(notes, dateStr) { notes.any { it.date == dateStr } }
        // guards against a fast double-tap pushing two PassageScreen instances
        var isJumpingToChapter by remember { mutableStateOf(false) }

        LaunchedEffect(dateStr) {
            val prefs = lightContext.dataStore.data.first()
            val translation = prefs.selectedTranslation()
            val fetcher = VerseFetcher(lightContext.dataStore)

            try {
                if (!fetcher.isConfigured(translation)) {
                    state = VerseUiState.ConfigError(fetcher.missingKeyMessage(translation))
                    return@LaunchedEffect
                }

                // same daily backstop the lookup flow uses. this screen fetches live every
                // time, so without it browsing the calendar fast could burn through the
                // shared api budget
                val rateLimiter = LookupRateLimiter(lightContext.dataStore)
                if (!rateLimiter.shouldAllowLookup(translation)) {
                    state = VerseUiState.ConfigError(dailyLimitReachedMessage(translation))
                    return@LaunchedEffect
                }

                val reference = VerseSelector.referenceForDate(LocalDate.parse(dateStr))
                val result = fetcher.fetchVerseText(translation, reference)
                state = result.fold(
                    onSuccess = { text ->
                        rateLimiter.recordLookup(translation)
                        VerseUiState.Loaded(reference = reference, text = text, translation = translation)
                    },
                    onFailure = { VerseUiState.ConfigError("Couldn't load that day's verse. Try again shortly.") },
                )
            } finally {
                // in a finally so this still runs if the coroutine is cancelled mid-fetch,
                // e.g. navigating to another date before this request completes
                fetcher.close()
            }
        }

        LightTheme(colors = themeColors) {
            SwipeBackContainer(onSwipeBack = { goBack(false) }) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LightThemeTokens.colors.background),
                ) {
                    val recentsIcon = if (LightThemeTokens.surfaceScheme == LightSurfaceScheme.Dark) {
                        R.drawable.ic_recents_white
                    } else {
                        R.drawable.ic_recents_black
                    }

                    LightTopBar(
                        leftButton = LightBarButton.Icon(
                            painter = painterResource(recentsIcon),
                            onClick = { goBack(false) },
                            // same icon and size as the calendar button on home
                            sizeUnits = 1.5f,
                            contentDescription = "Back to the calendar",
                        ),
                        center = LightTopBarCenter.Text(formatDisplayDate(dateStr)),
                        modifier = Modifier.padding(bottom = 0.5f.gridUnitsAsDp()),
                    )

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (val mode = state) {
                            is VerseUiState.Loading -> {
                                LightText(
                                    text = "Loading…",
                                    variant = LightTextVariant.Copy,
                                    modifier = Modifier.padding(horizontal = 1.5f.gridUnitsAsDp()),
                                )
                            }

                            is VerseUiState.ConfigError -> {
                                LightText(
                                    text = mode.message,
                                    variant = LightTextVariant.Copy,
                                    modifier = Modifier.padding(horizontal = 1.5f.gridUnitsAsDp()),
                                )
                            }

                            is VerseUiState.Loaded -> {
                                LightScrollView(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(start = 1.5f.gridUnitsAsDp()),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 1.5f.gridUnitsAsDp()),
                                    ) {
                                        VerseText(
                                        typeface = rememberReadingTypeface(lightContext.dataStore),
                                            text = mode.text,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .combinedClickable(
                                                    interactionSource = null,
                                                    indication = null,
                                                    onClick = {},
                                                    onLongClick = {
                                                        navigateTo(
                                                            screenFactory = {
                                                                VerseActionsScreen(
                                                                    it,
                                                                    dateStr,
                                                                    mode.reference,
                                                                    mode.text,
                                                                    mode.translation,
                                                                )
                                                            },
                                                        )
                                                    },
                                                )
                                                .padding(bottom = 0.5f.gridUnitsAsDp()),
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.lightClickable(
                                                onClick = {
                                                    if (!isJumpingToChapter) {
                                                        bookAndChapterFrom(mode.reference)?.let { (book, chapter) ->
                                                            isJumpingToChapter = true
                                                            navigateTo(
                                                                screenFactory = {
                                                                    PassageScreen(it, "$book $chapter", null, mode.translation)
                                                                },
                                                                resultCallback = { isJumpingToChapter = false },
                                                            )
                                                        }
                                                    }
                                                },
                                            ),
                                        ) {
                                            LightText(
                                                text = "${mode.reference} (${mode.translation.abbreviation})",
                                                variant = LightTextVariant.Copy,
                                            )
                                            if (hasNote) {
                                                LightIcon(
                                                    icon = LightIcons.PENCIL,
                                                    size = 1f,
                                                    modifier = Modifier.padding(start = 0.4f.gridUnitsAsDp()),
                                                    contentDescription = "Note saved",
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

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
