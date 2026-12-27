package io.github.dominikponniah.verso.upload

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.composables.icons.lucide.R as Lucide
import io.github.dominikponniah.verso.R
import io.github.dominikponniah.verso.ui.FilledButton
import io.github.dominikponniah.verso.ui.Group
import io.github.dominikponniah.verso.ui.Icon
import io.github.dominikponniah.verso.ui.Label
import io.github.dominikponniah.verso.ui.LocalPalette
import io.github.dominikponniah.verso.ui.Separator
import io.github.dominikponniah.verso.ui.SwitchRow
import io.github.dominikponniah.verso.ui.TextButton
import io.github.dominikponniah.verso.ui.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Green = Color(0xFF34C759)
private val Orange = Color(0xFFFF9500)

private class Look(val folders: List<MediaFolder>, val selected: Set<String>, val total: Int, val there: Int, val unfiled: Int)

/**
 * The Backup page, laid out as the iPhone's: the status at the top with one bar and one button, then what is on this
 * phone, the options and the folders.
 */
@Composable
fun ColumnScope.BackupPage() {
    val context = LocalContext.current
    val palette = LocalPalette.current
    val settings = remember { UploadSettings(context) }
    var access by remember { mutableStateOf(Media.access(context)) }
    var asked by remember { mutableStateOf(false) }
    // Counts what changes the settings or the phone's files, for the page to read them again.
    var changes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        access = Media.access(context)
        changes++
        onPauseOrDispose { }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        access = Media.access(context)
        asked = true
        changes++
        AutoUpload.apply(context)
    }
    val work by remember { WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(UploadWorker.NAME) }
        .collectAsState(emptyList())
    val info = work.lastOrNull()
    val running = info?.state == WorkInfo.State.RUNNING
    val waiting = info?.state == WorkInfo.State.ENQUEUED || info?.state == WorkInfo.State.BLOCKED
    val progress = info?.let { UploadProgress.from(if (it.state.isFinished) it.outputData else it.progress) }

    if (access == Media.Access.None) {
        Status(Lucide.drawable.lucide_ic_cloud_upload, palette.accent, stringResource(R.string.backup), stringResource(R.string.upload_access))
        FilledButton(stringResource(R.string.allow_access), enabled = true) { ask.launch(Media.permissions) }
        if (asked) {
            // Refused twice, Android no longer asks: the app's settings are the way.
            TextButton(stringResource(R.string.open_settings)) {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            }
        }
        return
    }

    val look by produceState<Look?>(null, access, changes, progress?.done, info?.state) {
        value = withContext(Dispatchers.IO) {
            val all = Media.items(context)
            val folders = Media.folders(all)
            val selected = settings.chosen(folders)
            val items = all.filter { it.folder in selected }
            val ledger = Ledger(context)
            // What is on the server but not yet in its folder's album.
            val unfiled = if (settings.folderAlbums) items.count { it.key in ledger && !ledger.isAlbumed(it.key) && it.folderName.isNotBlank() } else 0
            Look(folders, selected, items.size, items.count { it.key in ledger }, unfiled)
        }
    }
    val now = look
    if (now == null) {
        Label(stringResource(R.string.loading), color = palette.secondary)
        return
    }
    val open = now.total - now.there
    val error = progress?.error?.takeIf { progress.failed > 0 }
    val automatic = settings.automatic.also { changes }

    val (icon, color, title) = when {
        running -> Triple(Lucide.drawable.lucide_ic_cloud_upload, palette.accent, R.string.backing_up)
        info?.state == WorkInfo.State.FAILED -> Triple(Lucide.drawable.lucide_ic_triangle_alert, Orange, R.string.backup_stopped)
        open == 0 && now.unfiled == 0 -> Triple(Lucide.drawable.lucide_ic_cloud_check, Green, R.string.backed_up)
        waiting -> Triple(Lucide.drawable.lucide_ic_cloud, palette.secondary, R.string.backup_waiting)
        else -> Triple(Lucide.drawable.lucide_ic_cloud_upload, palette.accent, R.string.backup)
    }
    val line = when {
        info?.state == WorkInfo.State.FAILED -> error ?: ""
        open == 0 && now.unfiled == 0 -> pluralStringResource(R.plurals.items, now.total, now.total)
        waiting -> stringResource(
            when {
                settings.chargingOnly && automatic -> R.string.waits_charger
                settings.cellularPhotos || settings.cellularVideos -> R.string.upload_waiting
                else -> R.string.upload_waiting_wifi
            },
        )
        open == 0 -> pluralStringResource(R.plurals.to_file, now.unfiled, now.unfiled)
        else -> pluralStringResource(R.plurals.to_go, open, open)
    }
    Status(icon, color, stringResource(title), line)
    if (now.total > 0) {
        Row(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (now.there > 0) Box(Modifier.weight(now.there.toFloat()).fillMaxHeight().background(Green))
            if (open > 0) Box(Modifier.weight(open.toFloat()).fillMaxHeight().background(palette.accent))
        }
    }
    if (error != null && info?.state != WorkInfo.State.FAILED) Label(error, Type.footnote, Orange, Modifier.padding(top = 8.dp))
    Box(Modifier.padding(top = 16.dp)) {
        if (running) {
            TextButton(stringResource(R.string.cancel), palette.destructive) { UploadWorker.cancel(context) }
        } else {
            FilledButton(stringResource(R.string.upload_now), enabled = open > 0 || now.unfiled > 0) { UploadWorker.start(context, byHand = true) }
        }
    }
    if (access == Media.Access.Some) {
        Label(stringResource(R.string.upload_some), Type.footnote, palette.secondary, Modifier.padding(top = 12.dp))
        TextButton(stringResource(R.string.allow_access)) { ask.launch(Media.permissions) }
    }

    Header(stringResource(R.string.on_this_phone, pluralStringResource(R.plurals.items, now.total, now.total)))
    Group {
        Legend(Green, stringResource(R.string.in_immich), now.there)
        Separator()
        Legend(palette.accent, stringResource(R.string.to_upload), open)
    }

    fun changed() {
        changes++
        // A request still waiting was made for the settings as they were: ask anew.
        if (waiting) {
            if (settings.automatic) UploadWorker.cancel(context) else UploadWorker.start(context, byHand = true)
        }
        AutoUpload.apply(context)
    }
    Header(stringResource(R.string.uploading_options))
    Group {
        SwitchRow(stringResource(R.string.automatic), automatic) {
            settings.automatic = it
            // Switched off, what runs stops too, as turning backup off does on the iPhone.
            if (!it) UploadWorker.cancel(context)
            changes++
            if (it) changed() else AutoUpload.apply(context)
        }
        Separator()
        SwitchRow(stringResource(R.string.cellular_photos), settings.cellularPhotos.also { changes }) {
            settings.cellularPhotos = it
            changed()
        }
        Separator()
        SwitchRow(stringResource(R.string.cellular_videos), settings.cellularVideos.also { changes }) {
            settings.cellularVideos = it
            changed()
        }
        Separator()
        SwitchRow(stringResource(R.string.charging_only), settings.chargingOnly.also { changes }) {
            settings.chargingOnly = it
            changed()
        }
    }

    Header(stringResource(R.string.folders))
    Group {
        now.folders.forEachIndexed { place, folder ->
            if (place > 0) Separator()
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Checkbox) {
                    settings.folders = if (folder.id in now.selected) now.selected - folder.id else now.selected + folder.id
                    changed()
                }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Label(folder.name.ifEmpty { "/" }, maxLines = 1)
                    Label(pluralStringResource(R.plurals.items, folder.count, folder.count), Type.footnote, palette.secondary)
                }
                if (folder.id in now.selected) Icon(Lucide.drawable.lucide_ic_check, null, 20.dp, palette.accent)
            }
        }
    }
    Box(Modifier.padding(top = 16.dp)) {
        Group {
            SwitchRow(stringResource(R.string.folder_albums), settings.folderAlbums.also { changes }) {
                settings.folderAlbums = it
                changed()
            }
        }
    }
    Label(stringResource(R.string.folder_albums_note), Type.footnote, palette.secondary, Modifier.padding(16.dp, 10.dp))
    Label(stringResource(R.string.upload_note), Type.footnote, palette.secondary, Modifier.padding(16.dp, 10.dp))
}

@Composable
private fun Status(icon: Int, color: Color, title: String, line: String) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, 64.dp, color)
        Label(title, Type.title, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        Label(line, Type.footnote.copy(textAlign = TextAlign.Center), LocalPalette.current.secondary)
    }
}

@Composable
private fun Header(text: String) {
    Label(text, Type.headline, LocalPalette.current.secondary, Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp))
}

@Composable
private fun Legend(color: Color, name: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(end = 14.dp).size(10.dp).clip(CircleShape).background(color))
        Label(name, modifier = Modifier.weight(1f))
        Label("%,d".format(count), color = LocalPalette.current.secondary)
    }
}
