package com.music.bitchord.ui.components

import com.music.bitchord.R

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.launch
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials

/** The masked ListenBrainz token editor. */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun ListenBrainzTokenAlert(
    hazeState: HazeState,
    tokenInput: String,
    onTokenInputChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val hadToken = remember { tokenInput.isNotBlank() }
    val canSave = tokenInput.isNotBlank() || hadToken
    AlertScaffold(hazeState = hazeState, onDismiss = onDismiss) {
        CompactAlertBody(
            title = stringResource(R.string.listenbrainz_token),
            message = stringResource(R.string.listenbrainz_token_description),
        ) {
            CompactAlertField(
                label = stringResource(R.string.api_token),
                value = tokenInput,
                onValueChange = onTokenInputChange,
                isPassword = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canSave) onSave() }),
            )
        }
        CompactAlertActions(
            secondaryLabel = stringResource(R.string.cancel),
            onSecondary = onDismiss,
            primaryLabel = stringResource(R.string.save),
            onPrimary = onSave,
            primaryEnabled = canSave,
        )
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun LastfmLoginAlert(
    hazeState: HazeState,
    apiKeyInput: String,
    onApiKeyInputChange: (String) -> Unit,
    apiSecretInput: String,
    onApiSecretInputChange: (String) -> Unit,
    showApiCredentials: Boolean,
    usernameInput: String,
    onUsernameInputChange: (String) -> Unit,
    passwordInput: String,
    onPasswordInputChange: (String) -> Unit,
    error: String?,
    loading: Boolean,
    onSignIn: () -> Unit,
    onDismiss: () -> Unit,
) {
    var credentialsExpanded by remember { mutableStateOf(false) }
    val missingCredentials = showApiCredentials && (apiKeyInput.isBlank() || apiSecretInput.isBlank())
    val canSubmit = !loading && usernameInput.isNotBlank() && passwordInput.isNotBlank()
    fun submit() {
        if (!canSubmit) return
        if (missingCredentials) credentialsExpanded = true else onSignIn()
    }

    AlertScaffold(hazeState = hazeState, onDismiss = onDismiss) {
        CompactAlertBody(
            title = stringResource(R.string.lastfm_login),
            message = error ?: stringResource(R.string.lastfm_login_description),
            messageColor = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            CompactAlertField(
                label = stringResource(R.string.username),
                value = usernameInput,
                onValueChange = onUsernameInputChange,
                enabled = !loading,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
            CompactAlertField(
                label = stringResource(R.string.password),
                value = passwordInput,
                onValueChange = onPasswordInputChange,
                enabled = !loading,
                isPassword = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
            if (showApiCredentials) {
                CompactAlertDisclosure(
                    label = stringResource(R.string.lastfm_api_credentials),
                    detail = if (missingCredentials) stringResource(R.string.lastfm_api_credentials_required) else null,
                    expanded = credentialsExpanded,
                    enabled = !loading,
                    onToggle = { credentialsExpanded = !credentialsExpanded },
                )
                if (credentialsExpanded) {
                    CompactAlertField(
                        label = stringResource(R.string.lastfm_api_key_label),
                        value = apiKeyInput,
                        onValueChange = onApiKeyInputChange,
                        enabled = !loading,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    )
                    CompactAlertField(
                        label = stringResource(R.string.lastfm_api_secret_label),
                        value = apiSecretInput,
                        onValueChange = onApiSecretInputChange,
                        enabled = !loading,
                        isPassword = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                    )
                }
            }
        }
        CompactAlertActions(
            secondaryLabel = stringResource(R.string.cancel),
            onSecondary = onDismiss,
            primaryLabel = stringResource(if (loading) R.string.signing_in else R.string.sign_in),
            onPrimary = ::submit,
            primaryEnabled = canSubmit,
            secondaryEnabled = !loading,
        )
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun DiscordTokenAlert(
    hazeState: HazeState,
    tokenInput: String,
    onTokenInputChange: (String) -> Unit,
    error: String?,
    loading: Boolean,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val canSave = !loading && tokenInput.isNotBlank()
    AlertScaffold(hazeState = hazeState, onDismiss = onDismiss) {
        CompactAlertBody(
            title = stringResource(R.string.discord_token),
            message = error ?: stringResource(R.string.discord_token_description),
            messageColor = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            CompactAlertField(
                label = stringResource(R.string.token),
                value = tokenInput,
                onValueChange = onTokenInputChange,
                enabled = !loading,
                isPassword = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canSave) onSave() }),
            )
        }
        CompactAlertActions(
            secondaryLabel = stringResource(R.string.cancel),
            onSecondary = onDismiss,
            primaryLabel = stringResource(if (loading) R.string.checking else R.string.save),
            onPrimary = onSave,
            primaryEnabled = canSave,
            secondaryEnabled = !loading,
        )
    }
}

/**
 * One free-text presence field — an activity name, a button label.
 *
 * [message] is where the caller explains the field, including which `{...}`
 * variables it accepts, since that is the only place a user would find out.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun TextValueAlert(
    hazeState: HazeState,
    title: String,
    message: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    /** False greys Save out — for a field that isn't worth saving empty. */
    saveEnabled: Boolean = true,
    /** A third action between Save and Cancel, for a value that can be cleared. */
    onRemove: (() -> Unit)? = null,
) {
    AlertScaffold(hazeState = hazeState, onDismiss = onDismiss) {
        CompactAlertBody(title = title, message = message) {
            CompactAlertField(
                label = title,
                showLabel = false,
                value = value,
                onValueChange = onValueChange,
                placeholder = placeholder.takeUnless { it.equals(title, ignoreCase = true) }.orEmpty(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (saveEnabled) onSave() }),
            )
            if (onRemove != null) {
                CompactAlertButton(
                    label = stringResource(R.string.remove),
                    onClick = onRemove,
                    destructive = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        CompactAlertActions(
            secondaryLabel = stringResource(R.string.cancel),
            onSecondary = onDismiss,
            primaryLabel = stringResource(R.string.save),
            onPrimary = onSave,
            primaryEnabled = saveEnabled,
        )
    }
}

/**
 * One field of a server editor: the value, its change handler, the hint, and
 * how the keyboard behaves on it. The last field always gets Done-to-save
 * while the rest advance with Next, which is what every editor below already
 * did by hand.
 */
data class EditorField(
    val value: String,
    val onChange: (String) -> Unit,
    val placeholder: String,
    val keyboardType: KeyboardType = KeyboardType.Text,
    val isPassword: Boolean = false,
    val label: String = placeholder,
)

/** Shared editor for server addresses, connection tests, and saved sources. */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun ServerEditorAlert(
    hazeState: HazeState,
    title: String,
    description: String,
    fields: List<EditorField>,
    /** What the last test said, or null before one has been run. */
    status: String?,
    statusIsGood: Boolean,
    testing: Boolean,
    /** Whether there is enough typed in to be worth testing or saving. */
    canSubmit: Boolean,
    onTest: () -> Unit,
    onSave: () -> Unit,
    removeLabel: String? = null,
    /** Offered only when there is something stored to remove. */
    onRemove: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val canAct = canSubmit && !testing
    AlertScaffold(hazeState = hazeState, onDismiss = { if (!testing) onDismiss() }) {
        CompactAlertBody(title = title, message = description) {
            fields.forEachIndexed { index, field ->
                CompactAlertField(
                    label = field.label,
                    value = field.value,
                    onValueChange = field.onChange,
                    placeholder = field.placeholder.takeUnless { it == field.label }.orEmpty(),
                    enabled = !testing,
                    isPassword = field.isPassword,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = field.keyboardType,
                        imeAction = if (index == fields.lastIndex) ImeAction.Done else ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (canAct) onSave() }),
                )
            }
            CompactAlertButton(
                label = stringResource(if (testing) R.string.testing else R.string.test),
                onClick = onTest,
                enabled = canAct,
                modifier = Modifier.fillMaxWidth(),
            )
            if (status != null) {
                Text(
                    text = status,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (statusIsGood) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
            if (onRemove != null && removeLabel != null) {
                CompactAlertButton(
                    label = removeLabel,
                    onClick = onRemove,
                    enabled = !testing,
                    destructive = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        CompactAlertActions(
            secondaryLabel = stringResource(R.string.cancel),
            onSecondary = onDismiss,
            primaryLabel = stringResource(R.string.save),
            onPrimary = onSave,
            primaryEnabled = canAct,
            secondaryEnabled = !testing,
        )
    }
}

/**
 * One field of a hosted server editor: the saved value it opens with, the
 * hint, and how the keyboard behaves on it.
 */
data class FieldConfig(
    val initial: String,
    val placeholder: String,
    val keyboardType: KeyboardType = KeyboardType.Text,
    val isPassword: Boolean = false,
    val label: String = placeholder,
)

/**
 * A server editor that owns its own state: field values, the last test
 * result and the testing flag. The caller hands over fixed field configs
 * plus what test and save mean for those values, and gets back the same
 * frosted card as [ServerEditorAlert] — without the dozen remembered states
 * each host otherwise repeats.
 *
 * The configs are fixed per call site, so remembering once per opening is
 * sound; the host leaves composition on dismiss, which is when the next
 * opening starts over from the saved values.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun ServerEditorHost(
    hazeState: HazeState,
    title: String,
    description: String,
    fields: List<FieldConfig>,
    canSubmit: (List<String>) -> Boolean,
    testFailedRes: Int,
    onTest: suspend (List<String>) -> Result<Unit>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val states = remember { fields.map { mutableStateOf(it.initial) } }
    var status by remember { mutableStateOf<String?>(null) }
    var statusIsGood by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    val values = states.map { it.value }
    ServerEditorAlert(
        hazeState = hazeState,
        title = title,
        description = description,
        fields = fields.mapIndexed { index, field ->
            EditorField(
                value = states[index].value,
                onChange = { states[index].value = it; status = null },
                placeholder = field.placeholder,
                keyboardType = field.keyboardType,
                isPassword = field.isPassword,
                label = field.label,
            )
        },
        status = status,
        statusIsGood = statusIsGood,
        testing = testing,
        canSubmit = canSubmit(values),
        onTest = {
            testing = true
            status = null
            scope.launch {
                onTest(values).fold(
                    onSuccess = {
                        status = context.getString(R.string.connected)
                        statusIsGood = true
                    },
                    onFailure = {
                        status = context.getString(
                            testFailedRes,
                            it.message ?: context.getString(R.string.failed),
                        )
                        statusIsGood = false
                    },
                )
                testing = false
            }
        },
        onSave = { onSave(values) },
        onDismiss = onDismiss,
    )
}

/**
 * Add or edit a source that has an address — the addon editor.
 *
 * The same frosted card every other alert in this app uses, rather than the
 * Material `AlertDialog` this replaced. That one put a filled `OutlinedTextField`
 * and a row of cramped text buttons in the middle of a screen where nothing
 * else looks like that, and it read as a stock widget dropped into somebody
 * else's design.
 *
 * One field and up to four stacked actions. There is deliberately no name
 * field: an addon states its own name in its manifest, so asking the user to
 * invent one is asking for information the addon is about to supply anyway —
 * and a blank field would leave the row showing a bare hostname next to a
 * perfectly good published name.
 *
 * [status] is the one thing here that no other alert in the file needs:
 * The result appears below Test and distinguishes a valid source from an
 * address that responds without offering a usable add-on.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun AddonEditorAlert(
    hazeState: HazeState,
    title: String,
    description: String,
    urlValue: String,
    onUrlChange: (String) -> Unit,
    urlPlaceholder: String,
    /** What the last test said, or null before one has been run. */
    status: String?,
    statusIsGood: Boolean,
    testing: Boolean,
    /** Whether there is enough typed in to be worth testing or saving. */
    canSubmit: Boolean,
    onTest: () -> Unit,
    onSave: () -> Unit,
    /** Offered only for a source already stored — there is nothing to remove otherwise. */
    onRemove: (() -> Unit)?,
    /**
     * What [onRemove] is called, for the callers that are not removing a source.
     *
     * The party server's address wears this same card — one field, an address
     * to test, four stacked actions — and "Remove source" would be the one line
     * on it still talking about addons.
     */
    removeLabel: String? = null,
    onDismiss: () -> Unit,
    urlLabel: String? = null,
) {
    ServerEditorAlert(
        hazeState = hazeState,
        title = title,
        description = description,
        fields = listOf(
            EditorField(
                value = urlValue,
                onChange = onUrlChange,
                placeholder = urlPlaceholder,
                keyboardType = KeyboardType.Uri,
                label = urlLabel ?: stringResource(R.string.webdav_server_url),
            ),
        ),
        status = status,
        statusIsGood = statusIsGood,
        testing = testing,
        canSubmit = canSubmit,
        onTest = onTest,
        onSave = onSave,
        removeLabel = removeLabel ?: stringResource(R.string.remove_source),
        onRemove = onRemove,
        onDismiss = onDismiss,
    )
}

/**
 * A name clash mid-upload: the server already holds a file under the name a
 * track would land as.
 *
 * Three stacked outcomes rather than a yes/no — overwriting destroys the
 * server copy, so the non-destructive answer leads as the emphasised action.
 * [showApplyToAll] is only true mid-batch, where one answer can carry every
 * clash still queued behind this one.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun WebDavConflictAlert(
    hazeState: HazeState,
    fileName: String,
    showApplyToAll: Boolean,
    applyToAll: Boolean,
    onApplyToAllChange: (Boolean) -> Unit,
    onOverwrite: () -> Unit,
    onKeepBoth: () -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertScaffold(hazeState = hazeState, onDismiss = onDismiss) {
        CompactAlertBody(title = stringResource(R.string.webdav_file_exists), message = fileName) {
            if (showApplyToAll) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = ACTION_HEIGHT)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                        .liquidGlassRim(RoundedCornerShape(12.dp))
                        .toggleable(value = applyToAll, role = Role.Switch, onValueChange = onApplyToAllChange)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.webdav_apply_to_all),
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    IosSwitch(checked = applyToAll, onCheckedChange = null, compact = true)
                }
            }
            CompactAlertButton(
                label = stringResource(R.string.webdav_keep_both),
                onClick = onKeepBoth,
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
            CompactAlertButton(
                label = stringResource(R.string.webdav_overwrite),
                onClick = onOverwrite,
                destructive = true,
                modifier = Modifier.fillMaxWidth(),
            )
            CompactAlertButton(
                label = stringResource(R.string.webdav_skip),
                onClick = onSkip,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * A two-action confirmation using the same frosted UIAlertController shell as
 * the addon editor. Kept here so warnings opened from settings do not fall back
 * to a visually unrelated Material dialog.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun ConfirmationAlert(
    hazeState: HazeState,
    title: String,
    description: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertScaffold(hazeState = hazeState, onDismiss = onDismiss) {
        CompactAlertBody(title = title, message = description)
        CompactAlertActions(
            secondaryLabel = stringResource(R.string.cancel),
            onSecondary = onDismiss,
            primaryLabel = confirmLabel,
            onPrimary = onConfirm,
        )
    }
}

/**
 * [ConfirmationAlert] with nothing to confirm: a title, an explanation and
 * one OK. For telling the listener why something didn't happen, in the same
 * frosted shell as the rest, rather than in a system dialog that looks like
 * it belongs to another app.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun InfoAlert(
    hazeState: HazeState,
    title: String,
    description: String,
    onDismiss: () -> Unit,
    /**
     * Opens the alert in a window of its own, above every other window.
     *
     * Needed whenever what prompted it can be on screen in another window: the
     * full player and the track menu are both bottom-sheet dialogs, and an
     * alert drawn in the activity's window opens *behind* them — found only
     * once the player was closed, long after the tap it was answering.
     */
    inOwnWindow: Boolean = false,
) {
    if (inOwnWindow) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            // The scaffold draws its own flat scrim; the platform's would double it.
            SideEffect { window?.setDimAmount(0f) }
            InfoAlertFrame(hazeState, title, description, onDismiss, frosted = false)
        }
    } else {
        InfoAlertFrame(hazeState, title, description, onDismiss, frosted = true)
    }
}

@Composable
private fun InfoAlertFrame(
    hazeState: HazeState,
    title: String,
    description: String,
    onDismiss: () -> Unit,
    frosted: Boolean,
) {
    AlertScaffold(hazeState = hazeState, onDismiss = onDismiss, frosted = frosted) {
        CompactAlertBody(title = title, message = description)
        CompactAlertActions(primaryLabel = stringResource(android.R.string.ok), onPrimary = onDismiss)
    }
}

/** A single-select list with a trailing checkmark and optional explicit confirmation. */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun <T> ChoiceAlert(
    hazeState: HazeState,
    title: String,
    message: String?,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    detail: (T) -> String? = { null },
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    confirmSelection: Boolean = false,
) {
    var pending by remember(selected) { mutableStateOf(selected) }
    AlertScaffold(hazeState = hazeState, onDismiss = onDismiss) {
        CompactAlertBody(title = title, message = message) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    .selectableGroup(),
            ) {
                options.forEachIndexed { index, option ->
                    if (index > 0) AlertRule(Modifier.padding(horizontal = 12.dp))
                    ChoiceRow(
                        label = label(option),
                        detail = detail(option),
                        checked = option == pending,
                        onClick = { if (confirmSelection) pending = option else onSelect(option) },
                    )
                }
            }
        }
        if (confirmSelection) {
            CompactAlertActions(
                secondaryLabel = stringResource(R.string.cancel),
                onSecondary = onDismiss,
                primaryLabel = stringResource(R.string.done),
                onPrimary = { onSelect(pending) },
            )
        } else {
            CompactAlertActions(primaryLabel = stringResource(R.string.cancel), onPrimary = onDismiss)
        }
    }
}

