package com.music.bitchord.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.LocalAppBackdrop
import com.music.bitchord.ui.components.LocalLiquidGlassEnabled
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.components.liquidGlass

internal val WelcomeBackground = Color(0xFF131014)
internal val WelcomeInk = Color(0xFFFFF3EB)

@Composable
fun OnboardingScreen(
    youtubeConnected: Boolean,
    launchIconVisible: Boolean,
    onLogoPositioned: (Rect) -> Unit,
    onConnectYouTube: () -> Unit,
    onImport: () -> Unit,
    onFinish: () -> Unit,
) {
    BackHandler(onBack = onFinish)
    val backdrop = rememberLayerBackdrop()
    val glass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) reveal.snapTo(1f)
        else reveal.animateTo(1f, tween(durationMillis = 390, delayMillis = 265))
    }
    val secondary = Color(0xFFDACBD2)
    CompositionLocalProvider(LocalAppBackdrop provides backdrop) {
        Box(Modifier.fillMaxSize().background(WelcomeBackground)) {
            Box(
                Modifier.fillMaxSize().layerBackdrop(backdrop)
                    .pointerInput(Unit) { detectTapGestures {} }
                    .drawWithCache {
                        val warm = Brush.radialGradient(
                            listOf(Color(0x907C3935), Color.Transparent),
                            center = Offset(size.width * 0.90f, size.height * 0.31f),
                            radius = size.height * 0.55f,
                        )
                        val cool = Brush.radialGradient(
                            listOf(Color(0x70563D85), Color.Transparent),
                            center = Offset(size.width * 0.14f, size.height * 0.46f),
                            radius = size.height * 0.40f,
                        )
                        onDrawBehind {
                            drawRect(WelcomeBackground)
                            drawRect(warm)
                            drawRect(cool)
                        }
                    },
            )
            BoxWithConstraints(
                Modifier.align(Alignment.Center).widthIn(max = 430.dp)
                    .fillMaxSize().systemBarsPadding(),
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                        .fillMaxWidth().padding(horizontal = 28.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onFinish, enabled = !launchIconVisible) {
                            Text(stringResource(R.string.onboarding_skip), color = secondary)
                        }
                    }
                    Column(
                        Modifier.padding(vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_logo),
                            contentDescription = null,
                            tint = WelcomeInk,
                            modifier = Modifier.size(68.dp)
                                .onGloballyPositioned { onLogoPositioned(it.boundsInWindow()) }
                                .graphicsLayer { alpha = if (launchIconVisible) 0f else 1f },
                        )
                        Column(Modifier.graphicsLayer {
                            alpha = reveal.value
                            translationY = (1f - reveal.value) * 9.dp.toPx()
                        }) {
                            Text(
                                stringResource(R.string.onboarding_welcome),
                                color = WelcomeInk, fontSize = 49.sp, lineHeight = 50.sp,
                                fontWeight = FontWeight.Bold, letterSpacing = (-2).sp,
                            )
                            Text(
                                stringResource(R.string.onboarding_welcome_body),
                                color = secondary, fontSize = 16.sp, lineHeight = 24.sp,
                                modifier = Modifier.padding(top = 14.dp),
                            )
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().graphicsLayer {
                            alpha = reveal.value
                            translationY = (1f - reveal.value) * 12.dp.toPx()
                        },
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onFinish,
                            enabled = !launchIconVisible,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = WelcomeInk, contentColor = WelcomeBackground),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                        ) { Text(stringResource(R.string.onboarding_start_listening)) }
                        OutlinedButton(
                            onClick = onImport,
                            enabled = !launchIconVisible,
                            shape = CircleShape,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WelcomeInk),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).then(
                                if (glass) Modifier.liquidGlass(CircleShape, Color.White.copy(alpha = 0.12f))
                                else Modifier.background(Color.White.copy(alpha = 0.08f), CircleShape),
                            ),
                        ) { Text(stringResource(R.string.onboarding_import_playlist)) }
                        if (!youtubeConnected) {
                            TextButton(onClick = onConnectYouTube, enabled = !launchIconVisible, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.youtube_connect), color = secondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReplayNamePrompt(initialName: String, onSave: (String) -> Unit, onSkip: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initialName.take(80)) }
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text(stringResource(R.string.onboarding_name_prompt)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(80) },
                label = { Text(stringResource(R.string.onboarding_name_hint)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim()) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text(stringResource(R.string.later)) }
        },
    )
}
