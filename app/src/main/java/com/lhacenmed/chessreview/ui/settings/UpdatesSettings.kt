package com.lhacenmed.chessreview.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.app
import com.lhacenmed.chessreview.update.UpdateChannel
import com.lhacenmed.chessreview.update.UpdateChecker
import com.lhacenmed.chessreview.update.UpdateRegistry
import com.lhacenmed.chessreview.update.github.Release
import com.lhacenmed.chessreview.update.installedBuild
import com.lhacenmed.chessreview.update.support.toast
import com.lhacenmed.chessreview.update.ui.DialogButton
import com.lhacenmed.chessreview.update.ui.NewUpdateSheet
import com.lhacenmed.chessreview.update.ui.UpdateDialog
import com.lhacenmed.chessreview.update.ui.UpdateDownloadDialog
import com.lhacenmed.chessreview.update.ui.startUpdate
import com.lhacenmed.chessreview.ui.design.Divider
import com.lhacenmed.chessreview.ui.design.Green
import com.lhacenmed.chessreview.ui.design.PrimaryButton
import com.lhacenmed.chessreview.ui.design.SecondaryButton
import com.lhacenmed.chessreview.ui.design.Section
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.palette
import kotlinx.coroutines.launch

/** Where a check the user asked for stands - what the Updates page shows of it. */
private sealed interface UpdateCheck {
    data object Idle : UpdateCheck
    data object Checking : UpdateCheck
    data object UpToDate : UpdateCheck
    data class Available(val release: Release) : UpdateCheck
    data class Failed(val message: String?) : UpdateCheck
}

/**
 * Updates - Sona's Updates screen, as a settings page: its update card - the version installed and the newest
 * there is, a check to ask for it now and the changelog - then how updates are looked for and offered, and
 * what is coming.
 *
 * A newer version is offered from the card, in the update sheet; checking runs in the card's button rather
 * than over the page, and says so only when there is nothing new.
 */
