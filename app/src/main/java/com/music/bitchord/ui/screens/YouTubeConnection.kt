package com.music.bitchord.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.music.bitchord.R
import com.music.bitchord.data.YouTubeLibrary
import com.music.bitchord.data.backup.DriveAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** A single launcher above navigation so consent can return to the originating screen. */
@Composable
internal fun rememberConnectYouTube(): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun toast(resource: Int) = Toast.makeText(context, resource, Toast.LENGTH_SHORT).show()

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val wasPending = pending
        pending = false
        if (result.resultCode == Activity.RESULT_OK && wasPending) {
            busy = true
            scope.launch {
                try {
                    YouTubeLibrary.finishConnection(context, YouTubeLibrary.fromConsent(context, result.data))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    toast(R.string.youtube_connection_failed)
                } finally {
                    busy = false
                }
            }
        } else if (result.data != null) {
            toast(R.string.youtube_connection_failed)
        }
    }
    return {
        if (!busy && !pending) {
            if (!DriveAuth.available(context)) {
                toast(R.string.youtube_play_services_required)
            } else {
                busy = true
                scope.launch {
                    try {
                        when (val auth = YouTubeLibrary.authorize(context)) {
                            is YouTubeLibrary.Authorization.Granted -> YouTubeLibrary.finishConnection(context, auth)
                            is YouTubeLibrary.Authorization.Consent -> {
                                pending = true
                                consent.launch(IntentSenderRequest.Builder(auth.intent.intentSender).build())
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        pending = false
                        toast(R.string.youtube_connection_failed)
                    } finally {
                        busy = false
                    }
                }
            }
        }
    }
}
