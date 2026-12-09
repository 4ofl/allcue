/*
 * The bar's structure and its inline/expanded behaviour are
 * EchoMusicApp/Echo-Music's AppFloatingNavBar + FloatingMiniPlayer (GPL-3.0),
 * over the FloatingTabBar vendored in [com.music.bitchord.ui.components.floatingtabbar].
 * The app's tabs, song model, transport and haptics are wired through it in
 * place of Echo's Screens routing and PlayerConnection.
 */
@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.music.bitchord.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.floatingtabbar.FloatingTabBar
import com.music.bitchord.ui.components.floatingtabbar.FloatingTabBarScrollConnection
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.playback.MusicOnlyPlayback
import com.music.bitchord.ui.player.PlayerDock
import com.music.bitchord.ui.player.rememberPlayerSkipMotion
import com.music.bitchord.ui.player.PlayerPlayPauseGlyph
import com.music.bitchord.ui.player.rememberPlayerPlayPauseMotion
import com.music.bitchord.ui.player.AndroidMusicVideo
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.ui.platform.LocalDensity
import com.music.bitchord.ui.player.morph.PlayerSheet
import com.music.bitchord.ui.player.morph.playerSheetControls
import com.music.bitchord.ui.player.morph.playerSheetForeground
import com.music.bitchord.ui.player.morph.playerSheetMiniArtwork
import com.music.bitchord.ui.player.morph.playerSheetSource

/**
 * The liquid glass navigation bar: the iOS 26 shape where the now playing
 * controls and the tabs are one component rather than two stacked bars.
 *
 * Expanded, it is a full width now playing pill sitting over the tab pill, with
 * Search as the pill's last tab. Scrolling down collapses it inline — the tabs
 * fold down to just the selected one, the now playing controls narrow into the
 * gap between it and Search, and the whole thing becomes a single row the width
 * of the screen. Scrolling back up expands it. The fold is driven by
 * [scrollConnection], which the page's scroll has to be dispatched into for any
 * of this to move; see MainActivity's `nestedScroll`.
 *
 * Every surface here samples the app backdrop through [Modifier.liquidGlass], so
 * this is only ever used where that is supported and switched on — off either,
 * MainActivity draws [MiniPlayer] and [FloatingBottomBar] instead.
 *
 * [song] null means nothing is playing, and the accessory is simply absent: the
 * bar is then the tab pill and Search alone, and the collapse still works.
 */
