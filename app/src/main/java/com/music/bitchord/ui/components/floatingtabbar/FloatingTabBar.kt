/*
 * FloatingTabBar v1.0.1 by Elyes Mansour
 * https://github.com/elyesmansour/compose-floating-tab-bar
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Adapted from the source vendored by Echo Music and BitChord.
 *
 * AllCue lays out the tab pill, player and Search from the same progress.
 */

package com.music.bitchord.ui.components.floatingtabbar

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.GlassSpring
import com.music.bitchord.ui.components.PILL_INSET
import com.music.bitchord.ui.components.TAB_VERTICAL_PADDING
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.LocalGlassExport
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.player.morph.PlayerDockTravel
import com.music.bitchord.ui.player.morph.playerDockHandoff
import kotlin.math.roundToInt

/**
 * One measured layout owns all three pills. The player clears the tab row
 * vertically before it can widen, so its mask never passes under Home or Search.
 */
@Composable
fun FloatingTabBar(
    selectedTabKey: Any?,
    scrollConnection: FloatingTabBarScrollConnection,
    modifier: Modifier = Modifier,
    glassSurface: @Composable () -> Modifier,
    accessory: (@Composable (Modifier, Float) -> Unit)?,
    indicatorColor: Color,
    compactInset: Dp,
    compactGap: Dp,
    compactLift: Dp,
    expandedHeight: Dp,
    contentKey: Any?,
    playerSheetMounted: () -> Boolean = { false },
    playerSheetProgress: () -> Float = { 0f },
    content: FloatingTabBarScope.() -> Unit,
) {
    val scope = remember(contentKey) { FloatingTabBarScopeImpl().apply { content() } }
    val searchTab = scope.standaloneTab ?: return
    val compactTab = scope.getInlineTab(selectedTabKey) ?: return
    val tabs = remember(scope, searchTab) { scope.tabs.toList() + searchTab }
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val mounted by rememberUpdatedState(playerSheetMounted)
    val dockLocked by remember { derivedStateOf { mounted() } }
    val scrollingToTop = scrollConnection.scrollingToTop
    val targetExpansion = if (scrollConnection.isInline) 0f else 1f
    LaunchedEffect(scrollConnection, dockLocked, scrollingToTop, targetExpansion, reduceAnimation) {
        if (!dockLocked && !scrollingToTop) {
            animate(
                initialValue = scrollConnection.expansionProgress,
                targetValue = targetExpansion,
                animationSpec = if (reduceAnimation) snap()
                    else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 265f),
            ) { value, _ ->
                if (!mounted() && !scrollConnection.scrollingToTop) {
                    scrollConnection.expansionProgress = value.coerceIn(0f, 1f)
                }
            }
        }
    }
    val expansion = { scrollConnection.expansionProgress }
    val dockTransition = Modifier.graphicsLayer {
        val blend = playerDockHandoff(playerSheetProgress())
        translationY = PlayerDockTravel.toPx() * blend
        alpha = 1f - blend
    }
    val shape = RoundedCornerShape(100)
    val tabGlass = rememberLayerBackdrop()
    val showExpanded by remember(scrollConnection) { derivedStateOf { bottomBarTabOpacity(expansion()) > 0f } }
    val showCompact by remember(scrollConnection) { derivedStateOf { bottomBarTabOpacity(expansion()) < 1f } }
    val expanded by remember(scrollConnection) { derivedStateOf { expansion() >= 1f } }
    val compact by remember(scrollConnection) { derivedStateOf { expansion() <= 0f } }

    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            Box(dockTransition) {
                CompositionLocalProvider(LocalGlassExport provides tabGlass.takeIf { showExpanded }) {
                    Box(Modifier.matchParentSize().clip(shape).then(glassSurface()))
                }
                Box(
                    Modifier.matchParentSize().then(if (expanded || compact) Modifier else Modifier.clipToBounds()),
                ) {
                    if (showCompact) {
                        Box(
                            Modifier.fillMaxSize().graphicsLayer {
                                alpha = 1f - bottomBarTabOpacity(expansion())
                            }.then(if (compact) Modifier else Modifier.clearAndSetSemantics {})
                                .clickable(
                                    enabled = compact,
                                    indication = compactTab.indication?.invoke(),
                                    interactionSource = remember { MutableInteractionSource() },
                                    onClick = compactTab.onClick,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            compactTab.icon()
                        }
                    }
                    if (showExpanded) {
                        ExpandedTabs(
                            tabs = tabs,
                            selectedTabKey = selectedTabKey,
                            enabled = expanded,
                            indicatorColor = indicatorColor,
                            barGlass = tabGlass,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                alpha = bottomBarTabOpacity(expansion())
                            }.then(if (expanded) Modifier else Modifier.clearAndSetSemantics {}),
                        )
                    }
                }
            }
            Box {
                if (accessory != null) {
                    accessory(
                        Modifier.fillMaxSize().clip(shape).then(glassSurface()),
                        expansion().coerceIn(0f, 1f),
                    )
                }
            }
            Box(dockTransition) {
                if (showCompact) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            alpha = 1f - bottomBarTabOpacity(expansion())
                        }.clip(shape).then(glassSurface())
                            .then(if (compact) Modifier else Modifier.clearAndSetSemantics {})
                            .clickable(
                                enabled = compact,
                                indication = searchTab.indication?.invoke(),
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = searchTab.onClick,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        searchTab.icon()
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val bounds = bottomBarBounds(
            width = constraints.maxWidth,
            progress = expansion(),
            compactHeight = 48.dp.roundToPx(),
            expandedHeight = expandedHeight.roundToPx(),
            compactInset = compactInset.roundToPx(),
            compactGap = compactGap.roundToPx(),
            compactLift = compactLift.roundToPx(),
            expandedGap = 8.dp.roundToPx(),
            hasPlayer = accessory != null,
        )
        val tabsPlaceable = measurables[0].measure(Constraints.fixed(bounds.tabs.width, bounds.tabs.height))
        val playerPlaceable = measurables[1].measure(Constraints.fixed(bounds.player.width, bounds.player.height))
        val searchPlaceable = measurables[2].measure(Constraints.fixed(bounds.search.width, bounds.search.height))
        val measuredHeight = constraints.constrainHeight(bounds.height)
        layout(constraints.maxWidth, measuredHeight) {
            val heightOffset = measuredHeight - bounds.height
            tabsPlaceable.placeRelative(bounds.tabs.left, bounds.tabs.top + heightOffset)
            playerPlaceable.placeRelative(bounds.player.left, bounds.player.top + heightOffset)
            searchPlaceable.placeRelative(bounds.search.left, bounds.search.top + heightOffset)
        }
    }
}

