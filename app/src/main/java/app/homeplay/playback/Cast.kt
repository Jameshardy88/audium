package app.homeplay.playback

import android.content.Context
import android.net.Uri
import androidx.media3.cast.DefaultMediaItemConverter
import androidx.media3.cast.MediaItemConverter
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import app.homeplay.data.Abs
import app.homeplay.data.Navidrome
import app.homeplay.data.Prefs
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaQueueItem
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Tells Google Cast to use its standard audio player on the speaker or TV. */
class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions =
        CastOptions.Builder()
            .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
            .setStopReceiverApplicationWhenEndingSession(true)
            .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

/**
 * Turns what Audium plays into something a Chromecast can play by itself:
 * - The speaker isn't on Tailscale, so server addresses switch to their home-network ones (Settings, Casting).
 * - Audiobookshelf needs its login in the link, as the speaker can't send it separately.
 * - Files saved on the phone play from the server's copy instead.
 * The original item is remembered, so the rest of the app sees exactly what it queued.
 */
class CastConverter : MediaItemConverter {
    private val default = DefaultMediaItemConverter()
    private val originals = ConcurrentHashMap<String, MediaItem>()

    override fun toMediaQueueItem(mediaItem: MediaItem): MediaQueueItem {
        originals[mediaItem.mediaId] = mediaItem
        return default.toMediaQueueItem(castable(mediaItem))
    }

    override fun toMediaItem(mediaQueueItem: MediaQueueItem): MediaItem {
        val m = default.toMediaItem(mediaQueueItem)
        return originals[m.mediaId] ?: m
    }

    companion object {
        private fun swapHost(url: String, from: String, to: String): String =
            if (to.isNotBlank() && from.isNotBlank() && url.startsWith(from)) to.trimEnd('/') + url.removePrefix(from) else url

        private fun withAbsToken(url: String): String =
            if (Prefs.absToken.isEmpty() || url.contains("token=")) url
            else url + (if (url.contains('?')) "&" else "?") + "token=" + Uri.encode(Prefs.absToken)

        /** A link the speaker can open on its own. */
        fun castUrl(url: String): String = when {
            Prefs.absUrl.isNotEmpty() && url.startsWith(Prefs.absUrl) -> swapHost(withAbsToken(url), Prefs.absUrl, Prefs.castAbsUrl)
            Prefs.ndUrl.isNotEmpty() && url.startsWith(Prefs.ndUrl) -> swapHost(url, Prefs.ndUrl, Prefs.castNdUrl)
            else -> url
        }

        fun castable(item: MediaItem): MediaItem {
            val ex = item.mediaMetadata.extras
            val kind = ex?.getString(Items.KIND) ?: "music"
            val uri = item.localConfiguration?.uri ?: item.requestMetadata.mediaUri ?: return item
            // Saved on the phone: play the server's copy.
            val remote = if (uri.scheme == "file") {
                when (kind) {
                    "music" -> Navidrome.streamUrl(ex?.getString(Items.SONG).orEmpty())
                    else -> Abs.fileUrl(ex?.getString(Items.ITEM).orEmpty(), File(uri.path.orEmpty()).nameWithoutExtension)
                }
            } else uri.toString()
            val ext = (if (uri.scheme == "file") File(uri.path.orEmpty()).extension else "").lowercase()
            val mime = when {
                kind == "radio" && ex?.getBoolean(Items.HLS) == true -> MimeTypes.APPLICATION_M3U8
                ext == "m4b" || ext == "m4a" || ext == "mp4" -> MimeTypes.AUDIO_MP4
                ext == "flac" -> MimeTypes.AUDIO_FLAC
                ext == "ogg" || ext == "opus" -> MimeTypes.AUDIO_OGG
                else -> MimeTypes.AUDIO_MPEG
            }
            val art = item.mediaMetadata.artworkUri?.toString()?.let(::castUrl)
            return item.buildUpon()
                .setUri(castUrl(remote))
                .setMimeType(mime)
                .setMediaMetadata(item.mediaMetadata.buildUpon().setArtworkUri(art?.let(Uri::parse)).build())
                .build()
        }
    }
}
