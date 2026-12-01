package com.allan.frameplayer

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.R as MediaR
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.media3.ui.compose.state.rememberErrorState
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import com.au.module_android.log.logEx
import com.au.module_gson.mmkv.mmkvGetBool
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.milliseconds

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun FramePlayerScreen(videos: List<Uri>, onClose: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val view = LocalView.current
    var index by rememberSaveable { mutableIntStateOf(0) }
    var position by rememberSaveable { mutableLongStateOf(0L) }
    var resumePlay by rememberSaveable { mutableStateOf(mmkvGetBool("auto_play", true)) }
    var speed by rememberSaveable { mutableFloatStateOf(1f) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var trackSelection by remember { mutableStateOf<TrackSelectionParameters?>(null) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }

    LifecycleStartEffect(videos) {
        val current = ExoPlayer.Builder(context).build()
        current.setAudioAttributes(AudioAttributes.DEFAULT, true)
        current.setHandleAudioBecomingNoisy(true)
        current.setSeekParameters(SeekParameters.EXACT)
        current.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { view.keepScreenOn = isPlaying }
            override fun onPlayerError(error: PlaybackException) {
                logEx(throwable = error) { "Frame playback failed" }
            }
        })
        current.setMediaItems(videos.map { MediaItem.fromUri(it) }, index, position)
        current.playWhenReady = resumePlay
        current.setPlaybackSpeed(speed)
        trackSelection?.let { current.trackSelectionParameters = it }
        current.prepare()
        player = current
        onStopOrDispose {
            index = current.currentMediaItemIndex
            position = current.currentPosition
            resumePlay = current.playWhenReady
            speed = current.playbackParameters.speed
            trackSelection = current.trackSelectionParameters
            current.release()
            player = null
            view.keepScreenOn = false
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black).clipToBounds(), contentAlignment = Alignment.Center) {
        val current = player ?: return@Box
        var controlsVisible by remember { mutableStateOf(true) }
        var adjusting by remember { mutableStateOf(false) }
        var menuOpen by remember { mutableStateOf(false) }
        val play = rememberPlayPauseButtonState(current)
        val error = rememberErrorState(current).error
        LaunchedEffect(controlsVisible, play.showPlay, menuOpen, adjusting, error) {
            if (controlsVisible && !play.showPlay && !menuOpen && !adjusting && error == null) {
                delay(2000.milliseconds)
                controlsVisible = false
            }
        }
        ContentFrame(current, Modifier.fillMaxSize().scale(zoom), surfaceType = SURFACE_TYPE_TEXTURE_VIEW)
        Box(Modifier.fillMaxSize().clickable { controlsVisible = !controlsVisible })
        if (error != null) {
            Text(stringResource(R.string.preview_video_error), Modifier.padding(24.dp), color = Color.White)
        }
        if (controlsVisible || error != null) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    PlayerIcon(R.drawable.ic_close_preview, R.string.preview_close, onClick = onClose)
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    MovableControlRow("transport", 0.5f, 0.5f, { adjusting = it }) {
                        if (videos.size > 1) {
                            PlayerIcon(MediaR.drawable.exo_styled_controls_previous, MediaR.string.exo_controls_previous_description,
                                onClick = current::seekToPreviousMediaItem)
                        }
                        PlayerIcon(MediaR.drawable.exo_styled_controls_rewind, MediaR.string.exo_controls_rewind_description,
                            onClick = current::seekBack)
                        PlayerIcon(
                            if (play.showPlay) MediaR.drawable.exo_styled_controls_play else MediaR.drawable.exo_styled_controls_pause,
                            if (play.showPlay) MediaR.string.exo_controls_play_description else MediaR.string.exo_controls_pause_description,
                            onClick = play::onClick, enabled = play.isEnabled,
                        )
                        PlayerIcon(MediaR.drawable.exo_styled_controls_fastforward, MediaR.string.exo_controls_fastforward_description,
                            onClick = current::seekForward)
                        if (videos.size > 1) {
                            PlayerIcon(MediaR.drawable.exo_styled_controls_next, MediaR.string.exo_controls_next_description,
                                onClick = current::seekToNextMediaItem)
                        }
                    }
                    MovableControlRow("frames", 1f, 0.12f, { adjusting = it }) {
                        FrameButtons(current)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VideoProgress(current, { adjusting = it }, Modifier.weight(1f))
                    PlayerSettings(current, zoom, { zoom = it }, menuOpen, { menuOpen = it })
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun FrameButtons(player: ExoPlayer) {
    var ready by remember(player) { mutableStateOf(false) }
    DisposableEffect(player) {
        fun update() {
            ready = player.isCurrentMediaItemSeekable && player.playerError == null &&
                (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_ENDED)
        }
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = update()
        }
        player.addListener(listener)
        update()
        onDispose { player.removeListener(listener) }
    }
    val progress = rememberProgressStateWithTickInterval(player)
    val forward = ready && progress.currentPositionMs < progress.durationMs - 1
    PlayerIcon(R.drawable.ic_frame_back, R.string.preview_back_ten_frames_drag,
        onClick = { player.stepFrames(-10) }, enabled = ready && progress.currentPositionMs > 0)
    PlayerIcon(R.drawable.ic_frame_forward, R.string.preview_next_frame_drag,
        onClick = { player.stepFrames(1) }, enabled = forward)
    PlayerIcon(R.drawable.ic_frame_forward_ten, R.string.preview_next_ten_frames_drag,
        onClick = { player.stepFrames(10) }, enabled = forward)
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun ExoPlayer.stepFrames(frames: Int) {
    if (duration <= 0 || !isCurrentMediaItemSeekable ||
        (playbackState != Player.STATE_READY && playbackState != Player.STATE_ENDED)) return
    pause()
    val fps = videoFormat?.frameRate ?: -1f
    // 与原预览一致，按标称帧率精确 seek，缺少帧率时每帧按 33 毫秒估算。
    val delta = if (fps.isFinite() && fps > 0f) (1000.0 * frames / fps).roundToLong() else 33L * frames
    seekTo(max(0L, min(duration - 1, currentPosition + delta)))
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoProgress(player: ExoPlayer, onScrubbing: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val progress = rememberProgressStateWithTickInterval(player)
    val duration = progress.durationMs
    var drag by remember(player) { mutableStateOf<Float?>(null) }
    val position = drag?.let { (it * duration).roundToLong() } ?: progress.currentPositionMs
    Column(modifier) {
        Text(
            stringResource(R.string.preview_video_progress, formatTime(position), if (duration > 0) formatTime(duration) else "—"),
            color = Color.White, style = MaterialTheme.typography.labelMedium,
        )
        Slider(
            value = drag ?: if (duration > 0) min(1f, max(0f, position.toFloat() / duration)) else 0f,
            onValueChange = { drag = it; onScrubbing(true) },
            onValueChangeFinished = {
                drag?.let { player.seekTo((it * duration).roundToLong()) }
                drag = null
                onScrubbing(false)
            },
            enabled = duration > 0 && player.isCurrentMediaItemSeekable,
        )
    }
}

private fun formatTime(ms: Long): String = String.format(
    Locale.getDefault(), "%02d:%02d:%02d.%02d", ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, ms % 1000 / 10,
)

@Composable
fun PlayerIcon(
    icon: Int,
    description: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Icon(
            painterResource(icon), stringResource(description), Modifier.size(26.dp),
            tint = Color.White.copy(alpha = if (enabled) 1f else 0.4f),
        )
    }
}
