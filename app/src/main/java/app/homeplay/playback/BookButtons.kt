package app.homeplay.playback

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player

/**
 * What the car, lock screen, notification and headphone buttons see.
 * For books and podcasts, "previous" and "next" become back 10 seconds and forward 30 seconds,
 * as in dedicated audiobook apps, so a tap on the steering wheel never skips a whole chapter.
 */
class BookButtons(player: Player) : ForwardingPlayer(player) {
    private fun spoken(): Boolean {
        val kind = currentMediaItem?.mediaMetadata?.extras?.getString(Items.KIND)
        return kind == "book" || kind == "podcast"
    }

    private fun jump(ms: Long) {
        val ex = currentMediaItem?.mediaMetadata?.extras
        val offset = ex?.getDouble(Items.OFFSET) ?: 0.0
        val total = ex?.getDouble(Items.TOTAL) ?: 0.0
        val sameBook = (0 until mediaItemCount).all { getMediaItemAt(it).mediaMetadata.extras?.getString(Items.ITEM) == ex?.getString(Items.ITEM) }
        if (ex?.getString(Items.KIND) == "book" && mediaItemCount > 1 && sameBook && total > 0) {
            // A book split into several files: work in whole-book time, then find the right file.
            val target = (offset * 1000 + currentPosition + ms).coerceIn(0.0, total * 1000 - 500) / 1000.0
            var index = 0
            for (i in 0 until mediaItemCount) {
                val off = getMediaItemAt(i).mediaMetadata.extras?.getDouble(Items.OFFSET) ?: 0.0
                if (off <= target) index = i
            }
            val off = getMediaItemAt(index).mediaMetadata.extras?.getDouble(Items.OFFSET) ?: 0.0
            seekTo(index, ((target - off) * 1000).toLong())
            return
        }
        val dur = duration
        val target = (currentPosition + ms).coerceAtLeast(0L)
        seekTo(if (dur > 0) target.coerceAtMost(dur - 500) else target)
    }

    override fun seekToPrevious() = if (spoken()) jump(-BACK_MS) else super.seekToPrevious()
    override fun seekToNext() = if (spoken()) jump(FORWARD_MS) else super.seekToNext()
    override fun seekToPreviousMediaItem() = if (spoken()) jump(-BACK_MS) else super.seekToPreviousMediaItem()
    override fun seekToNextMediaItem() = if (spoken()) jump(FORWARD_MS) else super.seekToNextMediaItem()
    override fun seekBack() = jump(-BACK_MS)
    override fun seekForward() = jump(FORWARD_MS)
    override fun getSeekBackIncrement() = BACK_MS
    override fun getSeekForwardIncrement() = FORWARD_MS

    override fun getAvailableCommands(): Player.Commands {
        val base = super.getAvailableCommands()
        if (!spoken()) return base
        // Always show both buttons for books, even on a single-file book or the last episode.
        return base.buildUpon()
            .addAll(
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD,
            )
            .build()
    }

    override fun isCommandAvailable(command: Int) = getAvailableCommands().contains(command)

    companion object {
        const val BACK_MS = 10_000L
        const val FORWARD_MS = 30_000L
    }
}
