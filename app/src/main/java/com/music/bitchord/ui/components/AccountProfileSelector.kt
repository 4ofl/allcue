package com.music.bitchord.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.auth.GoogleAccountSession
import com.music.bitchord.auth.YouTubeProfile
import com.music.bitchord.data.YouTubeLibrary
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.icons.SfIcons
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials

internal object AccountMenuAnchor {
    var bounds by mutableStateOf(Rect.Zero)
        private set

    fun locate(button: LayoutCoordinates) {
        if (button.isAttached) bounds = button.boundsInRoot()
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
internal fun AccountProfileSelector(
    visible: Boolean,
    signedIn: Boolean,
    youtubeConnected: Boolean,
    connectedChannel: YouTubeLibrary.Channel?,
    accounts: List<GoogleAccountSession>,
    activeAccountId: String?,
    activeProfileId: String?,
    hazeState: HazeState,
    onSelect: (GoogleAccountSession, YouTubeProfile) -> Unit,
    onAddAccount: () -> Unit,
    onConnectYouTube: () -> Unit,
    onRemoveAccount: (GoogleAccountSession) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val liquidGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val transition = updateTransition(visible, label = "profileMenu")
    val reveal = transition.animateFloat(
        transitionSpec = {
            if (reduceMotion) snap() else tween(if (targetState) 260 else 175, easing = FastOutSlowInEasing)
        },
        label = "profileMenuReveal",
    ) { open -> if (open) 1f else 0f }
    if (!transition.currentState && !transition.targetState && !transition.isRunning) return

    BackHandler(enabled = visible, onBack = onDismiss)
    var managing by remember { mutableStateOf(false) }
    val surface = MaterialTheme.colorScheme.surface
    val scrim = MaterialTheme.colorScheme.scrim
    val shape = RoundedCornerShape(24.dp)
    val safeDrawing = WindowInsets.safeDrawing
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val rowClip = remember { mutableStateOf(Rect.Zero) }
    val rowClipPath = remember { Path() }

    Box(modifier.fillMaxSize().onGloballyPositioned { rootOrigin = it.positionInRoot() }) {
        Box(
            Modifier.matchParentSize()
                .drawBehind { drawRect(scrim, alpha = reveal.value * 0.30f) }
                .clickable(enabled = visible, onClickLabel = stringResource(R.string.close), onClick = onDismiss),
        )
        Layout(
            modifier = Modifier.matchParentSize(),
            content = {
                Box(
                    Modifier.graphicsLayer { alpha = (reveal.value * 4f).coerceAtMost(1f) }
                        .clip(shape)
                        .then(
                            when {
                                liquidGlass -> Modifier.liquidGlass(shape)
                                reduceBlur -> Modifier.background(surface)
                                else -> Modifier.optimizedHazeEffect(hazeState, style = HazeMaterials.thin(surface))
                            },
                        )
                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), shape),
                )
                LazyColumn(
                    modifier = Modifier.graphicsLayer {
                        alpha = ((reveal.value - 0.78f) / 0.22f).coerceIn(0f, 1f)
                    }.drawWithContent {
                        val bounds = rowClip.value
                        val radius = minOf(24.dp.toPx(), bounds.width / 2f, bounds.height / 2f)
                        rowClipPath.reset()
                        rowClipPath.addRoundRect(RoundRect(bounds, CornerRadius(radius)))
                        clipPath(rowClipPath) { this@drawWithContent.drawContent() }
                    },
                    contentPadding = PaddingValues(vertical = 8.dp),
                    userScrollEnabled = visible,
                ) {
                    val visibleAccounts = if (signedIn) accounts else emptyList()
                    visibleAccounts.forEach { account ->
                        item {
                            Text(
                                account.email.ifBlank { account.name.ifBlank { stringResource(R.string.accounts) } },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                            )
                        }
                        items(account.profiles.size) { index ->
                            val profile = account.profiles[index]
                            ProfileRow(
                                profile, account.accountId == activeAccountId && profile.profileId == activeProfileId,
                                managing, { onSelect(account, profile); onDismiss() }, { onRemoveAccount(account) },
                            )
                        }
                    }
                    if (signedIn) {
                        item { SelectorAction(SfIcons.Add, stringResource(R.string.add_account), onClick = onAddAccount) }
                    } else if (youtubeConnected) {
                        item {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val avatar = connectedChannel?.thumbnailUrl
                                if (avatar != null) {
                                    AsyncImage(avatar, null, Modifier.size(34.dp).clip(MaterialTheme.shapes.extraLarge))
                                } else {
                                    Icon(SfIcons.AccountPlaceholder, null, Modifier.size(34.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    connectedChannel?.title ?: stringResource(R.string.youtube_music_account),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else {
                        item {
                            SelectorAction(
                                SfIcons.AccountPlaceholder,
                                stringResource(R.string.youtube_connect),
                                onClick = onConnectYouTube,
                            )
                        }
                    }
                    if (visibleAccounts.isNotEmpty()) {
                        item { SelectorAction(SfIcons.Close, stringResource(R.string.manage_accounts)) { managing = !managing } }
                    }
                    item { SelectorAction(SfIcons.Settings, stringResource(R.string.settings), onClick = onOpenSettings) }
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val margin = 12.dp.roundToPx()
            val panelWidth = (width - 2 * margin).coerceIn(1, 280.dp.roundToPx())
            val panelX = width - margin - panelWidth
            val anchor = AccountMenuAnchor.bounds.translate(-rootOrigin)
            val insetTop = (safeDrawing.getTop(this) - rootOrigin.y).coerceAtLeast(0f)
            val panelY = (maxOf(insetTop, anchor.bottom) + 6.dp.toPx()).roundToInt()
            val availableHeight = (height - panelY - 32.dp.roundToPx()).coerceAtLeast(1)
            val rows = measurables[1].measure(
                Constraints.fixedWidth(panelWidth).copy(maxHeight = minOf(availableHeight, 480.dp.roundToPx())),
            )
            val avatarSize = 34.dp.toPx()
            val center = if (anchor.width > 0f) {
                anchor.center
            } else {
                Offset(width - margin - avatarSize / 2f, insetTop + avatarSize / 2f)
            }
            val progress = reveal.value
            val glassX = lerp(center.x - avatarSize / 2f, panelX.toFloat(), progress).roundToInt()
            val glassY = lerp(center.y - avatarSize / 2f, panelY.toFloat(), progress).roundToInt()
            val glassWidth = lerp(avatarSize, rows.width.toFloat(), progress).roundToInt().coerceAtLeast(1)
            val glassHeight = lerp(avatarSize, rows.height.toFloat(), progress).roundToInt().coerceAtLeast(1)
            val glass = measurables[0].measure(Constraints.fixed(glassWidth, glassHeight))
            layout(width, height) {
                rowClip.value = Rect(
                    (glassX - panelX).toFloat(),
                    (glassY - panelY).toFloat(),
                    (glassX + glassWidth - panelX).toFloat(),
                    (glassY + glassHeight - panelY).toFloat(),
                )
                glass.place(glassX, glassY)
                rows.place(panelX, panelY)
            }
        }
    }
}

@Composable private fun ProfileRow(profile: YouTubeProfile, selected: Boolean, managing: Boolean,
    onClick: () -> Unit, onRemove: () -> Unit) {
    val description = stringResource(if (selected) R.string.selected_account else R.string.switch_account)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.RadioButton, onClick = if (managing) onRemove else onClick)
        .semantics { contentDescription = description }
        .padding(horizontal = 14.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (profile.avatar != null) AsyncImage(profile.avatar, null, Modifier.size(34.dp).clip(MaterialTheme.shapes.extraLarge))
        else Icon(SfIcons.AccountPlaceholder, null, Modifier.size(34.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) {
            Text(profile.name, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(profile.handle.ifBlank { stringResource(if (profile.isBrandAccount) R.string.brand_account else R.string.personal) },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected && !managing) Icon(Icons.Rounded.Check, stringResource(R.string.selected_account), tint = MaterialTheme.colorScheme.primary)
        if (managing) Text(stringResource(R.string.sign_out), color = MaterialTheme.colorScheme.error)
    }
}

@Composable private fun SelectorAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    iconSize: Dp = 22.dp,
    onClick: () -> Unit,
) {
    val foreground = MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        // In the avatars' column, so the labels line up with the names above.
        Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(iconSize), tint = foreground)
        }
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = foreground)
    }
}
