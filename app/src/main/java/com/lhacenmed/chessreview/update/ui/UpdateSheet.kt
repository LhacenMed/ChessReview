package com.lhacenmed.chessreview.update.ui

import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.ui.design.PrimaryButton
import com.lhacenmed.chessreview.ui.design.Sheet
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.update.UpdateRegistry
import com.lhacenmed.chessreview.update.UpdateState
import com.lhacenmed.chessreview.update.github.Release
import com.lhacenmed.chessreview.update.github.ReleaseApk
import com.lhacenmed.chessreview.update.installedBuild

/**
 * A newer version, and what it brings - ArchiveTune's update sheet: its version, its notes, which of its APKs
 * to update with, and the button that updates to it. [onUpdate] is called with the sheet already on its way
 * out, and the APK chosen - null for a release with none to choose from.
 */
@Composable
fun NewUpdateSheet(
    release: Release,
    onUpdate: (ReleaseApk?) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    var selectedApk by remember(release) { mutableStateOf(release.initialApk(context)) }

    Sheet(
        close = onDismissRequest,
        header = {
            Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                Text(
                    text = stringResource(R.string.update_new_available),
                    style = Type.title,
                    color = palette.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                // The version, as a tag beneath the title.
                Box(
                    Modifier
                        .border(1.dp, palette.hairline, RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(text = release.versionName, style = Type.label, color = palette.textSecondary)
                }
                Spacer(Modifier.height(12.dp))
            }
        },
    ) {
        Column(modifier = Modifier.padding(horizontal = 24.dp)) {
            val notes = release.notes
            if (notes.isNullOrBlank()) {
                Text(text = stringResource(R.string.update_notes_unavailable), style = Type.body, color = palette.textSecondary)
            } else {
                ReleaseNotes(markdown = notes, modifier = Modifier.fillMaxWidth().padding(end = 8.dp))
            }
            Spacer(Modifier.height(12.dp))
            // A choice only where the release offers one: Chess Review's carry a single APK.
            selectedApk?.takeIf { release.apks.size > 1 }?.let { apk ->
                ApkVariantPicker(
                    apks = release.apks,
                    selected = apk,
                    onSelect = { selectedApk = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
            }
            PrimaryButton(
                label = stringResource(R.string.update_action),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    dismiss()
                    onUpdate(selectedApk)
                },
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** The APK the sheet opens on: the one already downloaded for this release, else the one for the running build. */
private fun Release.initialApk(context: Context): ReleaseApk? {
    val staged = (UpdateRegistry.stateOf() as? UpdateState.Downloaded)?.staged?.takeIf { it.versionName == versionName }
    return staged?.variant?.let(::apkOf) ?: apkFor(context.installedBuild())
}