/**
 * A [NestedScrollConnection] that handles scroll events to transition between inline and expanded states.
 *
 * @param initialIsInline Initial state of the tab bar (inline or expanded).
 * @param scrollThresholdPx The minimum scroll distance in pixels required to trigger a state change.
 * @param inlineBehavior Defines when the tab bar should transition to inline state.
 */
class FloatingTabBarScrollConnection(
    initialIsInline: Boolean = false,
    private val scrollThresholdPx: Float,
    private val inlineBehavior: FloatingTabBarInlineBehavior = FloatingTabBarInlineBehavior.OnScrollDown
) : NestedScrollConnection {
    var isInline by mutableStateOf(initialIsInline)
        private set
    internal var scrollingToTop by mutableStateOf(false)
    // Scroll-to-top and the regular spring both write the same value the dock lays out from.
    internal var expansionProgress by mutableFloatStateOf(if (initialIsInline) 0f else 1f)

    private var accumulatedScroll = 0f

    fun expand() {
        isInline = false
        accumulatedScroll = 0f
    }

    fun inline() {
        isInline = true
        accumulatedScroll = 0f
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (scrollingToTop) return Offset.Zero
        // If behavior is Never, don't change state
        if (inlineBehavior == FloatingTabBarInlineBehavior.Never) {
            return Offset.Zero
        }

        val scrollDelta = available.y

        // Reset accumulated scroll if changing direction
        if ((accumulatedScroll > 0 && scrollDelta < 0) || (accumulatedScroll < 0 && scrollDelta > 0)) {
            accumulatedScroll = 0f
        }

        // Accumulate scroll
        accumulatedScroll += scrollDelta

        when (inlineBehavior) {
            FloatingTabBarInlineBehavior.OnScrollDown -> {
                // Check if we've scrolled enough to trigger state change
                if (accumulatedScroll <= -scrollThresholdPx && !isInline) {
                    // Scrolling down enough - transition to inline mode
                    isInline = true
                    accumulatedScroll = 0f // Reset after state change
                } else if (accumulatedScroll >= scrollThresholdPx && isInline) {
                    // Scrolling up enough - transition to expanded mode
                    isInline = false
                    accumulatedScroll = 0f // Reset after state change
                }
            }

            FloatingTabBarInlineBehavior.OnScrollUp -> {
                // Check if we've scrolled enough to trigger state change
                if (accumulatedScroll >= scrollThresholdPx && !isInline) {
                    // Scrolling up enough - transition to inline mode
                    isInline = true
                    accumulatedScroll = 0f // Reset after state change
                } else if (accumulatedScroll <= -scrollThresholdPx && isInline) {
                    // Scrolling down enough - transition to expanded mode
                    isInline = false
                    accumulatedScroll = 0f // Reset after state change
                }
            }

            FloatingTabBarInlineBehavior.Never -> {
                // Already handled above, but included for completeness
            }
        }

        return Offset.Zero // Don't consume the scroll, let it pass through
    }
}