@Composable
internal fun GlassNavBar(
    tabs: List<BottomTab>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    scrollConnection: FloatingTabBarScrollConnection,
    song: Song?,
    isPlaying: Boolean,
    isLoading: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    /** @see com.music.bitchord.data.listentogether.ListenTogether.State.controlsLocked */
    controlsLocked: Boolean = false,
    onBlockedControl: () -> Unit = {},
    /** Where the player's artwork lands when it closes into this bar. */
    dock: PlayerDock? = null,
    sheet: PlayerSheet? = null,
    /** Dragging the bar's player up into the full player. */
    pull: MiniPlayerPull? = null,
    /** False while the expanded player covers either accessory density. */
    animationsActive: Boolean = true,
    modifier: Modifier = Modifier,
    /** Called when the user taps the currently active tab (scroll-to-top). */
    onActiveTabTap: () -> Unit = {},
    autoMixArtwork: (@Composable (String?, Modifier) -> Unit)? = null,
) {
    // Held for the same reason [tabs] is. The glass factory below closes over
    // this shape, and a fresh RoundedCornerShape each pass means a fresh factory
    // lambda, which the tab bar sees as a changed argument and recomposes on.
    val pillShape = remember { RoundedCornerShape(percent = 50) }
    val contentColor = glassContentColor()
    val selectedColor = contentColor
    val unselectedColor = contentColor.copy(alpha = 0.65f)
    val haptics = rememberHaptics()

    // The tab content lambdas below are captured once per contentKey and held
    // until it changes, so a click handler that reached back to this call's
    // `onTabSelected` would go stale the moment anything it closes over moved.
    // Held through a state that is always current instead, which also keeps the
    // handler out of the key.
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)

    // Search is the odd one out when collapsed: a circle of its own at the end
    // of the row. It is the last tab in the app's order, which is where the
    // shape wants it anyway. Expanded, it is folded back into the pill.
    val standaloneIndex = tabs.lastIndex

    // A factory, not a value — see the note in FloatingTabBar's header. Each of
    // the three surfaces gets its own glass modifier and so its own shape cache.
    // The theme's own glass tint, as the liquid top bar has it — no white wash.
    val glassSurface: @Composable () -> Modifier = { Modifier.liquidGlass(shape = pillShape) }
    FloatingTabBar(
        selectedTabKey = selectedIndex,
        scrollConnection = scrollConnection,
        playerSheetMounted = { sheet?.mounted == true },
        playerSheetProgress = { sheet?.fraction ?: 0f },
        modifier = modifier
            .windowInsetsPadding(floatingBarInsets)
            .padding(horizontal = NAV_BAR_GUTTER)
            .padding(bottom = NAV_BAR_LIFT),
        glassSurface = glassSurface,
        accessory = song?.let { current ->
            { accessoryModifier, expandProgress ->
                GlassNowPlaying(
                    song = current,
                    expandProgress = expandProgress,
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    animationsActive = animationsActive,
                    contentColor = contentColor,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onExpand = onExpand,
                    controlsLocked = controlsLocked,
                    onBlockedControl = onBlockedControl,
                    dock = dock,
                    pull = pull,
                    modifier = accessoryModifier,
                    sheet = sheet,
                    autoMixArtwork = autoMixArtwork,
                )
            }
        },
        indicatorColor = glassIndicatorColor(),
        compactInset = INLINE_GUTTER - NAV_BAR_GUTTER,
        compactGap = INLINE_SPACING,
        compactLift = INLINE_LIFT,
        expandedHeight = with(LocalDensity.current) {
            val labelLine = tabLabelStyle().lineHeight
            62.dp + if (labelLine.isSp) labelLine.toDp() - labelLine.value.dp else 0.dp
        },
        // Held too: this is declared `Any?`, so a fresh list every pass is a
        // changed argument by identity and defeats skipping on its own.
        contentKey = remember(selectedIndex, tabs, contentColor) {
            listOf(selectedIndex, tabs, contentColor)
        },
    ) {
        tabs.forEachIndexed { index, tab ->
            val isSelected = index == selectedIndex
            val tint = if (isSelected) selectedColor else unselectedColor
            val onClick = {
                if (isSelected) {
                    onActiveTabTap()
                } else {
                    haptics.play(Haptic.Select)
                }
                currentOnTabSelected(index)
            }
            val icon = @Composable {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = tint,
                    modifier = Modifier.size(TAB_ICON_SIZE),
                )
            }
            val title = @Composable {
                Text(
                    text = tab.label,
                    style = tabLabelStyle(),
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // The library's Tab stacks the glyph and the label
                    // with nothing between them; the plain bar spaces
                    // them, and this is where that gap goes.
                    modifier = Modifier.padding(top = TAB_ICON_LABEL_GAP),
                )
            }
            if (index == standaloneIndex) {
                // Titled for the expanded bar, where it is the pill's last tab.
                standaloneTab(key = index, icon = icon, onClick = onClick, indication = null, title = title)
            } else {
                tab(key = index, icon = icon, title = title, onClick = onClick, indication = null)
            }
        }
    }
}

