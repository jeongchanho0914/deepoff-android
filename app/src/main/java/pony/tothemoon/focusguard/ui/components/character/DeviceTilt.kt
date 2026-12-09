package pony.tothemoon.focusguard.ui.components.character

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Device tilt for the character's eyes (DESIGN.md §5 Tilt, §8 Tilt eyes).
 *
 * `TYPE_GAME_ROTATION_VECTOR` (fallback `TYPE_ACCELEROMETER` with a low-pass filter) at
 * `SENSOR_DELAY_UI`. The listener is registered only while [enabled], the composable is on screen,
 * the lifecycle is RESUMED and the screen is on: it is removed in `onPause`, on `ACTION_SCREEN_OFF`
 * and when the character leaves the composition, so no sensor runs with the screen off.
 * Returns null while no reading is available (the eyes then look around by themselves).
 */
@Composable
fun rememberDeviceTilt(enabled: Boolean): State<TiltMapper.Look?> {
    val state = remember { mutableStateOf<TiltMapper.Look?>(null) }
    if (LocalInspectionMode.current) return state
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(enabled, context, lifecycleOwner) {
        if (!enabled) {
            state.value = null
            return@DisposableEffect onDispose { }
        }
        val reader = TiltReader(context) { state.value = it }
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        fun update() {
            val resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            val screenOn = power?.isInteractive != false
            if (resumed && screenOn) reader.start() else reader.stop()
        }
        val observer = LifecycleEventObserver { _, _ -> update() }
        val screen = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) = update()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        ContextCompat.registerReceiver(
            context,
            screen,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        update()
        onDispose {
            reader.stop()
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { context.unregisterReceiver(screen) }
            state.value = null
        }
    }
    return state
}

private class TiltReader(context: Context, private val onLook: (TiltMapper.Look) -> Unit) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotation = manager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val accel = if (rotation == null) manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) else null
    private var running = false
    private var lastPitch: Float? = null
    private var lastRoll: Float? = null
    private var look = TiltMapper.Look(0f, 0f)
    private val gravity = FloatArray(3)
    private val matrix = FloatArray(9)
    private val orientation = FloatArray(3)

    fun start() {
        if (running) return
        val sensor = rotation ?: accel ?: return
        running = manager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI) == true
    }

    fun stop() {
        if (!running) return
        manager?.unregisterListener(this)
        running = false
        lastPitch = null
        lastRoll = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        val pitch: Float
        val roll: Float
        if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(matrix, event.values)
            SensorManager.getOrientation(matrix, orientation)
            // Android pitch is negative when the top edge rises; the mockup's beta is positive (upright = 90°).
            pitch = -Math.toDegrees(orientation[1].toDouble()).toFloat()
            roll = Math.toDegrees(orientation[2].toDouble()).toFloat()
        } else {
            for (i in 0..2) gravity[i] += (event.values[i] - gravity[i]) * 0.2f
            val (ax, ay, az) = Triple(gravity[0], gravity[1], gravity[2])
            pitch = Math.toDegrees(atan2(ay.toDouble(), az.toDouble())).toFloat()
            roll = Math.toDegrees(atan2(-ax.toDouble(), sqrt((ay * ay + az * az).toDouble()))).toFloat()
        }
        if (!TiltMapper.shouldApply(lastPitch, lastRoll, pitch, roll)) return
        lastPitch = pitch
        lastRoll = roll
        look = TiltMapper.smooth(look, TiltMapper.map(pitch, roll))
        onLook(look)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
