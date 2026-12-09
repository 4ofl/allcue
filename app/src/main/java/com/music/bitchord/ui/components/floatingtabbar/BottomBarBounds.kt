package com.music.bitchord.ui.components.floatingtabbar

import androidx.compose.ui.unit.IntRect
import kotlin.math.roundToInt

internal data class BottomBarBounds(
    val tabs: IntRect,
    val player: IntRect,
    val search: IntRect,
    val height: Int,
)

private const val PLAYER_CLEARANCE_END = 0.48f

internal fun bottomBarTabOpacity(progress: Float): Float =
    ease(((progress - 0.62f) / 0.29f).coerceIn(0f, 1f))

internal fun bottomBarBounds(
    width: Int,
    progress: Float,
    compactHeight: Int,
    expandedHeight: Int,
    compactInset: Int,
    compactGap: Int,
    compactLift: Int,
    expandedGap: Int,
    hasPlayer: Boolean,
): BottomBarBounds {
    val p = progress.coerceIn(0f, 1f)
    val lift = ease((p / PLAYER_CLEARANCE_END).coerceIn(0f, 1f))
    val widen = ease(((p - PLAYER_CLEARANCE_END) / (1f - PLAYER_CLEARANCE_END)).coerceIn(0f, 1f))

    val inset = minOf(compactInset, width / 4)
    val compactWidth = width - 2 * inset
    val gap = minOf(compactGap, compactWidth / 8)
    val side = minOf(compactHeight, (compactWidth - 2 * gap) / 3)
    val compactTabsLeft = if (hasPlayer) inset else (width - 2 * side - gap) / 2
    val compactSearchLeft = if (hasPlayer) width - inset - side else compactTabsLeft + side + gap
    val tabsLeft = interpolate(compactTabsLeft, 0, widen)
    val tabsRight = interpolate(compactTabsLeft + side, width, widen)
    val tabsHeight = interpolate(compactHeight, expandedHeight, p)
    val bottomInset = interpolate(compactLift, 0, p)

    // In compact mode all three centers line up. The player gets completely
    // above the tabs before either starts widening, in both directions.
    val tabsBottom = -bottomInset
    val tabsTop = tabsBottom - tabsHeight
    val centeredTop = tabsTop + (tabsHeight - compactHeight) / 2
    val playerTop = interpolate(centeredTop, tabsTop - expandedGap - compactHeight, lift)
    val playerLeft = interpolate(compactTabsLeft + side + gap, 0, widen)
    val playerRight = interpolate(compactSearchLeft - gap, width, widen)
    val searchLeft = maxOf(tabsRight, compactSearchLeft)
    val searchRight = maxOf(searchLeft, compactSearchLeft + side).coerceAtMost(width)
    val height = if (hasPlayer) -minOf(tabsTop, playerTop) else -tabsTop

    return BottomBarBounds(
        tabs = IntRect(tabsLeft, tabsTop + height, tabsRight, tabsBottom + height),
        player = if (hasPlayer) {
            IntRect(playerLeft, playerTop + height, playerRight, playerTop + compactHeight + height)
        } else {
            IntRect.Zero
        },
        search = IntRect(searchLeft, centeredTop + height, searchRight, centeredTop + compactHeight + height),
        height = height,
    )
}

private fun ease(t: Float): Float = t * t * (3f - 2f * t)

private fun interpolate(start: Int, end: Int, progress: Float): Int =
    (start + (end - start) * progress).roundToInt()
