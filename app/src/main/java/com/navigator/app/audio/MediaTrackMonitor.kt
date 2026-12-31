package com.navigator.app.audio

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.navigator.app.logging.AppLogger
import com.navigator.app.notifications.AppNotificationListener

/**
 * Watches the phone's media sessions and reports the track that is playing
 * ("Title by Artist"), or null once nothing is. Uses the same
 * MediaSessionManager + notification-listener component the media buttons
 * already use, so it needs no extra permission - but it does need notification
 * access, so [start] is called again whenever that is granted.
 *
 * A player usually publishes a new title, artist and state as separate events
 * within a few milliseconds; [SETTLE_MS] folds them into one report.
 */
class MediaTrackMonitor(
    private val context: Context,
    private val onTrackChanged: (track: String?, isNew: Boolean) -> Unit,
) {
    private companion object {
        const val SETTLE_MS = 300L
    }

    private class Hook(val controller: MediaController, val callback: MediaController.Callback)

    private val handler = Handler(Looper.getMainLooper())
    private var manager: MediaSessionManager? = null
    private val hooks = LinkedHashMap<MediaSession.Token, Hook>()
    private var currentTrack: String? = null
    private var lastAnnounced: String? = null
    private var refreshPending = false

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            hookControllers(controllers ?: emptyList())
        }

    private val refresh = Runnable {
        refreshPending = false
        runCatching { publish() }.onFailure { AppLogger.log("Music", "!! Reading the media session failed: $it") }
    }

    fun start() {
        val mgr = context.getSystemService(MediaSessionManager::class.java) ?: return
        val component = ComponentName(context, AppNotificationListener::class.java)
        try {
            mgr.removeOnActiveSessionsChangedListener(sessionsListener)
            mgr.addOnActiveSessionsChangedListener(sessionsListener, component, handler)
            manager = mgr
            hookControllers(mgr.getActiveSessions(component))
            AppLogger.log("Music", "MediaTrackMonitor started")
        } catch (e: SecurityException) {
            AppLogger.log("Music", "MediaTrackMonitor: no notification-listener access yet")
        }
    }

    private fun hookControllers(controllers: List<MediaController>) {
        val active = controllers.map { it.sessionToken }.toSet()
        val it = hooks.entries.iterator()
        while (it.hasNext()) {
            val (token, hook) = it.next()
            if (token in active) continue
            runCatching { hook.controller.unregisterCallback(hook.callback) }
            it.remove()
        }
        for (c in controllers) {
            if (hooks.containsKey(c.sessionToken)) continue
            val cb = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) = scheduleRefresh()
                override fun onPlaybackStateChanged(state: PlaybackState?) = scheduleRefresh()
            }
            runCatching { c.registerCallback(cb, handler) }
            hooks[c.sessionToken] = Hook(c, cb)
        }
        scheduleRefresh()
    }

    private fun scheduleRefresh() {
        if (refreshPending) return
        refreshPending = true
        handler.postDelayed(refresh, SETTLE_MS)
    }

    private fun isPlaying(state: PlaybackState?) =
        state?.state == PlaybackState.STATE_PLAYING || state?.state == PlaybackState.STATE_BUFFERING

    /** The session that is playing; otherwise the first that still names a track. */
    private fun currentController(): MediaController? {
        val controllers = hooks.values.map { it.controller }
        return controllers.firstOrNull { isPlaying(it.playbackState) && titleOf(it.metadata).isNotEmpty() }
            ?: controllers.firstOrNull { titleOf(it.metadata).isNotEmpty() }
    }

    private fun titleOf(md: MediaMetadata?): String =
        md?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()

    private fun publish() {
        val controller = currentController()
        val md = controller?.metadata
        val state = controller?.playbackState
        val title = titleOf(md)
        if (controller == null || md == null || title.isEmpty()) {
            NowPlayingRepository.update(null)
            report(null)
            return
        }
        val artist = (md.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST))?.trim().orEmpty()
        val playing = isPlaying(state)
        val appLabel = runCatching {
            context.packageManager.getApplicationLabel(
                context.packageManager.getApplicationInfo(controller.packageName, 0)
            ).toString()
        }.getOrDefault(controller.packageName)
        NowPlayingRepository.update(
            NowPlayingRepository.NowPlaying(
                title = title,
                artist = artist,
                albumArt = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART),
                isPlaying = playing,
                positionMs = state?.position ?: 0L,
                durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
                positionUpdateRealtimeMs = state?.lastPositionUpdateTime?.takeIf { it > 0L }
                    ?: SystemClock.elapsedRealtime(),
                playbackSpeed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
                appLabel = appLabel,
            )
        )
        report((if (artist.isNotEmpty()) "$title by $artist" else title).takeIf { playing })
    }

    private fun report(track: String?) {
        if (track == currentTrack) return
        currentTrack = track
        val isNew = track != null && track != lastAnnounced
        if (isNew) {
            lastAnnounced = track
            AppLogger.log("Music", "Track changed -> \"$track\"")
        }
        onTrackChanged(track, isNew)
    }

    /**
     * Seconds left in the currently-PLAYING track, or null if nothing is
     * playing / the session doesn't report duration. A session reports its
     * position only when something changes, so the time since is added.
     */
    fun nowPlayingRemainingSec(): Long? {
        for (hook in hooks.values) {
            val state = runCatching { hook.controller.playbackState }.getOrNull() ?: continue
            if (state.state != PlaybackState.STATE_PLAYING) continue
            val duration = runCatching {
                hook.controller.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)
            }.getOrNull() ?: continue
            if (duration <= 0) continue
            val sinceUpdate = if (state.lastPositionUpdateTime > 0L) {
                (SystemClock.elapsedRealtime() - state.lastPositionUpdateTime).coerceAtLeast(0L)
            } else 0L
            val position = state.position + (sinceUpdate * state.playbackSpeed).toLong()
            return ((duration - position) / 1000).coerceAtLeast(0L)
        }
        return null
    }

    fun stop() {
        handler.removeCallbacks(refresh)
        refreshPending = false
        hooks.values.forEach { hook -> runCatching { hook.controller.unregisterCallback(hook.callback) } }
        hooks.clear()
        manager?.let { m -> runCatching { m.removeOnActiveSessionsChangedListener(sessionsListener) } }
        manager = null
        currentTrack = null
        lastAnnounced = null
        NowPlayingRepository.update(null)
    }
}
