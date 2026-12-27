package io.github.dominikponniah.verso.upload

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.composables.icons.lucide.R as Lucide
import io.github.dominikponniah.verso.R
import io.github.dominikponniah.verso.ui.FilledButton
import io.github.dominikponniah.verso.ui.GlassButton
import io.github.dominikponniah.verso.ui.Group
import io.github.dominikponniah.verso.ui.Icon
import io.github.dominikponniah.verso.ui.Label
import io.github.dominikponniah.verso.ui.LargeTitlePage
import io.github.dominikponniah.verso.ui.LocalPalette
import io.github.dominikponniah.verso.ui.Separator
import io.github.dominikponniah.verso.ui.TextButton
import io.github.dominikponniah.verso.ui.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Choosing what to upload, starting it and seeing how far it is. */
@Composable
fun UploadPage(onBack: () -> Unit, onUploaded: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalPalette.current
    val settings = remember { UploadSettings(context) }
    var access by remember { mutableStateOf(Media.access(context)) }
    var asked by remember { mutableStateOf(false) }
    var wifiOnly by remember { mutableStateOf(settings.wifiOnly) }
    var chosen by remember { mutableStateOf(settings.folders) }
    var returned by remember { mutableStateOf(0) }
    LifecycleResumeEffect(Unit) {
        access = Media.access(context)
        returned++
        onPauseOrDispose { }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        access = Media.access(context)
        asked = true
        returned++
    }
    val folders by produceState<List<MediaFolder>?>(null, access, returned) {
        value = if (access == Media.Access.None) null else withContext(Dispatchers.IO) { Media.folders(Media.items(context)) }
    }
    val work by remember { WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(UploadWorker.NAME) }
        .collectAsState(emptyList())
    val info = work.lastOrNull()
    val running = info != null && !info.state.isFinished
    LaunchedEffect(info?.state) { if (info?.state == WorkInfo.State.SUCCEEDED) onUploaded() }

    LargeTitlePage(
        stringResource(R.string.upload),
        trailing = { GlassButton(Lucide.drawable.lucide_ic_x, stringResource(R.string.back), onBack) },
    ) {
        if (access == Media.Access.None) {
            item {
                Label(stringResource(R.string.upload_access), color = palette.secondary, modifier = Modifier.padding(bottom = 16.dp))
                FilledButton(stringResource(R.string.allow_access), enabled = true) { ask.launch(Media.permissions) }
                if (asked) {
                    // Refused twice, Android no longer asks: the app's settings are the way.
                    TextButton(stringResource(R.string.open_settings)) {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    }
                }
            }
            return@LargeTitlePage
        }
        val all = folders
        if (all == null) {
            item { Label(stringResource(R.string.loading), color = palette.secondary) }
            return@LargeTitlePage
        }
        val selected = chosen ?: settings.chosen(all)
        val count = all.filter { it.id in selected }.sumOf { it.count }
        item {
            if (access == Media.Access.Some) {
                Label(stringResource(R.string.upload_some), Type.footnote, palette.secondary, Modifier.padding(bottom = 12.dp))
                TextButton(stringResource(R.string.allow_access)) { ask.launch(Media.permissions) }
            }
            val progress = info?.let {
                UploadProgress.from(if (it.state.isFinished) it.outputData else it.progress)
            }
            val status = when {
                info == null -> null
                info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED ->
                    stringResource(if (wifiOnly) R.string.upload_waiting_wifi else R.string.upload_waiting)
                info.state == WorkInfo.State.CANCELLED -> stringResource(R.string.upload_cancelled)
                info.state == WorkInfo.State.FAILED -> stringResource(R.string.upload_stopped)
                progress == null || progress.total == 0 -> stringResource(R.string.uploading)
                info.state == WorkInfo.State.RUNNING -> stringResource(R.string.upload_progress, progress.done, progress.total)
                else -> stringResource(R.string.upload_result, progress.sent, progress.done, progress.total)
            }
            status?.let { Label(it, Type.headline, modifier = Modifier.padding(bottom = 4.dp)) }
            progress?.takeIf { it.failed > 0 }?.let {
                Label(stringResource(R.string.upload_failed, it.failed, it.error ?: ""), Type.footnote, palette.destructive)
            }
            Box(Modifier.padding(top = 12.dp, bottom = 20.dp)) {
                if (running) {
                    TextButton(stringResource(R.string.cancel), palette.destructive) { UploadWorker.cancel(context) }
                } else {
                    FilledButton(stringResource(R.string.upload_now), enabled = count > 0) { UploadWorker.start(context) }
                }
            }
            Group {
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !running, role = Role.Switch) {
                        wifiOnly = !wifiOnly
                        settings.wifiOnly = wifiOnly
                    }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Label(stringResource(R.string.wifi_only), modifier = Modifier.weight(1f))
                    Switch(wifiOnly)
                }
            }
            Label(stringResource(R.string.folders), Type.title, modifier = Modifier.padding(top = 24.dp, bottom = 10.dp))
            Group {
                all.forEachIndexed { place, folder ->
                    if (place > 0) Separator()
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = !running, role = Role.Checkbox) {
                            val next = if (folder.id in selected) selected - folder.id else selected + folder.id
                            chosen = next
                            settings.folders = next
                        }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Label(folder.name.ifEmpty { "/" }, maxLines = 1)
                            Label(pluralStringResource(R.plurals.items, folder.count, folder.count), Type.footnote, palette.secondary)
                        }
                        if (folder.id in selected) Icon(Lucide.drawable.lucide_ic_check, null, 20.dp, palette.accent)
                    }
                }
            }
            Label(stringResource(R.string.upload_note), Type.footnote, palette.secondary, Modifier.padding(top = 12.dp))
        }
    }
}

/** An iPhone's switch. */
@Composable
private fun Switch(on: Boolean) {
    val place by animateDpAsState(if (on) 22.dp else 2.dp, label = "switch")
    Box(Modifier.size(51.dp, 31.dp).clip(CircleShape).background(if (on) Color(0xFF34C759) else LocalPalette.current.separator)) {
        Box(Modifier.offset(x = place, y = 2.dp).size(27.dp).clip(CircleShape).background(Color.White))
    }
}
