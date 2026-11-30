package com.trycorder.lcars.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.trycorder.lcars.model.OrientationData
import com.trycorder.lcars.model.SensorReadings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.sqrt

/**
 * Hardware Android SensorManager repository streaming real device telemetry
 * (Temperature, Pressure, Light, Magnetic Field, Gravity, and 3-axis Orientation).
 */
class DeviceSensorRepository(context: Context) {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    fun observeSensors(): Flow<SensorReadings> = callbackFlow {
        val manager = sensorManager
        if (manager == null) {
            trySend(SensorReadings())
            awaitClose {}
            return@callbackFlow
        }

        val tempSensor = manager.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE)
        val pressureSensor = manager.getDefaultSensor(Sensor.TYPE_PRESSURE)
        val lightSensor = manager.getDefaultSensor(Sensor.TYPE_LIGHT)
        val magneticSensor = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val gravitySensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val accelSensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val rotationSensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

        var current = SensorReadings(
            tempLive = tempSensor != null,
            pressureLive = pressureSensor != null,
            lightLive = lightSensor != null,
            magneticLive = magneticSensor != null,
            gravityLive = gravitySensor != null || accelSensor != null,
            orientationLive = rotationSensor != null || (accelSensor != null && magneticSensor != null)
        )
        trySend(current)

        val accelValues = FloatArray(3)
        val magnetValues = FloatArray(3)
        var hasAccel = false
        var hasMagnet = false
        val rotationMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_AMBIENT_TEMPERATURE -> {
                        current = current.copy(temperature = event.values[0], tempLive = true)
                    }
                    Sensor.TYPE_PRESSURE -> {
                        // Android reports hPa; divide by 10 to match kPa in Trycorder
                        current = current.copy(pressure = event.values[0] / 10f, pressureLive = true)
                    }
                    Sensor.TYPE_LIGHT -> {
                        current = current.copy(light = event.values[0], lightLive = true)
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, magnetValues, 0, 3)
                        hasMagnet = true
                        val magnitude = sqrt(
                            event.values[0] * event.values[0] +
                                event.values[1] * event.values[1] +
                                event.values[2] * event.values[2]
                        )
                        current = current.copy(magnetic = magnitude, magneticLive = true)
                        if (rotationSensor == null && hasAccel) {
                            if (SensorManager.getRotationMatrix(rotationMatrix, null, accelValues, magnetValues)) {
                                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                                current = current.copy(
                                    orientation = orientationFromRadians(orientationAngles),
                                    orientationLive = true
                                )
                            }
                        }
                    }
                    Sensor.TYPE_GRAVITY -> {
                        val mag = sqrt(
                            event.values[0] * event.values[0] +
                                event.values[1] * event.values[1] +
                                event.values[2] * event.values[2]
                        )
                        current = current.copy(gravity = mag, gravityLive = true)
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, accelValues, 0, 3)
                        hasAccel = true
                        if (gravitySensor == null) {
                            val mag = sqrt(
                                event.values[0] * event.values[0] +
                                    event.values[1] * event.values[1] +
                                    event.values[2] * event.values[2]
                            )
                            current = current.copy(gravity = mag, gravityLive = true)
                        }
                        if (rotationSensor == null && hasMagnet) {
                            if (SensorManager.getRotationMatrix(rotationMatrix, null, accelValues, magnetValues)) {
                                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                                current = current.copy(
                                    orientation = orientationFromRadians(orientationAngles),
                                    orientationLive = true
                                )
                            }
                        }
                    }
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        SensorManager.getOrientation(rotationMatrix, orientationAngles)
                        current = current.copy(
                            orientation = orientationFromRadians(orientationAngles),
                            orientationLive = true
                        )
                    }
                }
                trySend(current)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val sensorsToRegister = listOfNotNull(
            tempSensor,
            pressureSensor,
            lightSensor,
            magneticSensor,
            gravitySensor,
            accelSensor,
            rotationSensor
        )
        sensorsToRegister.forEach { sensor ->
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }

        awaitClose {
            manager.unregisterListener(listener)
        }
    }

    private fun orientationFromRadians(angles: FloatArray): OrientationData {
        val alpha = ((Math.toDegrees(angles[0].toDouble()) + 360.0) % 360.0).toFloat()
        val beta = Math.toDegrees(angles[1].toDouble()).toFloat()
        val gamma = Math.toDegrees(angles[2].toDouble()).toFloat()
        return OrientationData(alpha = alpha, beta = beta, gamma = gamma)
    }
}
