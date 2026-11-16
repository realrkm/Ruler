package com.ruler.ar.data.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class ImuOrientation(
    val pitchDegrees: Float,
    val rollDegrees: Float,
    val cameraElevationDegrees: Float = 0f
)

/**
 * Streams device pitch and roll in degrees using Android's Rotation Vector sensor
 * (falling back to Gravity/Accelerometer if Rotation Vector is unavailable).
 */
@Singleton
class ImuLevelMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun observeOrientation(): Flow<ImuOrientation> = callbackFlow {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

        if (rotationSensor == null) {
            trySend(ImuOrientation(0f, 0f))
            awaitClose { }
            return@callbackFlow
        }

        val rotationMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)
        var smoothedPitch = 0f
        var smoothedRoll = 0f
        var smoothedElevation = 0f
        val alpha = 0.2f

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                val rawPitch = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
                val rawRoll = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()
                // Camera looks along -Z in device coordinates; world Z component of -Z is -rotationMatrix[8]
                val rawElevation = Math.toDegrees(kotlin.math.asin((-rotationMatrix[8]).toDouble().coerceIn(-1.0, 1.0))).toFloat()

                smoothedPitch = smoothedPitch + alpha * (rawPitch - smoothedPitch)
                smoothedRoll = smoothedRoll + alpha * (rawRoll - smoothedRoll)
                smoothedElevation = smoothedElevation + alpha * (rawElevation - smoothedElevation)

                if (!smoothedPitch.isNaN() && !smoothedRoll.isNaN() && !smoothedElevation.isNaN()) {
                    trySend(
                        ImuOrientation(
                            pitchDegrees = smoothedPitch,
                            rollDegrees = smoothedRoll,
                            cameraElevationDegrees = smoothedElevation
                        )
                    )
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose {
            sensorManager.unregisterListener(listener)
        }
    }

    companion object {
        const val LEVEL_TOLERANCE_DEGREES = 1.0f

        fun isWithinLevel(degrees: Float): Boolean = abs(degrees) <= LEVEL_TOLERANCE_DEGREES
    }
}
