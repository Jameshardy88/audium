package app.homeplay.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.homeplay.data.Prefs

/** The equaliser and bass boost, applied to everything Audium plays. Settings are kept. */
object AudioFx {
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null

    data class Band(val hz: Int, val level: Int)

    var available by mutableStateOf(false)
        private set
    var bands by mutableStateOf<List<Band>>(emptyList())
        private set
    var range by mutableStateOf(-1500..1500)
        private set
    var presets by mutableStateOf<List<String>>(emptyList())
        private set
    var enabled by mutableStateOf(Prefs.eqOn)
        private set
    var preset by mutableIntStateOf(Prefs.eqPreset)
        private set
    var bassStrength by mutableIntStateOf(Prefs.bassBoost)
        private set
    var bassAvailable by mutableStateOf(false)
        private set

    private var session = 0
    private var loud: android.media.audiofx.LoudnessEnhancer? = null

    /** Voice boost for books and podcasts: lifts quiet speech (about +8 dB, without clipping loud parts). */
    fun voiceBoost(on: Boolean) {
        if (session == 0) return
        runCatching {
            if (on && loud == null) loud = android.media.audiofx.LoudnessEnhancer(session).apply { setTargetGain(800) }
            loud?.enabled = on
        }
    }

    fun attach(audioSessionId: Int) {
        release()
        session = audioSessionId
        try {
            val e = Equalizer(0, audioSessionId)
            eq = e
            val r = e.bandLevelRange
            range = r[0].toInt()..r[1].toInt()
            presets = (0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) }
            val saved = Prefs.eqLevels
            if (preset >= 0 && preset < presets.size) {
                e.usePreset(preset.toShort())
            } else if (saved.size == e.numberOfBands.toInt()) {
                saved.forEachIndexed { i, lvl -> e.setBandLevel(i.toShort(), lvl.coerceIn(range).toShort()) }
            }
            e.enabled = enabled
            readBands()
            available = true
        } catch (_: Throwable) {
            available = false
        }
        try {
            bass = BassBoost(0, audioSessionId).also {
                bassAvailable = it.strengthSupported
                if (it.strengthSupported) it.setStrength(bassStrength.toShort())
                it.enabled = enabled && bassStrength > 0
            }
        } catch (_: Throwable) {
            bassAvailable = false
        }
    }

    private fun readBands() {
        val e = eq ?: return
        bands = (0 until e.numberOfBands).map { i ->
            Band(e.getCenterFreq(i.toShort()) / 1000, e.getBandLevel(i.toShort()).toInt())
        }
    }

    fun turnOn(on: Boolean) {
        enabled = on
        Prefs.eqOn = on
        runCatching { eq?.enabled = on }
        runCatching { bass?.enabled = on && bassStrength > 0 }
    }

    fun setBand(index: Int, level: Int) {
        val e = eq ?: return
        runCatching { e.setBandLevel(index.toShort(), level.coerceIn(range).toShort()) }
        preset = -1
        Prefs.eqPreset = -1
        readBands()
        Prefs.eqLevels = bands.map { it.level }
    }

    fun usePreset(index: Int) {
        val e = eq ?: return
        runCatching { e.usePreset(index.toShort()) }
        preset = index
        Prefs.eqPreset = index
        readBands()
        Prefs.eqLevels = bands.map { it.level }
    }

    fun flat() {
        bands.indices.forEach { runCatching { eq?.setBandLevel(it.toShort(), 0) } }
        preset = -1
        Prefs.eqPreset = -1
        readBands()
        Prefs.eqLevels = bands.map { it.level }
    }

    fun setBass(strength: Int) {
        bassStrength = strength.coerceIn(0, 1000)
        Prefs.bassBoost = bassStrength
        runCatching {
            bass?.setStrength(bassStrength.toShort())
            bass?.enabled = enabled && bassStrength > 0
        }
    }

    fun release() {
        runCatching { eq?.release() }
        runCatching { bass?.release() }
        runCatching { loud?.release() }
        loud = null
        eq = null
        bass = null
    }
}