@Composable
private fun ChoiceRow(
    label: String,
    detail: String?,
    checked: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ACTION_HEIGHT)
            // iOS washes the whole row instead of drawing a ripple inside it.
            .background(
                if (pressed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f) else Color.Transparent,
            )
            .selectable(
                selected = checked,
                indication = null,
                interactionSource = interactionSource,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 15.sp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        if (checked) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
internal fun CompactAlertBody(
    title: String,
    message: String? = null,
    messageColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!message.isNullOrBlank()) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = messageColor,
                )
            }
        }
        content()
    }
}

@Composable
internal fun CompactAlertField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    showLabel: Boolean = true,
    enabled: Boolean = true,
    isPassword: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (showLabel) {
            Text(
                text = label,
                modifier = Modifier.clearAndSetSemantics {},
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        PillTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            modifier = Modifier
                .liquidGlassRim(RoundedCornerShape(11.dp))
                .semantics(mergeDescendants = true) { contentDescription = label },
            enabled = enabled,
            isPassword = isPassword,
            container = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
        )
    }
}

@Composable
internal fun CompactAlertDisclosure(
    label: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    detail: String? = null,
    enabled: Boolean = true,
) {
    val state = stringResource(if (expanded) R.string.alert_expanded else R.string.alert_collapsed)
    Column {
        AlertRule()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ACTION_HEIGHT)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = enabled, role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = state }
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                if (detail != null) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun CompactAlertActions(
    primaryLabel: String,
    onPrimary: () -> Unit,
    primaryEnabled: Boolean = true,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    secondaryEnabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (secondaryLabel != null && onSecondary != null) {
            CompactAlertButton(
                label = secondaryLabel,
                onClick = onSecondary,
                enabled = secondaryEnabled,
                modifier = Modifier.weight(1f),
            )
        }
        CompactAlertButton(
            label = primaryLabel,
            onClick = onPrimary,
            primary = true,
            enabled = primaryEnabled,
            modifier = Modifier.weight(if (secondaryLabel == null) 1f else 1.35f),
        )
    }
}

