package app.homeplay.playback

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * The sleep timer. The last 30 seconds fade out gently instead of stopping dead,
 * and shaking the phone while it's running adds 10 more minutes.
 */
object SleepTimer {
    private const val FADE_MS = 30_000L
    private const val SHAKE_ADDS_MS = 10 * 60_000L

    /** Epoch millis when playback pauses, or 0 when off. */
    var endsAt by mutableLongStateOf(0L)
        private set

    /** 1 = full volume, falling to 0 during the fade. */
    var fade = 1f
        private set

    /** Set by the player service. */
    var onFade: () -> Unit = {}
    var onEnd: () -> Unit = {}

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var appContext: Context? = null

    fun init(context: Context) { appContext = context.applicationContext }

    fun start(minutes: Double) {
        job?.cancel()
        setFade(1f)
        if (minutes <= 0) {
            endsAt = 0L
            stopShake()
            return
        }
        endsAt = System.currentTimeMillis() + (minutes * 60_000).toLong()
        startShake()
        run()
    }

    private fun run() {
        job?.cancel()
        job = scope.launch {
            while (true) {
                val left = endsAt - System.currentTimeMillis()
                if (left <= 0) break
                if (left > FADE_MS) {
                    setFade(1f)
                    delay(minOf(left - FADE_MS, 5_000L))
                } else {
                    setFade(left.toFloat() / FADE_MS)
                    delay(200)
                }
            }
            onEnd()
            endsAt = 0L
            setFade(1f)
            stopShake()
        }
    }

    private fun setFade(f: Float) {
        if (f == fade) return
        fade = f.coerceIn(0f, 1f)
        onFade()
    }

    fun extend() {
        if (endsAt == 0L) return
        endsAt = maxOf(endsAt, System.currentTimeMillis()) + SHAKE_ADDS_MS
        setFade(1f)
        run()
        appContext?.let { ctx ->
            runCatching {
                ctx.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    // ---------- Shake to add time

    private var lastShake = 0L
    private val listener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val (x, y, z) = Triple(e.values[0], e.values[1], e.values[2])
            val g = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
            val now = System.currentTimeMillis()
            if (g > 2.6f && now - lastShake > 2_000) {
                lastShake = now
                extend()
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }
    private var shaking = false

    private fun startShake() {
        if (shaking) return
        val sm = appContext?.getSystemService(SensorManager::class.java) ?: return
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        shaking = sm.registerListener(listener, acc, SensorManager.SENSOR_DELAY_UI)
    }

    private fun stopShake() {
        if (!shaking) return
        appContext?.getSystemService(SensorManager::class.java)?.unregisterListener(listener)
        shaking = false
    }
}
