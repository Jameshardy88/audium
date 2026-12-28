package app.homeplay.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

/** Builds the player's queue entries. Extras carry what progress sync needs. */
object Items {
    const val KIND = "kind"          // "music", "book" or "podcast"
    const val ITEM = "itemId"
    const val EPISODE = "episodeId"
    const val OFFSET = "startOffset" // seconds into the whole book where this file starts
    const val TOTAL = "total"        // length of the whole book or episode, seconds
    const val SONG = "songId"
    const val STARRED = "starred"
    const val DURATION = "duration"  // song length, seconds
    const val HLS = "hls"            // radio stream in HLS format
    const val STATION = "station"
    const val GENRE = "genre"
    const val TRACK_GAIN = "trackGain"
    const val ALBUM_GAIN = "albumGain"
    const val SONG_RADIO = "songRadio" // part of a "radio from a song" queue, which tops itself up

    fun build(
        mediaId: String,
        uri: Uri,
        title: String?,
        artist: String,
        album: String?,
        artwork: String?,
        extras: Bundle,
    ): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artwork?.let(Uri::parse))
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(uri)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
            .setMediaMetadata(metadata)
            .build()
    }
}