@Composable
internal fun CompactAlertButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    destructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    val background = if (primary && enabled) colors.primary else colors.onSurface.copy(alpha = 0.08f)
    val foreground = when {
        !enabled -> colors.onSurface.copy(alpha = 0.38f)
        destructive -> colors.error
        primary -> colors.onPrimary
        else -> colors.onSurface
    }
    Box(
        modifier = modifier
            .heightIn(min = ACTION_HEIGHT)
            .clip(shape)
            .background(background)
            .liquidGlassRim(shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = foreground,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

private val COMPACT_ALERT_WIDTH = 304.dp
private val COMPACT_ALERT_SHAPE = RoundedCornerShape(28.dp)

/** The scrim and frosted card shared by the compact alerts. */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
internal fun AlertScaffold(
    hazeState: HazeState,
    onDismiss: () -> Unit,
    /**
     * False for an alert in a window of its own, where [hazeState] has nothing
     * to blur — Haze reads only its own window. The card is then the plain
     * surface the reduced-blur setting uses; see [InfoAlert]'s `inOwnWindow`.
     */
    frosted: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val useGlass = frosted && !reduceDynamicBlur && LocalLiquidGlassEnabled.current && isGlassSupported()
    val surface = MaterialTheme.colorScheme.surface
    val shape = COMPACT_ALERT_SHAPE
    val panel = if (useGlass) {
        // A modal needs a denser tint than the navigation bar to keep text readable over artwork.
        Modifier.liquidGlass(shape, surfaceTint = surface.copy(alpha = if (surface.luminance() > 0.5f) 0.82f else 0.74f))
    } else {
        val fill = if (reduceDynamicBlur || !frosted) {
            Modifier.background(surface)
        } else {
            Modifier.optimizedHazeEffect(hazeState, style = HazeMaterials.regular(surface))
        }
        Modifier.iosMenuShadow(shape)
            .clip(shape)
            .then(fill)
            .border(GLASS_EDGE_WIDTH, iosMenuColors().rim, shape)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SCRIM_COLOR)
            .imePadding()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(COMPACT_ALERT_WIDTH)
                .then(panel)
                .clip(shape)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                )
                .verticalScroll(rememberScrollState()),
            content = content,
        )
    }
}
