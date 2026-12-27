package io.github.dominikponniah.verso.ui.viewer

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.composables.icons.lucide.R as Lucide
import io.github.dominikponniah.verso.R
import io.github.dominikponniah.verso.data.Library
import io.github.dominikponniah.verso.ui.Icon
import io.github.dominikponniah.verso.ui.Label
import io.github.dominikponniah.verso.ui.Type
import io.github.dominikponniah.verso.ui.glass
import io.github.dominikponniah.verso.ui.timeline.duration
import kotlinx.coroutines.delay

/** The video on the page shown, played from the server with the sign-in's header, which the bridge gives. */
@OptIn(UnstableApi::class)
@Composable
fun BoxScope.Video(library: Library, id: String, ratio: Float, controls: Boolean, onTap: () -> Unit) {
    val context = LocalContext.current
    val player = remember(id) {
        val request = library.api.videoRequest(id)
        val source = DefaultHttpDataSource.Factory().setDefaultRequestProperties(request.headers.associate { it.name to it.value })
        ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(source)).build().apply {
            setMediaItem(MediaItem.fromUri(request.url))
            prepare()
            playWhenReady = true
        }
    }
    var playing by remember(player) { mutableStateOf(true) }
    var ready by remember(player) { mutableStateOf(false) }
    var failed by remember(player) { mutableStateOf(false) }
    var position by remember(player) { mutableFloatStateOf(0f) }
    var scrubbing by remember(player) { mutableStateOf(false) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onRenderedFirstFrame() {
                ready = true
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                failed = true
            }
        }
        player.addListener(listener)
        onDispose { player.release() }
    }
    LifecycleResumeEffect(player) { onPauseOrDispose { player.pause() } }
    LaunchedEffect(player) {
        while (true) {
            if (!scrubbing && player.duration > 0) position = player.currentPosition.toFloat() / player.duration
            delay(200)
        }
    }

    // Under the surface until its first frame the preview behind shows through.
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onTap() } }, contentAlignment = Alignment.Center) {
        // A texture, which the viewer can scale and fade with the page. Not quite invisible before the first frame: a
        // view that is not drawn gets no texture to render into.
        PlayerSurface(
            player, Modifier.aspectRatio(ratio).graphicsLayer { alpha = if (ready) 1f else 0.01f },
            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
        )
    }
    if (failed) {
        Box(Modifier.align(Alignment.Center).glass().padding(16.dp)) { Label(stringResource(R.string.cannot_play), Type.footnote) }
    }
    if (controls && !failed) {
        Box(
            Modifier.align(Alignment.Center).glass().clickable {
                if (player.isPlaying) {
                    player.pause()
                } else {
                    if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                    player.play()
                }
            }.size(64.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (playing) Lucide.drawable.lucide_ic_pause else Lucide.drawable.lucide_ic_play,
                stringResource(if (playing) R.string.pause else R.string.play), 28.dp,
            )
        }
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 72.dp)
                .glass().padding(horizontal = 14.dp).height(36.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val length = player.duration.coerceAtLeast(0)
            Label(duration((position * length).toLong().toULong()), Type.caption, modifier = Modifier.padding(end = 10.dp))
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .pointerInput(player) {
                        fun seek(x: Float) {
                            position = (x / size.width).coerceIn(0f, 1f)
                            if (player.duration > 0) player.seekTo((position * player.duration).toLong())
                        }
                        detectHorizontalDragGestures(
                            onDragStart = { scrubbing = true },
                            onDragEnd = { scrubbing = false },
                            onDragCancel = { scrubbing = false },
                        ) { change, _ -> seek(change.position.x) }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color(0x66808080)))
                Box(Modifier.fillMaxWidth(position.coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(Color.White))
            }
            Label(duration(length.toULong()), Type.caption, modifier = Modifier.padding(start = 10.dp))
        }
    }
}

