package com.music.bitchord.ui.screens

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.music.bitchord.R
import com.music.bitchord.data.scrobbling.LastFM
import com.music.bitchord.data.scrobbling.LastFmBackend
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun LastFmConnectDialog(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val browser = LocalUriHandler.current
    var attempt by remember { mutableStateOf<LastFmBackend.Attempt?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    val configured = LastFmBackend.isConfigured
    val finish = attempt != null

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.lastfm_connect)) },
        text = {
            val label = message ?: when {
                !configured -> R.string.lastfm_backend_unconfigured
                finish -> R.string.lastfm_browser_return
                else -> R.string.lastfm_browser_intro
            }
            Text(stringResource(label))
        },
        confirmButton = {
            if (configured) TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    message = null
                    scope.launch {
                        try {
                            val pending = attempt
                            if (pending == null) {
                                val started = LastFmBackend.start()
                                browser.openUri(started.authorizationUrl)
                                attempt = started
                            } else {
                                val connected = LastFmBackend.finish(pending)
                                if (connected == null) {
                                    message = R.string.lastfm_browser_pending
                                } else {
                                    AppSettings.setLastfmEnabled(false)
                                    AppSettings.setLastfmSessionKey(connected.session)
                                    AppSettings.setLastfmUsername(connected.username)
                                    AppSettings.setLastfmScrobbleEnabled(!connected.paused)
                                    AppSettings.setLastfmEnabled(true)
                                    onDismiss()
                                }
                            }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: LastFM.LastFmException) {
                            message = when (error.code) {
                                404 -> {
                                    attempt = null
                                    R.string.lastfm_browser_expired
                                }
                                429 -> R.string.lastfm_browser_wait
                                else -> R.string.lastfm_action_failed
                            }
                        } catch (_: Exception) {
                            message = R.string.lastfm_action_failed
                        } finally {
                            busy = false
                        }
                    }
                },
            ) {
                Text(stringResource(if (finish) R.string.lastfm_finish_connecting else R.string.lastfm_open_browser))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) }
        },
    )
}