/**
 * Creates and remembers a [FloatingTabBarScrollConnection] instance.
 *
 * @param initialIsInline Initial state of the tab bar (inline or expanded). Default is false.
 * @param scrollThreshold The minimum scroll distance required to trigger a state change. Default is 50.dp.
 * @param inlineBehavior Defines when the tab bar should transition to inline state. Default is [FloatingTabBarInlineBehavior.OnScrollDown].
 * @return A remembered [FloatingTabBarScrollConnection] instance.
 */
@Composable
fun rememberFloatingTabBarScrollConnection(
    initialIsInline: Boolean = false,
    scrollThreshold: Dp = 50.dp,
    inlineBehavior: FloatingTabBarInlineBehavior = FloatingTabBarInlineBehavior.OnScrollDown
): FloatingTabBarScrollConnection = with(LocalDensity.current) {
    val scrollThresholdPx = scrollThreshold.toPx()
    remember(scrollThresholdPx, inlineBehavior, initialIsInline) {
        FloatingTabBarScrollConnection(initialIsInline, scrollThresholdPx, inlineBehavior)
    }
}

/**
 * Defines when the floating tab bar should transition to inline state.
 */
enum class FloatingTabBarInlineBehavior {
    /** Never transition to inline - it stays in expanded state */
    Never,

    /** Transition to inline when scrolling down */
    OnScrollDown,

    /** Transition to inline when scrolling up */
    OnScrollUp
}

interface FloatingTabBarScope {
    /**
     * Adds a regular tab to the floating tab bar.
     *
     * @param key Unique identifier for the tab
     * @param title Composable content for the tab title
     * @param icon Composable content for the tab icon
     * @param onClick Callback invoked when the tab is clicked
     * @param indication Optional indication provider for touch feedback, defaults to LocalIndication.current
     */
    fun tab(
        key: Any,
        title: @Composable () -> Unit,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)? = { LocalIndication.current }
    )

    /**
     * Adds a standalone tab to the floating tab bar.
     *
     * Note: Calling this method more than once will override the previous standalone tab value.
     *
     * @param key Unique identifier for the standalone tab
     * @param icon Composable content for the tab icon
     * @param onClick Callback invoked when the tab is clicked
     * @param indication Optional indication provider for touch feedback, defaults to LocalIndication.current
     * @param title Shown only when the tab is merged into the expanded pill
     */
    fun standaloneTab(
        key: Any,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)? = { LocalIndication.current },
        title: @Composable () -> Unit = {},
    )
}

