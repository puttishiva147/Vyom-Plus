package com.shiva.vyomplus.launcher

import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock

/** Players the person closed here, until they play again. */
private val closed = HashSet<String>()

private fun MediaController.mark() = packageName + "|" + metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)

/**
 * Apps often keep their player registered long after they are swiped away. It counts only while it is
 * playing, on another device, or was paused within the last two minutes.
 */
fun MediaController.alive(): Boolean {
    val state = playbackState ?: return false
    if (state.state == PlaybackState.STATE_PLAYING || state.state == PlaybackState.STATE_BUFFERING) { closed.remove(mark()); return true }
    if (mark() in closed) return false
    if (playbackInfo?.playbackType == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE) return state.state != PlaybackState.STATE_NONE
    return state.state == PlaybackState.STATE_PAUSED && SystemClock.elapsedRealtime() - state.lastPositionUpdateTime < 120_000
}

fun MediaController.closePlayer() { closed.add(mark()); transportControls.stop() }
