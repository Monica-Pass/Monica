package design.monica.details.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp

/**
 * Standalone Material 3 Expressive preview for Monica's redesigned Settings Home & Settings Search.
 *
 * Key guarantees:
 * - Single shared static fixture (`SettingsPreviewCatalog`) drives both Home and Search.
 * - Top hero slot shows Monica Plus card when `!plusActivated` (hiding Security Analysis both on
 *   Home and in Search), and switches to Security Analysis card when `plusActivated`. Ordinary
 *   security settings remain visible and searchable in both states.
 * - Top outlined search field removed; bottom-end Search FAB expands continuously into a
 *   Gaussian-blurred floating bottom search bar paired with a circular close button right above
 *   the IME or system navigation bar.
 * - Home `LazyListState` stays mounted across search open/close so scroll position is preserved.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDesignPreviewScreen(
    options: SettingsPreviewOptions = SettingsPreviewOptions(),
    callbacks: SettingsPreviewCallbacks = SettingsPreviewCallbacks(),
    extraEntry: PreviewSettingDefinition? = null,
    dock: @Composable BoxScope.(Boolean, Float, Dp, @Composable (Modifier) -> Unit) -> Unit =
        { _, _, bottom, search -> search(Modifier.align(Alignment.BottomCenter).padding(bottom = bottom)) },
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val motionEnabled = options.isMotionEnabled()

    var searchOpen by rememberSaveable(options.initialSearchOpen, options.initialQuery) {
        mutableStateOf(options.initialSearchOpen)
    }
    var query by rememberSaveable(options.initialQuery) {
        mutableStateOf(options.initialQuery)
    }
    // Tracks whether the latest search-open transition should automatically raise the IME.
    // Direct intent launch obeys `options.showKeyboard`; interactive FAB tap always requests IME.
    var requestKeyboardOnOpen by remember(options.initialSearchOpen, options.showKeyboard) {
        mutableStateOf(options.initialSearchOpen && options.showKeyboard)
    }
    var searchOpenEpoch by remember { mutableIntStateOf(if (options.initialSearchOpen) 1 else 0) }

    // Purely local UI preview state for the two inline toggle rows; no preference persistence.
    var screenshotProtectionEnabled by rememberSaveable { mutableStateOf(true) }
    var autoUpdateCheckEnabled by rememberSaveable { mutableStateOf(true) }
    var selectedBottomTab by rememberSaveable { mutableStateOf("settings") }

    val homeListState = rememberLazyListState()
    val resultsListState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val blurState = rememberBackdropBlurState()

    val expandProgress by animateFloatAsState(
        targetValue = if (searchOpen) 1f else 0f,
        animationSpec = if (motionEnabled) {
            spring(
                dampingRatio = 1f,
                stiffness = 460f,
                visibilityThreshold = 0.001f,
            )
        } else {
            snap()
        },
        label = "settingsSearchExpand",
    )

    val groupedSearchResults = remember(options.plusActivated, query, extraEntry) {
        SettingsPreviewCatalog.searchGrouped(
            plusActivated = options.plusActivated,
            query = query,
            extraEntry = extraEntry,
        )
    }

    val openSearchInteractively: () -> Unit = {
        requestKeyboardOnOpen = true
        searchOpen = true
        searchOpenEpoch += 1
    }

    val closeSearch: () -> Unit = {
        requestKeyboardOnOpen = false
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        searchOpen = false
    }

    BackHandler(enabled = searchOpen, onBack = closeSearch)

    LaunchedEffect(searchOpen, searchOpenEpoch, requestKeyboardOnOpen) {
        if (searchOpen && requestKeyboardOnOpen) {
            // Input is mounted after the first part of the dock expansion.
            snapshotFlow { expandProgress > 0.25f }.first { it }
            withFrameNanos { }
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    LaunchedEffect(searchOpen) {
        if (!searchOpen) {
            // Keep the result composition during the reverse transition, then clear it.
            snapshotFlow { expandProgress <= 0.001f }.first { it }
            query = ""
        }
    }

    // Measure live NavigationBar height (including system nav bar inset) so FAB sits cleanly above it
    // with zero jump as NavigationBar collapses and IME rises.
    var measuredBottomNavHeightPx by remember { mutableIntStateOf(0) }
    val fallbackNavBarHeightPx = with(density) { 80.dp.toPx() } + WindowInsets.navigationBars.getBottom(density)
    val effectiveBottomNavHeightPx = if (measuredBottomNavHeightPx > 0) {
        measuredBottomNavHeightPx.toFloat()
    } else {
        fallbackNavBarHeightPx
    }

    val imeBottomPx = WindowInsets.imeAnimationTarget.getBottom(density).toFloat()
    LaunchedEffect(imeBottomPx) {
        if (imeBottomPx > 0f) requestKeyboardOnOpen = false
    }
    val systemNavBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()

    val collapsedDockBottomPx = maxOf(effectiveBottomNavHeightPx, systemNavBottomPx) + with(density) { 16.dp.toPx() }
    // Animate the destination once, rather than multiplying two independent animations.
    // Some IMEs revise their measured height at the end of opening (for example a toolbar
    // disappears). Retargeting this spring preserves velocity instead of teleporting the dock.
    // While focus is starting, keep the FAB baseline until the keyboard supplies its target.
    val dockTargetPx = when {
        !searchOpen -> collapsedDockBottomPx
        requestKeyboardOnOpen && imeBottomPx == 0f -> collapsedDockBottomPx
        else -> maxOf(imeBottomPx, systemNavBottomPx) + with(density) { 12.dp.toPx() }
    }
    val currentDockBottomPx by animateFloatAsState(
        targetValue = dockTargetPx,
        animationSpec = if (motionEnabled) {
            spring(
                dampingRatio = 1f,
                stiffness = if (searchOpen) 100f else 460f,
                visibilityThreshold = 0.5f,
            )
        } else snap(),
        label = "settingsSearchDockPosition",
    )
    val currentDockBottomDp = with(density) { currentDockBottomPx.toDp() }

    val homeBottomContentPadding = with(density) {
        (maxOf(effectiveBottomNavHeightPx, systemNavBottomPx) + 96.dp.toPx()).toDp()
    }
    val resultsBottomContentPadding = currentDockBottomDp + 84.dp

    val showResultsLayer = query.isNotBlank() && (searchOpen || expandProgress > 0.01f)
    val resultsAlpha = if (query.isNotBlank()) expandProgress.coerceIn(0f, 1f) else 0f

    // Cheap draw-phase tick so GaussianBlurSurface always repaints when either list scrolls or query changes.
    val blurInvalidationRead: () -> Int = {
        val homeTick = homeListState.firstVisibleItemIndex * 100_000 + homeListState.firstVisibleItemScrollOffset
        val resultsTick = resultsListState.firstVisibleItemIndex * 100_000 + resultsListState.firstVisibleItemScrollOffset
        val queryTick = query.hashCode() * 31 + (expandProgress * 1000f).toInt()
        homeTick xor resultsTick xor queryTick
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
            .semantics { testTagsAsResourceId = true }
            .testTag(SettingsPreviewTestTags.HOME),
    ) {
        // Layer 1: Scrollable content recorded into offscreen GraphicsLayer for real API 31+ Gaussian blur.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .recordBackdropForBlur(blurState),
        ) {
            // Persistent Settings Home list (stays mounted across search open/close to preserve scroll position).
            LazyColumn(
                state = homeListState,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .testTag(SettingsPreviewTestTags.LIST)
                    .then(if (searchOpen) Modifier.clearAndSetSemantics { } else Modifier),
                contentPadding = PaddingValues(
                    top = 12.dp,
                    bottom = homeBottomContentPadding,
                ),
            ) {
                // Top Hero Slot: exclusively Monica Plus card (!plusActivated) OR Security Analysis card (plusActivated).
                item(key = if (options.plusActivated) "hero_analysis" else "hero_plus") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        if (options.plusActivated) {
                            SettingsSecurityAnalysisHeroCard(
                                motionEnabled = motionEnabled,
                                onClick = callbacks.onAnalysis,
                            )
                        } else {
                            SettingsPlusHeroCard(
                                motionEnabled = motionEnabled,
                                onClick = callbacks.onPlus,
                            )
                        }
                    }
                }

                // Five original Monica sections driven by the single shared catalog fixture.
                SettingsPreviewCatalog.homeSections.forEach { section ->
                    val sectionItems = SettingsPreviewCatalog.homeItemsFor(section)
                    if (sectionItems.isNotEmpty()) {
                        item(key = "section_header_${section.key}") {
                            OriginalSettingsSectionHeader(title = section.title)
                        }

                        itemsIndexed(
                            items = sectionItems,
                            key = { _, item -> "home_item_${item.id}" },
                        ) { index, item ->
                            SettingsHomeRow(
                                definition = item,
                                index = index,
                                totalItems = sectionItems.size,
                                screenshotProtectionEnabled = screenshotProtectionEnabled,
                                autoUpdateCheckEnabled = autoUpdateCheckEnabled,
                                motionEnabled = motionEnabled,
                                onToggleScreenshotProtection = { screenshotProtectionEnabled = it },
                                onToggleAutoUpdateCheck = { autoUpdateCheckEnabled = it },
                                onClick = { callbacks.onOpenSetting(item.id) },
                                modifier = Modifier.padding(
                                    bottom = if (index < sectionItems.lastIndex) 2.dp else 8.dp,
                                ),
                            )
                        }
                    }
                }

                item(key = "home_bottom_spacer") {
                    Spacer(Modifier.height(8.dp))
                }
            }

            // Gentle focus scrim when search bar is open with empty query; tapping dismisses search naturally.
            if (searchOpen && query.isBlank()) {
                val scrimInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.scrim.copy(alpha = 0.08f * expandProgress))
                        .clickable(
                            interactionSource = scrimInteraction,
                            indication = null,
                            onClick = closeSearch,
                        ),
                )
            }

            // Search results overlay (also recorded into blurState so scrolling results blur behind the dock).
            if (showResultsLayer) {
                SettingsSearchResultsView(
                    query = query,
                    groupedSections = groupedSearchResults,
                    listState = resultsListState,
                    bottomContentPadding = resultsBottomContentPadding,
                    onSelectResult = select@{ entry ->
                        if (!searchOpen) return@select
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        when (entry.id) {
                            "security_analysis" -> callbacks.onAnalysis()
                            "monica_plus_title" -> callbacks.onPlus()
                            else -> callbacks.onOpenSetting(entry.id)
                        }
                    },
                    modifier = Modifier.graphicsLayer { alpha = resultsAlpha }
                        .then(if (!searchOpen) Modifier.clearAndSetSemantics { } else Modifier),
                )
            }
        }

        // Layer 2: Original 6-tab Monica Bottom Navigation Bar — smoothly tucks down during search.
        val navVisibility = (1f - expandProgress).coerceIn(0f, 1f)
        if (!searchOpen || navVisibility > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        if (!searchOpen && size.height > 0) {
                            measuredBottomNavHeightPx = size.height
                        }
                    }
                    .graphicsLayer {
                        alpha = navVisibility
                        translationY = (1f - navVisibility) * effectiveBottomNavHeightPx
                    },
            ) {
                SettingsBottomNavigationBar(
                    selectedTabKey = selectedBottomTab,
                    onSelectTab = { tabKey ->
                        selectedBottomTab = tabKey
                        callbacks.onSelectTab(tabKey)
                    },
                )
            }
        }

        // Layer 3: Floating Search FAB <-> Gaussian-Blurred Bottom Search Dock (above Nav Bar or IME).
        dock(searchOpen, expandProgress, currentDockBottomDp) { modifier ->
            FloatingSearchDock(
                searchOpen = searchOpen,
                expandProgress = expandProgress,
                query = query,
                blurState = blurState,
                focusRequester = focusRequester,
                drawInvalidationRead = blurInvalidationRead,
                onOpenSearch = openSearchInteractively,
                onQueryChange = { query = it },
                onCloseSearch = closeSearch,
                onSubmitSearch = { keyboardController?.hide() },
                modifier = modifier,
            )
        }
    }
}
