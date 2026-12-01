package com.allan.frameplayer

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.DefaultTrackNameProvider
import androidx.media3.ui.R as MediaR
import androidx.media3.ui.compose.state.rememberPlaybackSpeedState
import com.au.module_gson.mmkv.mmkvGetBool
import com.au.module_gson.mmkv.mmkvSetAny

private enum class Setting(@StringRes val title: Int) {
    Speed(R.string.preview_playback_speed),
    Audio(R.string.preview_audio_track),
    Zoom(R.string.preview_center_zoom),
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerSettings(
    player: ExoPlayer,
    zoom: Float,
    onZoom: (Float) -> Unit,
    expanded: Boolean,
    onExpand: (Boolean) -> Unit,
) {
    var section by remember { mutableStateOf<Setting?>(null) }
    var autoPlay by remember { mutableStateOf(mmkvGetBool("auto_play", true)) }
    val speed = rememberPlaybackSpeedState(player)
    var tracks by remember(player) { mutableStateOf(player.currentTracks) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(newTracks: Tracks) { tracks = newTracks }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    Box {
        PlayerIcon(MediaR.drawable.exo_styled_controls_settings, MediaR.string.exo_controls_settings_description, onClick = {
            section = null
            onExpand(true)
        })
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpand(false) }) {
            when (section) {
                null -> {
                    Setting.entries.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(stringResource(item.title)) },
                            enabled = item != Setting.Audio || tracks.isTypeSupported(C.TRACK_TYPE_AUDIO),
                            onClick = { section = item },
                        )
                    }
                    SettingChoice(stringResource(R.string.preview_auto_play), autoPlay) {
                        autoPlay = !autoPlay
                        mmkvSetAny("auto_play", autoPlay)
                        onExpand(false)
                    }
                }
                Setting.Speed -> listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { value ->
                    SettingChoice("$value×", value == speed.playbackSpeed) {
                        speed.updatePlaybackSpeed(value)
                        onExpand(false)
                    }
                }
                Setting.Zoom -> listOf(100, 110, 120, 135, 150, 175, 200).forEach { percent ->
                    SettingChoice("$percent%", zoom == percent / 100f) {
                        onZoom(percent / 100f)
                        onExpand(false)
                    }
                }
                Setting.Audio -> {
                    val resources = LocalContext.current.resources
                    val names = remember(resources) { DefaultTrackNameProvider(resources) }
                    val parameters = player.trackSelectionParameters
                    SettingChoice(stringResource(MediaR.string.exo_track_selection_auto),
                        parameters.overrides.values.none { it.type == C.TRACK_TYPE_AUDIO }) {
                        player.trackSelectionParameters = parameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_AUDIO).build()
                        onExpand(false)
                    }
                    tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.forEach { group ->
                        for (i in 0 until group.length) {
                            if (group.isTrackSupported(i)) {
                                SettingChoice(names.getTrackName(group.getTrackFormat(i)), group.isTrackSelected(i)) {
                                    player.trackSelectionParameters = parameters.buildUpon()
                                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i)).build()
                                    onExpand(false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label) }, trailingIcon = { if (selected) Text("✓") }, onClick = onClick)
}