@Composable
fun ColumnScope.UpdatesSettings(openChangelog: () -> Unit, openCommits: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val updateSettings = app.updateSettings
    val scope = rememberCoroutineScope()
    val channel by updateSettings.channel.flow.collectAsStateWithLifecycle(updateSettings.channel.value)
    val notifications by updateSettings.notifications.flow.collectAsStateWithLifecycle(updateSettings.notifications.value)
    val autoPrompt by updateSettings.autoPrompt.flow.collectAsStateWithLifecycle(updateSettings.autoPrompt.value)
    val autoUpdate by updateSettings.autoUpdate.flow.collectAsStateWithLifecycle(updateSettings.autoUpdate.value)
    val usesMobileData by updateSettings.usesMobileData.flow.collectAsStateWithLifecycle(updateSettings.usesMobileData.value)
    val latest by UpdateRegistry.latest.collectAsStateWithLifecycle()
    val installedBuild = remember { context.installedBuild() }

    var check by remember { mutableStateOf<UpdateCheck>(UpdateCheck.Idle) }
    var showArtifactConfirmation by rememberSaveable { mutableStateOf(false) }
    var showNotificationConfirmation by rememberSaveable { mutableStateOf(false) }
    // The release being downloaded from here; its progress lives in the registry, so nothing is lost with it.
    var updatingTo by remember { mutableStateOf<Release?>(null) }

    fun isUpdate(release: Release) = UpdateChecker.isUpdate(context, release)

    /** Asks GitHub now, whatever was kept - the Check for update button. */
    fun checkForUpdate() {
        if (check == UpdateCheck.Checking) return
        check = UpdateCheck.Checking
        scope.launch {
            check = app.updateMonitor.checkNow().fold(
                onSuccess = { found ->
                    if (isUpdate(found)) {
                        // Offered here, in this page's sheet, so the automatic one is not raised over it.
                        UpdateRegistry.dismissPrompt(found.versionName)
                        UpdateCheck.Available(found)
                    } else {
                        UpdateCheck.UpToDate
                    }
                },
                onFailure = { UpdateCheck.Failed(it.message) },
            )
        }
    }

    /** Offers [release] in the update sheet - the card's Update button, pressed - the automatic prompt put away with it. */
    fun reviewUpdate(release: Release) {
        UpdateRegistry.dismissPrompt(release.versionName)
        check = UpdateCheck.Available(release)
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scope.launch { updateSettings.setNotifications(true) }
    }
    val enableNotifications = {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            scope.launch { updateSettings.setNotifications(true) }
        }
    }

    // Sona's update card: the version installed, on which channel, and the newest there is - with the one
    // button that moves it forward: update to what was found, or look again.
    val latestRelease = latest
    val newer = latestRelease?.takeIf(::isUpdate)
    UpdateCard(
        version = installedBuild.versionName,
        channel = channel,
        supporting = when {
            !installedBuild.isUpdatable -> stringResource(R.string.updates_status_debug)
            latestRelease == null -> stringResource(R.string.updates_status_checking)
            newer != null -> stringResource(R.string.updates_latest_available, newer.versionName)
            else -> stringResource(R.string.updates_status_current)
        },
        isHighlighted = newer != null,
    ) {
        if (newer != null) {
            PrimaryButton(stringResource(R.string.updates_update_to, newer.versionName), Modifier.fillMaxWidth()) { reviewUpdate(newer) }
        } else {
            val isChecking = check == UpdateCheck.Checking
            SecondaryButton(
                stringResource(if (isChecking) R.string.updates_checking else R.string.updates_check_for_update),
                Modifier.fillMaxWidth(),
                icon = R.drawable.ic_sync,
                enabled = installedBuild.isUpdatable && !isChecking,
                onClick = ::checkForUpdate,
            )
        }
        SecondaryButton(stringResource(R.string.updates_view_changelog), Modifier.fillMaxWidth(), onClick = openChangelog)
    }

    Section(stringResource(R.string.updates_preferences_section)) {
        Choice(
            stringResource(R.string.updates_channel_title),
            UpdateChannel.entries.map { it to stringResource(channelLabelRes(it)) },
            channel,
        ) { chosen ->
            // Artifact is agreed to before it is chosen; going back to Stable needs no warning.
            if (chosen == UpdateChannel.ARTIFACT && channel != UpdateChannel.ARTIFACT) {
                showArtifactConfirmation = true
            } else {
                scope.launch { updateSettings.setChannel(chosen) }
            }
        }
        Toggle(
            stringResource(R.string.updates_auto_update_title),
            autoUpdate,
            stringResource(R.string.updates_auto_update_summary),
            enabled = installedBuild.isUpdatable,
        ) { on -> scope.launch { updateSettings.setAutoUpdate(on) } }
        AnimatedVisibility(visible = autoUpdate) {
            Toggle(
                stringResource(R.string.updates_mobile_data_title),
                usesMobileData,
                stringResource(R.string.updates_mobile_data_summary),
                enabled = installedBuild.isUpdatable,
            ) { on -> scope.launch { updateSettings.setUsesMobileData(on) } }
        }
        Toggle(stringResource(R.string.updates_auto_prompt_title), autoPrompt, stringResource(R.string.updates_auto_prompt_summary)) { on ->
            scope.launch { updateSettings.setAutoPrompt(on) }
        }
        Toggle(stringResource(R.string.updates_notifications_title), notifications, stringResource(R.string.updates_notifications_summary)) { on ->
            if (on) showNotificationConfirmation = true else scope.launch { updateSettings.setNotifications(false) }
        }
    }

    Section(stringResource(R.string.updates_development_section)) {
        Entry(R.drawable.ic_moves, stringResource(R.string.updates_recent_commits), stringResource(R.string.updates_commits_summary),
            Modifier.clickable(role = Role.Button, onClick = openCommits)) {
            Icon(painterResource(R.drawable.ic_next), null, Modifier.size(18.dp), tint = palette.textMuted)
        }
    }

    when (val current = check) {
        UpdateCheck.Idle, UpdateCheck.Checking -> Unit
        UpdateCheck.UpToDate -> {
            val message = stringResource(R.string.updates_status_current)
            LaunchedEffect(current) {
                context.toast(message)
                check = UpdateCheck.Idle
            }
        }
        is UpdateCheck.Failed -> MessageDialog(
            title = stringResource(R.string.updates_check_failed),
            onDismiss = { check = UpdateCheck.Idle },
        ) {
            Text(current.message ?: stringResource(R.string.updates_error_unknown), style = Type.body, color = palette.textSecondary)
        }
        is UpdateCheck.Available ->
            NewUpdateSheet(
                release = current.release,
                onUpdate = { apk ->
                    check = UpdateCheck.Idle
                    updatingTo = current.release
                    startUpdate(context, current.release, apk)
                },
                onDismissRequest = { check = UpdateCheck.Idle },
            )
    }

    updatingTo?.let { release -> UpdateDownloadDialog(release = release, onClose = { updatingTo = null }) }

    if (showNotificationConfirmation) {
        ConfirmationDialog(
            title = stringResource(R.string.updates_notifications_title),
            onConfirm = {
                showNotificationConfirmation = false
                enableNotifications()
            },
            onDismiss = { showNotificationConfirmation = false },
        ) {
            ChannelsExplanation()
        }
    }

    if (showArtifactConfirmation) {
        ConfirmationDialog(
            title = stringResource(R.string.updates_channel_artifact),
            onConfirm = {
                showArtifactConfirmation = false
                scope.launch { updateSettings.setChannel(UpdateChannel.ARTIFACT) }
            },
            onDismiss = { showArtifactConfirmation = false },
        ) {
            Text(stringResource(R.string.updates_artifact_confirmation), style = Type.body, color = palette.textSecondary)
        }
    }
}