@Composable
private fun ExpandedTabs(
    tabs: List<FloatingTabBarTab>,
    selectedTabKey: Any?,
    enabled: Boolean,
    indicatorColor: Color,
    barGlass: LayerBackdrop,
    modifier: Modifier,
) {
    val selectedTabIndex = tabs.indexOfFirst { it.key == selectedTabKey }
    val currentSelectedTabIndex by rememberUpdatedState(selectedTabIndex)
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val selectionSpec: AnimationSpec<Float> = if (reduceAnimation) {
        snap()
    } else {
        GlassSpring
    }
    val haptics = rememberHaptics()

    val coroutineScope = rememberCoroutineScope()
    val pill = remember { GlassPillMotion(coroutineScope, selectedTabIndex.coerceAtLeast(0)) }
    pill.reduceMotion = reduceAnimation
    // The lens samples the recorded page, and "reduce dynamic blur" stops that
    // recording. There the flat pill carries the whole motion on its own.
    val glassPill = isGlassSupported() && !reduceDynamicBlur
    val tabRow = rememberLayerBackdrop()

    var rowSize by remember { mutableStateOf(IntSize.Zero) }
    var lastHapticTab by remember { mutableIntStateOf(selectedTabIndex) }
    var lastSelectedTabIndex by remember { mutableIntStateOf(selectedTabIndex) }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val tabCount = tabs.size
    val tabWidthPx = if (rowSize.width > 0 && tabCount > 0) {
        rowSize.width.toFloat() / tabCount
    } else {
        0f
    }
    pill.stepDp = tabWidthPx / density.density
    // For the row's drag, which runs in one coroutine for the life of the row
    // and would otherwise keep the step from its first touch.
    val currentTabStepPx by rememberUpdatedState(tabWidthPx)
    val currentIsRtl by rememberUpdatedState(isRtl)
    val gesturesEnabled by rememberUpdatedState(enabled)

    // The pill rests in its tab's cell and lifts to stand [PILL_GROW_HEIGHT]
    // taller than the whole bar, keeping the cell's proportions as it grows.
    val contentPadding = PaddingValues(PILL_INSET)
    val padLeftPx = with(density) { contentPadding.calculateLeftPadding(layoutDirection).toPx() }
    val padTopPx = with(density) { contentPadding.calculateTopPadding().toPx() }
    val padBottomPx = with(density) { contentPadding.calculateBottomPadding().toPx() }
    val rowHeightPx = rowSize.height.toFloat()
    val restSize = Size(tabWidthPx, rowHeightPx)
    val liftedHeightPx = rowHeightPx + padTopPx + padBottomPx +
        with(density) { PILL_GROW_HEIGHT.toPx() }
    val liftedSize = if (rowHeightPx > 0f) {
        Size(liftedHeightPx * tabWidthPx / rowHeightPx, liftedHeightPx)
    } else {
        restSize
    }
    // Where the pill's centre is in the row, for a position in tab steps.
    val pillCenterInRow: (Float) -> Offset = { position ->
        val x = position * tabWidthPx + tabWidthPx / 2f
        Offset(if (isRtl) rowSize.width - x else x, rowHeightPx / 2f)
    }
    val showPill = selectedTabIndex >= 0 && tabWidthPx > 0f

    LaunchedEffect(selectedTabIndex) {
        if (selectedTabIndex >= 0) {
            // Back from the standalone tab there is no tab to travel from.
            if (lastSelectedTabIndex < 0) {
                pill.snapTo(selectedTabIndex)
            } else {
                pill.animateTo(selectedTabIndex)
            }
        }
        lastSelectedTabIndex = selectedTabIndex
        lastHapticTab = selectedTabIndex
    }

    Box(modifier) {
        Box(Modifier.fillMaxSize().padding(contentPadding)) {
            if (showPill && !glassPill) {
                FlatSelectionPill(
                    color = indicatorColor,
                    modifier = Modifier
                        .matchParentSize()
                        .pillPlacement(
                            center = { pillCenterInRow(pill.position) },
                            size = { pill.liveSize(restSize, liftedSize) },
                        ),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { rowSize = it }
                    .then(if (glassPill && showPill) Modifier.layerBackdrop(tabRow) else Modifier)
                    .pointerInput(Unit) {
                        var totalDrag = 0f
                        var dragStartIndex = currentSelectedTabIndex
                        var direction = 1f
                        var step = 0f
                        // Decided per drag, not once for the coroutine: on the
                        // standalone tab there is no pill in this row to pick up,
                        // but that is no reason to stop listening for good.
                        var holding = false
                        detectHorizontalDragGestures(
                            onDragStart = {
                                step = currentTabStepPx
                                holding = gesturesEnabled && currentSelectedTabIndex >= 0 && step > 0f
                                if (!holding) return@detectHorizontalDragGestures
                                // In tab order, whichever way the row runs.
                                direction = if (currentIsRtl) -1f else 1f
                                totalDrag = 0f
                                dragStartIndex = currentSelectedTabIndex
                                pill.startDrag()
                            },
                            onDragCancel = {
                                if (holding) pill.release(currentSelectedTabIndex)
                                holding = false
                            },
                            onDragEnd = {
                                if (!holding) return@detectHorizontalDragGestures
                                holding = false
                                val absoluteIndexFloat = (dragStartIndex + totalDrag / step)
                                    .coerceIn(0f, tabs.lastIndex.toFloat())
                                val newIndex = absoluteIndexFloat.roundToInt()
                                pill.release(newIndex)
                                if (newIndex != currentSelectedTabIndex) {
                                    tabs[newIndex].onClick()
                                }
                            },
                            onHorizontalDrag = { _, delta ->
                                if (!holding) return@detectHorizontalDragGestures
                                totalDrag += delta * direction
                                val absoluteIndexFloat = (dragStartIndex + totalDrag / step)
                                    .coerceIn(0f, tabs.lastIndex.toFloat())
                                pill.dragTo(absoluteIndexFloat)

                                val approximateTab = absoluteIndexFloat.roundToInt()
                                if (approximateTab != lastHapticTab) {
                                    haptics.play(Haptic.Tick)
                                    lastHapticTab = approximateTab
                                }
                            }
                        )
                    }
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab.key == selectedTabKey
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.08f else 1f,
                        animationSpec = selectionSpec,
                        label = "glassTabScale"
                    )
                    Tab(
                        icon = {
                            Box(
                                modifier = Modifier.graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                            ) {
                                tab.icon()
                            }
                        },
                        title = tab.title,
                        // An equal share of the pill each, the way the plain nav bar
                        // divides its own width, rather than each tab being as wide as
                        // its label happens to be.
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(100))
                            .clickable(
                                onClick = tab.onClick,
                                enabled = enabled,
                                indication = tab.indication?.invoke(),
                                interactionSource = remember { MutableInteractionSource() }
                            )
                            .padding(vertical = TAB_VERTICAL_PADDING)
                    )
                }
            }
        }

        if (glassPill && showPill) {
            GlassSelectionPill(
                motion = pill,
                fillColor = indicatorColor,
                barGlass = barGlass,
                tabRow = tabRow,
                modifier = Modifier
                    .matchParentSize()
                    .pillPlacement(
                        center = { pillCenterInRow(pill.position) + Offset(padLeftPx, padTopPx) },
                        size = { pill.liveSize(restSize, liftedSize) },
                    ),
            )
        }
    }
}

