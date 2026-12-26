package com.shiva.vyomplus.launcher

/*
 * The buttons of notifications on the lock screen, and the player cards made from media notifications. A Cast or
 * TV session is shown this way, with the same buttons the phone's own lock screen has.
 */

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.os.Build
import android.service.notification.StatusBarNotification

/** One button of a notification. [locked] means the phone must be unlocked before it may run. */
class NoteButton(val label: String, val icon: Bitmap?, val intent: PendingIntent, val locked: Boolean)

/** A notification that controls something playing, here or on another device. */
class LockMedia(
    val key: String, val pkg: String, val title: String, val sub: String, val art: Bitmap?,
    val buttons: List<NoteButton>, val controller: MediaController?, val open: PendingIntent?,
)

private fun picture(ctx: Context, icon: Icon?, side: Int): Bitmap? = try {
    icon?.loadDrawable(ctx)?.let { drawable ->
        Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).also {
            drawable.setBounds(0, 0, side, side)
            drawable.draw(Canvas(it))
        }
    }
} catch (e: Exception) { null }

fun noteButtons(ctx: Context, n: Notification, most: Int): List<NoteButton> = n.actions.orEmpty().mapNotNull { action ->
    val intent = action.actionIntent ?: return@mapNotNull null
    // Buttons that need typing, such as Reply, are left to the app itself.
    if (!action.remoteInputs.isNullOrEmpty()) return@mapNotNull null
    // Anything that opens a screen, or asks for authentication, waits for the unlock.
    val locked = Build.VERSION.SDK_INT >= 31 && (intent.isActivity || action.isAuthenticationRequired)
    NoteButton(action.title?.toString().orEmpty(), picture(ctx, action.getIcon(), 64), intent, locked)
}.take(most)

@Suppress("DEPRECATION")
private fun session(n: Notification): MediaSession.Token? = n.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION)

fun isMedia(n: Notification) = n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)

fun readMedia(ctx: Context, active: Array<StatusBarNotification>?): List<LockMedia> =
    active.orEmpty().filter { isMedia(it.notification) && it.notification.visibility != Notification.VISIBILITY_SECRET }
        .sortedByDescending { it.postTime }.take(3).map {
            val n = it.notification
            val controller = try { session(n)?.let { token -> MediaController(ctx, token) } } catch (e: RuntimeException) { null }
            val data = controller?.metadata
            fun extra(key: String) = n.extras.getCharSequence(key)?.toString().orEmpty()
            LockMedia(
                it.key, it.packageName,
                extra(Notification.EXTRA_TITLE).ifBlank { data?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty() },
                extra(Notification.EXTRA_TEXT).ifBlank { data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty() },
                picture(ctx, n.getLargeIcon(), 192) ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART),
                noteButtons(ctx, n, 5), controller, n.contentIntent,
            )
        }