/** Sona's hero card: the version installed, its channel, what is newer, and [actions] beneath. */
@Composable
private fun UpdateCard(
    version: String,
    channel: UpdateChannel,
    supporting: String,
    isHighlighted: Boolean,
    actions: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(top = 20.dp).clip(RoundedCornerShape(12.dp))
            .then(if (isHighlighted) Modifier.border(1.dp, Green, RoundedCornerShape(12.dp)) else Modifier)
            .background(palette.raised).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_update), null, Modifier.size(28.dp), tint = Green)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.updates_current_version), style = Type.caption, color = palette.textMuted)
                Text(version, style = Type.title, color = palette.textPrimary)
            }
            val isArtifact = channel == UpdateChannel.ARTIFACT
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .then(if (isArtifact) Modifier.background(Green) else Modifier.border(1.dp, palette.hairline, RoundedCornerShape(50)))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(stringResource(channelLabelRes(channel)), style = Type.label, color = if (isArtifact) Color.White else palette.textSecondary)
            }
        }
        Text(supporting, style = Type.body, color = if (isHighlighted) palette.textPrimary else palette.textSecondary)
        actions()
    }
}

/** A dialog that only says something, closed with OK. */
@Composable
private fun MessageDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    UpdateDialog(
        onDismissRequest = onDismiss,
        title = title,
        icon = R.drawable.ic_update,
        buttons = { DialogButton(label = stringResource(android.R.string.ok), onClick = onDismiss) },
    ) {
        content()
    }
}

/** A dialog asking before a change: Cancel, or OK to [onConfirm] it. */
@Composable
private fun ConfirmationDialog(title: String, onConfirm: () -> Unit, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    UpdateDialog(
        onDismissRequest = onDismiss,
        title = title,
        icon = R.drawable.ic_update,
        buttons = { DialogButton(label = stringResource(android.R.string.ok), onClick = onConfirm) },
        dismissButton = { DialogButton(label = stringResource(android.R.string.cancel), onClick = onDismiss) },
    ) {
        content()
    }
}

/** Sona's word on its channels, before notifications are turned on. */
@Composable
private fun ChannelsExplanation() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.updates_channel_warning_intro), style = Type.body, color = palette.textSecondary)
        ChannelExplanation(
            title = stringResource(R.string.updates_channel_warning_stable_title),
            lines = listOf(
                stringResource(R.string.updates_channel_warning_stable_source),
                stringResource(R.string.updates_channel_warning_stable_description),
            ),
        )
        ChannelExplanation(
            title = stringResource(R.string.updates_channel_warning_artifact_title),
            lines = listOf(
                stringResource(R.string.updates_channel_warning_artifact_source),
                stringResource(R.string.updates_channel_warning_artifact_risk),
            ),
        )
        Text(stringResource(R.string.updates_channel_warning_artifact_unstable), style = Type.caption, color = palette.textMuted)
        Text(stringResource(R.string.updates_channel_warning_acknowledgement), style = Type.caption, color = palette.textMuted)
    }
}

@Composable
private fun ChannelExplanation(title: String, lines: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, style = Type.body, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
        lines.forEach { Text(text = it, style = Type.caption, color = palette.textSecondary) }
    }
}

private fun channelLabelRes(channel: UpdateChannel): Int =
    when (channel) {
        UpdateChannel.STABLE -> R.string.updates_channel_stable
        UpdateChannel.ARTIFACT -> R.string.updates_channel_artifact
    }