@Composable
private fun GlassNowPlaying(
    song: Song,
    expandProgress: Float,
    isPlaying: Boolean,
    isLoading: Boolean,
    animationsActive: Boolean,
    contentColor: Color,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    controlsLocked: Boolean,
    onBlockedControl: () -> Unit,
    dock: PlayerDock?,
    pull: MiniPlayerPull?,
    modifier: Modifier,
    sheet: PlayerSheet?,
    autoMixArtwork: (@Composable (String?, Modifier) -> Unit)?,
) {
    val progress = expandProgress.coerceIn(0f, 1f)
    val slot = 32.dp + 8.dp * progress
    val nextProgress = ((progress - 0.3f) / 0.7f).coerceIn(0f, 1f)
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val scale = animateFloatAsState(
        if (pressed && !reduced) 1.025f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "miniPlayerPress",
    )
    val haptics = rememberHaptics()
    val playMotion = rememberPlayerPlayPauseMotion(isPlaying, animationsActive && !isLoading, reduced)
    val nextMotion = rememberPlayerSkipMotion(active = animationsActive, reduceMotion = reduced)
    Box(
        Modifier
            .miniPlayerGestures(
                pull = pull,
                onNext = { haptics.play(Haptic.SkipNext); onNext() },
                onPrevious = { haptics.play(Haptic.SkipPrevious); onPrevious() },
                locked = controlsLocked,
                onBlocked = onBlockedControl,
            )
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .playerSheetSource(sheet)
            .then(modifier)
            .clickable(interactionSource = interactions, indication = null, onClick = onExpand),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .playerSheetForeground(sheet)
                .padding(start = 14.dp, end = 8.dp + 3.dp * progress, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassAccessoryArtwork(song, dock, sheet, autoMixArtwork)
            Column(Modifier.weight(1f).padding(start = 9.dp, end = 4.dp)) {
                val secondary = contentColor.copy(alpha = 0.68f)
                ExplicitSongTitle(
                    song = song,
                    style = MaterialTheme.typography.titleSmall,
                    color = contentColor,
                    badgeColor = secondary,
                    fadeOverflow = true,
                )
                FadingLine(text = song.artist, style = MaterialTheme.typography.labelMedium, color = secondary)
            }
            Box(Modifier.size(slot).playerSheetControls(sheet), contentAlignment = Alignment.Center) {
                if (isLoading) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = contentColor, strokeWidth = 2.dp)
                } else {
                    IconButton(
                        onClick = {
                            playMotion.onTap()
                            haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                            onPlayPause()
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        PlayerPlayPauseGlyph(
                            motion = playMotion,
                            play = Icons.Rounded.PlayArrow,
                            pause = Icons.Rounded.Pause,
                            playPainter = rememberVectorPainter(Icons.Rounded.PlayArrow),
                            pausePainter = rememberVectorPainter(Icons.Rounded.Pause),
                            contentDescription = stringResource(if (isPlaying) R.string.pause else R.string.play),
                            tint = contentColor,
                            modifier = Modifier.size(23.dp + 5.dp * progress),
                        )
                    }
                }
            }
            if (nextProgress > 0f) {
                Box(Modifier.width(42.dp * nextProgress).height(slot).clipToBounds()) {
                    IconButton(
                        onClick = {
                            nextMotion.onTap()
                            haptics.play(Haptic.SkipNext)
                            onNext()
                        },
                        modifier = Modifier.align(Alignment.CenterEnd).size(slot).graphicsLayer { alpha = nextProgress },
                        enabled = !controlsLocked && nextProgress > 0.8f,
                    ) {
                        MiniPlayerNextGlyph(
                            tint = if (controlsLocked) contentColor.copy(alpha = 0.3f) else contentColor,
                            motion = nextMotion,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassAccessoryArtwork(
    song: Song,
    dock: PlayerDock?,
    sheet: PlayerSheet?,
    artwork: (@Composable (String?, Modifier) -> Unit)?,
) {
    val video = song.isVideo && MusicOnlyPlayback.showsPicture(song.videoId)
    val aspect = if (video && !VideoThumbnails.square) 16f / 9f else 1f
    val width by animateDpAsState(ACCESSORY_ART_SIZE * aspect, label = "accessoryArtworkWidth")
    val shape = RoundedCornerShape(ACCESSORY_ART_CORNER)
    Box(
        Modifier.size(width, ACCESSORY_ART_SIZE)
            .playerDockArt(dock, ACCESSORY_ART_CORNER)
            .playerSheetMiniArtwork(sheet.takeUnless { video }, song.videoId, ACCESSORY_ART_CORNER)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        MiniPlayerArtwork(song, artwork)
        if (video) AndroidMusicVideo(
            videoId = song.videoId,
            fit = false,
            onRenderedChanged = {},
            modifier = Modifier.matchParentSize(),
            priority = 0,
        )
    }
}

/** The collapsed row's margin at either side of the screen, and its items' spacing. */
private val INLINE_GUTTER = 28.dp
private val INLINE_SPACING = 14.dp

/**
 * Half the difference between the expanded tab row, 62dp, and the collapsed
 * one, 48 — a 28dp glyph in 10dp of padding — so the one folds onto the
 * other's centre line.
 */
private val INLINE_LIFT = 7.dp

/**
 * The accessory's type, measured off Apple's, collapsed and expanded alike:
 * 13pt over 12pt, set looser than the scale's 16 and 14 as SF Pro Text spaces
 * these sizes — the title less so than measured, tuned by eye on device: in
 * Semibold +0.4 read loose and the cut's own spacing tight.
 */
private val ACCESSORY_TITLE_SIZE = 13.sp

/**
 * W700, which in this app's family draws the Semibold cut (see SFProDisplay):
 * Apple's accessory sets its title in Semibold, and the scale's W600 — the
 * Medium cut — read thin at 13sp.
 */
private val ACCESSORY_TITLE_WEIGHT = FontWeight.W700
private val ACCESSORY_TITLE_TRACKING = 0.15.sp
private val ACCESSORY_ARTIST_SIZE = 12.sp
private val ACCESSORY_ARTIST_TRACKING = 0.35.sp

/** The accessory's artwork, about Apple's 30pt at both densities, and its corner. */
private val ACCESSORY_ART_SIZE = 30.4.dp
private val ACCESSORY_ART_CORNER = 5.7.dp

/** The expanded play glyph: its triangle about Apple's 15pt tall. */
private val EXPANDED_GLYPH_SIZE = 29.dp
