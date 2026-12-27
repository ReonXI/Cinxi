package com.sosauce.cinnamon.features.incall

import android.content.Context
import android.hardware.*
import android.telecom.TelecomManager

/** Active only while ringing. Require a deliberate turn, never silence a phone already face down. */
internal class FlipSilencer(private val context: Context) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private var armed = false
    private var since = 0L
    private var listening = false
    fun start() {
        stop()
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        listening = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }
    fun stop() {
        if (listening) manager?.unregisterListener(this)
        listening = false
        armed = false
        since = 0L
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    override fun onSensorChanged(event: SensorEvent) {
        if (!listening) return
        val z = event.values[2]
        if (z > 5f) armed = true
        if (!armed || z > -7.5f) { since = 0L; return }
        if (since == 0L) since = event.timestamp
        if (event.timestamp - since < 350_000_000L) return
        stop()
        try { context.getSystemService(TelecomManager::class.java)?.silenceRinger() }
        catch (_: SecurityException) { /* Phone role lost */ }
    }
}