@Composable
private fun Tab(
    icon: @Composable () -> Unit,
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        icon()
        title()
    }
}

private class FloatingTabBarScopeImpl : FloatingTabBarScope {
    val tabs = mutableStateListOf<FloatingTabBarTab>()
    var standaloneTab: FloatingTabBarTab? by mutableStateOf(null)
        private set
    private var inlineTab: FloatingTabBarTab? = null

    fun getInlineTab(selectedTabKey: Any?): FloatingTabBarTab? {
        return if (selectedTabKey != standaloneTab?.key) {
            val selectedTab = tabs.find { it.key == selectedTabKey }
            if (selectedTab != null) {
                inlineTab = selectedTab
                selectedTab
            } else {
                inlineTab ?: tabs.firstOrNull()
            }
        } else {
            inlineTab ?: tabs.firstOrNull()
        }
    }

    override fun tab(
        key: Any,
        title: @Composable () -> Unit,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)?
    ) {
        tabs.add(
            FloatingTabBarTab(
                key = key,
                title = title,
                icon = icon,
                onClick = onClick,
                indication = indication
            )
        )
    }
    
    override fun standaloneTab(
        key: Any,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)?,
        title: @Composable () -> Unit,
    ) {
        standaloneTab = FloatingTabBarTab(
            key = key,
            title = title,
            icon = icon,
            onClick = onClick,
            indication = indication
        )
    }
}

private data class FloatingTabBarTab(
    val key: Any,
    val title: @Composable () -> Unit,
    val icon: @Composable () -> Unit,
    val onClick: () -> Unit,
    val indication: (@Composable () -> Indication)?
)
