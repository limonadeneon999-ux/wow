package com.carstudio.app.data

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.carstudio.app.media.MediaListenerService

data class MediaSnapshot(
    val title: String,
    val artist: String,
    val album: String = "",
    val playing: Boolean,
    val art: ImageBitmap?,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val canSeek: Boolean = false,
    val player: String = "",
    val packageName: String? = null,
    val updatedAt: Long = 0L
) {
    val progress: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

object MediaRepository {

    private fun component(context: Context) =
        ComponentName(context, MediaListenerService::class.java)

    fun hasAccess(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.isNotificationListenerAccessGranted(component(context))
        } else {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            enabled.contains(component(context).flattenToString())
        }
    }.getOrDefault(false)

    fun sessions(context: Context): List<MediaController> = runCatching {
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        manager.getActiveSessions(component(context))
    }.getOrDefault(emptyList())

    /**
     * Lecteur à piloter : celui choisi dans les réglages s'il existe encore,
     * sinon la session en lecture, sinon la première qui a des métadonnées.
     */
    fun controller(context: Context, preferred: String = ""): MediaController? {
        val sessions = sessions(context)
        if (preferred.isNotBlank()) {
            sessions.firstOrNull { it.packageName == preferred && it.metadata != null }?.let { return it }
        }
        return sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessions.firstOrNull { it.metadata != null }
    }

    /** Lecteurs actuellement visibles, pour la liste des réglages. */
    fun players(context: Context): List<Pair<String, String>> = sessions(context)
        .filter { it.metadata != null }
        .map { it.packageName to playerLabel(context, it.packageName) }
        .filter { it.second.isNotBlank() }
        .distinctBy { it.first }
        .sortedBy { it.second.lowercase() }

    fun snapshot(context: Context, preferred: String = ""): MediaSnapshot? {
        val controller = controller(context, preferred) ?: return null
        val metadata = controller.metadata ?: return null
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: return null
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val art: Bitmap? = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val state = controller.playbackState
        val packageName = controller.packageName
        return MediaSnapshot(
            title = title,
            artist = artist,
            album = album,
            playing = state?.state == PlaybackState.STATE_PLAYING,
            art = art?.asImageBitmap(),
            positionMs = state?.position?.coerceAtLeast(0L) ?: 0L,
            durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L),
            canSeek = state?.actions?.and(PlaybackState.ACTION_SEEK_TO) != 0L,
            player = playerLabel(context, packageName),
            packageName = packageName,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun playerLabel(context: Context, packageName: String?): String {
        if (packageName.isNullOrBlank()) return ""
        return runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault("")
    }

    fun openAccessSettings(context: Context) {
        runCatching {
            context.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun playPause(context: Context, preferred: String = "") {
        val controller = controller(context, preferred) ?: return
        if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) {
            controller.transportControls.pause()
        } else {
            controller.transportControls.play()
        }
    }

    fun next(context: Context, preferred: String = "") {
        controller(context, preferred)?.transportControls?.skipToNext()
    }

    fun previous(context: Context, preferred: String = "") {
        controller(context, preferred)?.transportControls?.skipToPrevious()
    }

    fun seekTo(context: Context, positionMs: Long, preferred: String = "") {
        controller(context, preferred)?.transportControls?.seekTo(positionMs.coerceAtLeast(0L))
    }
}
