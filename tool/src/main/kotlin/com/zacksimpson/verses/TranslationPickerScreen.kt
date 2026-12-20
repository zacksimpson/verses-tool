package com.zacksimpson.verses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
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
import com.thelightphone.sdk.ui.lightClickable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** the translation selection UI, parameterized on which preference it reads/writes and
 *  the top bar title. offers every translation by default, but a caller can pass a
 *  narrower list. a family with several editions is one row that opens this same screen
 *  narrowed to those editions, and [onPicked] tells the parent a pick happened. */
class TranslationPickerScreen(
    sealedActivity: SealedLightActivity,
    private val title: String,
    private val preferenceKey: Preferences.Key<String>,
    private val currentSelection: (Preferences) -> Translation,
    private val options: List<Translation> = Translation.entries,
    private val groupEditions: Boolean = true,
    private val onPicked: () -> Unit = {},
) : SimpleLightScreen<Unit>(sealedActivity) {

    // set when the edition screen made a pick, so this one closes too
    private var childPicked = false

    // not rememberCoroutineScope, that one is cancelled while the key screens cover this one
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onScreenDestroy() {
        scope.cancel()
    }

    private fun select(translation: Translation) {
        scope.launch {
            lightContext.dataStore.edit { p -> p[preferenceKey] = translation.name }
            onPicked()
            goBack(Unit)
        }
    }

    /** selects [translation], or sends the user to key signup first if it needs a key */
    private fun pick(translation: Translation, prefs: Preferences?, onSelecting: () -> Unit) {
        val service = translation.apiKeyService()
        if (service != null && prefs?.let(service::isSetIn) != true) {
            navigateTo(
                screenFactory = { ApiKeyHelpScreen(it, service, initialKeySet = false) },
                resultCallback = {
                    scope.launch {
                        if (service.isSetIn(lightContext.dataStore.data.first())) {
                            select(translation)
                        }
                    }
                },
            )
        } else {
            onSelecting()
            select(translation)
        }
    }

    @Composable
    override fun Content() {
        val themeColors by LightThemeController.colors.collectAsState()
        val prefs by lightContext.dataStore.data.collectAsState(initial = null)
        // null (nothing highlighted) instead of guessing a default while prefs is still
        // loading, the right default differs per caller and isn't knowable generically here
        val selected = prefs?.let(currentSelection)
        // guards against a fast double-tap firing two goBack() calls, the second would
        // pop whatever screen is now on top
        var isSelecting by remember { mutableStateOf(false) }

        LightTheme(colors = themeColors) {
            SwipeBackContainer(onSwipeBack = { goBack(Unit) }) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LightThemeTokens.colors.background),
                ) {
                    LightTopBar(
                        leftButton = LightBarButton.LightIcon(LightIcons.BACK, onClick = { goBack(Unit) }),
                        center = LightTopBarCenter.Text(title),
                        modifier = Modifier.padding(bottom = 1f.gridUnitsAsDp()),
                    )

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LightScrollView(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 1.5f.gridUnitsAsDp()),
                        ) {
                            Column {
                                val groups = if (groupEditions) options.groupBy { it.family }.values.toList() else options.map { listOf(it) }
                                groups.forEach { group ->
                                    if (group.size == 1) {
                                        val translation = group.single()
                                        TranslationRow(
                                            heading = translation.label,
                                            subtitle = translation.displayName,
                                            isSelected = translation == selected,
                                            onClick = {
                                                if (!isSelecting) {
                                                    pick(translation, prefs) { isSelecting = true }
                                                }
                                            },
                                        )
                                    } else {
                                        val current = group.firstOrNull { it == selected }
                                        TranslationRow(
                                            heading = group.first().family,
                                            subtitle = group.first().familyName +
                                                (current?.edition?.let { " · $it" } ?: ""),
                                            isSelected = current != null,
                                            onClick = {
                                                if (!isSelecting) {
                                                    navigateTo(
                                                        screenFactory = {
                                                            TranslationPickerScreen(
                                                                it,
                                                                title = group.first().family,
                                                                preferenceKey = preferenceKey,
                                                                currentSelection = currentSelection,
                                                                options = group,
                                                                groupEditions = false,
                                                                onPicked = { childPicked = true },
                                                            )
                                                        },
                                                        resultCallback = {
                                                            if (childPicked) goBack(Unit)
                                                        },
                                                    )
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslationRow(heading: String, subtitle: String, isSelected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .lightClickable(onClick = onClick)
            .padding(vertical = 1f.gridUnitsAsDp()),
    ) {
        LightText(
            text = heading,
            variant = LightTextVariant.Heading,
        )
        // drawn manually since LightText's underline flag renders too thin to read as a
        // selection indicator. IntrinsicSize.Max keeps the bar tracking the text's width
        // instead of stretching across the row
        Column(modifier = Modifier.width(IntrinsicSize.Max)) {
            LightText(
                text = subtitle,
                variant = LightTextVariant.Paragraph,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(if (isSelected) LightThemeTokens.colors.content else Color.Transparent),
            )
        }
    }
}
