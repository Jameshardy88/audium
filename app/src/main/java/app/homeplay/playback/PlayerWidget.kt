package app.homeplay.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.KeyEvent
import android.view.View
import android.widget.RemoteViews
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaButtonReceiver
import androidx.palette.graphics.Palette
import app.homeplay.MainActivity
import app.homeplay.R
import app.homeplay.data.Abs
import app.homeplay.data.AppScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/**
 * The home screen widget: what's on, with play, back and forward. It remembers the last thing
 * played, so it still works after Android has closed Audium.
 */
class PlayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle?) = refresh(context)

    /** What the widget shows. */
    data class State(val title: String, val sub: String, val art: String?, val playing: Boolean, val progress: Int, val spoken: Boolean, val radio: Boolean, val color: Int = INK)

    companion object {
        const val INK = 0xFF1C1D22.toInt()
        // Android hands the widget a plain context, which doesn't know who is using Audium; the app's own one does.
        private fun stateFile(c: Context) = File(c.applicationContext.filesDir, "widget.json")
        private fun coverFile(c: Context) = File(c.applicationContext.filesDir, "widget-cover.png")

        private var shown: State? = null
        private var artJob: Job? = null

        private fun ids(c: Context): IntArray =
            runCatching { AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, PlayerWidget::class.java)) }.getOrNull() ?: IntArray(0)

        fun load(c: Context): State? = shown ?: runCatching {
            val o = JSONObject(stateFile(c).readText())
            // Read back from the phone means the player isn't running, so nothing is playing.
            State(o.getString("title"), o.optString("sub"), o.optString("art").ifEmpty { null }, false, o.optInt("progress"), o.optBoolean("spoken"), o.optBoolean("radio"), o.optInt("color", INK))
        }.getOrNull()?.also { shown = it }

        /** Called by the player whenever something the widget shows may have changed. */
        fun update(c: Context, p: Player, playing: Boolean = p.playWhenReady) {
            val item = p.currentMediaItem ?: return
            val md = item.mediaMetadata
            val ex = md.extras
            val kind = ex?.getString(Items.KIND) ?: "music"
            val spoken = kind == "book" || kind == "podcast"
            val total = if (spoken) ex?.getDouble(Items.TOTAL) ?: 0.0 else (p.duration.takeIf { it != C.TIME_UNSET } ?: 0L) / 1000.0
            val at = p.currentPosition / 1000.0 + if (spoken) ex?.getDouble(Items.OFFSET) ?: 0.0 else 0.0
            val chapter = if (kind == "book") ex?.getString(Items.ITEM)?.let { Abs.details[it]?.chapters }?.let { cs ->
                cs.indexOfLast { it.start <= at + 0.01 }.takeIf { it >= 0 }?.let { cs[it].title.ifEmpty { "Chapter ${it + 1}" } }
            } else null
            val live = if (kind == "radio") p.mediaMetadata.title?.toString()?.trim().orEmpty() else ""
            val station = ex?.getString(Items.STATION).orEmpty()
            val next = State(
                title = if (kind == "radio") live.ifEmpty { station } else md.title?.toString().orEmpty(),
                sub = if (kind == "radio") (if (live.isEmpty()) "Live radio" else station) else chapter ?: md.artist?.toString().orEmpty(),
                art = md.artworkUri?.toString(),
                playing = playing,
                progress = if (total > 0 && kind != "radio") (at / total * 1000).toInt().coerceIn(0, 1000) else 0,
                spoken = spoken, radio = kind == "radio",
                color = load(c)?.let { if (it.art == md.artworkUri?.toString()) it.color else INK } ?: INK,
            )
            val before = shown
            if (next == before) return
            shown = next
            val newArt = before?.art != next.art || !coverFile(c).exists()
            AppScope.launch(Dispatchers.IO) { save(c, next) }
            if (newArt) {
                coverFile(c).delete()
                loadArt(c, next.art)
            }
            refresh(c)
        }

        @Synchronized private fun save(c: Context, s: State) {
            runCatching {
                stateFile(c).writeText(
                    JSONObject().put("title", s.title).put("sub", s.sub).put("art", s.art ?: "").put("progress", s.progress)
                        .put("spoken", s.spoken).put("radio", s.radio).put("color", s.color).toString()
                )
            }
        }

        private fun loadArt(c: Context, art: String?) {
            artJob?.cancel()
            if (art == null) return
            artJob = AppScope.launch(Dispatchers.IO) {
                val req = coil.request.ImageRequest.Builder(c).data(art).size(300).allowHardware(false).build()
                val bmp = (coil.Coil.imageLoader(c).execute(req).drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return@launch
                val cover = rounded(bmp, 216)
                val color = tint(bmp)
                launch(Dispatchers.Main) {
                    if (shown?.art != art) return@launch
                    runCatching { coverFile(c).outputStream().use { cover.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                    shown = shown?.copy(color = color)?.also { s -> AppScope.launch(Dispatchers.IO) { save(c, s) } }
                    refresh(c)
                }
            }
        }

        /** A dark shade of the cover's own colour, so white text always reads clearly. */
        internal fun tint(bmp: Bitmap): Int {
            val p = Palette.from(bmp).generate()
            val s = p.vibrantSwatch ?: p.darkVibrantSwatch ?: p.mutedSwatch ?: p.dominantSwatch ?: return INK
            val hsv = FloatArray(3)
            Color.colorToHSV(s.rgb, hsv)
            hsv[2] = hsv[2].coerceAtMost(0.42f)
            hsv[1] = hsv[1].coerceAtMost(0.75f)
            return Color.HSVToColor(hsv)
        }

        internal fun rounded(src: Bitmap, size: Int): Bitmap {
            val side = minOf(src.width, src.height)
            val square = Bitmap.createScaledBitmap(Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side), size, size, true)
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            val r = size * 0.24f
            Canvas(out).drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), r, r, paint)
            return out
        }

        fun refresh(c: Context) {
            val ids = ids(c)
            if (ids.isEmpty()) return
            val m = AppWidgetManager.getInstance(c)
            val s = load(c)
            val cover = coverFile(c).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
            for (id in ids) {
                val views = if (Build.VERSION.SDK_INT >= 31) RemoteViews(
                    mapOf(
                        SizeF(110f, 110f) to views(c, R.layout.widget_small, s, cover),
                        SizeF(230f, 50f) to views(c, R.layout.widget_wide, s, cover),
                        SizeF(230f, 150f) to views(c, R.layout.widget_big, s, cover),
                    )
                ) else {
                    val o = m.getAppWidgetOptions(id)
                    val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                    val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 60)
                    views(c, if (w < 230 && h >= 110) R.layout.widget_small else if (h >= 150) R.layout.widget_big else R.layout.widget_wide, s, cover)
                }
                runCatching { m.updateAppWidget(id, views) }
            }
        }

        internal fun views(c: Context, layout: Int, s: State?, cover: Bitmap?): RemoteViews = RemoteViews(c.packageName, layout).apply {
            setTextViewText(R.id.w_title, s?.title ?: "Audium")
            setTextViewText(R.id.w_sub, s?.sub ?: "Play something to see it here")
            setInt(R.id.w_bg, "setColorFilter", s?.color ?: INK)
            if (cover != null && s != null) setImageViewBitmap(R.id.w_cover, cover) else setImageViewResource(R.id.w_cover, R.mipmap.ic_launcher)
            setImageViewResource(R.id.w_play, if (s?.playing == true) R.drawable.w_pause else R.drawable.w_play)
            setContentDescription(R.id.w_play, if (s?.playing == true) "Pause" else "Play")
            setProgressBar(R.id.w_progress, 1000, s?.progress ?: 0, false)
            setViewVisibility(R.id.w_progress, if (s == null || s.radio) View.GONE else View.VISIBLE)
            val open = PendingIntent.getActivity(
                c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            setOnClickPendingIntent(R.id.w_root, open)
            setOnClickPendingIntent(R.id.w_play, if (s == null) open else press(c, WidgetButtons.PLAY))
            if (layout != R.layout.widget_small) {
                val spoken = s?.spoken == true
                setImageViewResource(R.id.w_back, if (spoken) R.drawable.w_back else R.drawable.w_prev)
                setImageViewResource(R.id.w_forward, if (spoken) R.drawable.w_forward else R.drawable.w_next)
                setContentDescription(R.id.w_back, if (spoken) "Back 10 seconds" else "Previous song")
                setContentDescription(R.id.w_forward, if (spoken) "Forward 30 seconds" else "Next song")
                val skips = if (s == null || s.radio) View.GONE else View.VISIBLE
                setViewVisibility(R.id.w_back, skips)
                setViewVisibility(R.id.w_forward, skips)
                setOnClickPendingIntent(R.id.w_back, press(c, WidgetButtons.BACK))
                setOnClickPendingIntent(R.id.w_forward, press(c, WidgetButtons.FORWARD))
            }
        }

        private fun press(c: Context, action: String) = PendingIntent.getBroadcast(
            c, action.hashCode(), Intent(c, WidgetButtons::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

/** Taps on the widget's buttons. */
class WidgetButtons : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val p = live?.invoke()
        if (p != null && p.mediaItemCount > 0) {
            when (intent.action) {
                PLAY -> if (p.playWhenReady) p.pause() else { if (p.playbackState == Player.STATE_IDLE) p.prepare(); p.play() }
                BACK -> p.seekToPrevious()
                FORWARD -> p.seekToNext()
            }
            return
        }
        // Audium has been closed: start it the same way the car does, from where you left off.
        if (intent.action == PLAY) {
            val key = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY)
            context.sendBroadcast(
                Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(ComponentName(context, MediaButtonReceiver::class.java)).putExtra(Intent.EXTRA_KEY_EVENT, key)
            )
        }
    }

    companion object {
        const val PLAY = "app.homeplay.widget.PLAY"
        const val BACK = "app.homeplay.widget.BACK"
        const val FORWARD = "app.homeplay.widget.FORWARD"

        /** The running player (with the book-style skip buttons), or null when Audium is closed. */
        var live: (() -> Player?)? = null
    }
}
