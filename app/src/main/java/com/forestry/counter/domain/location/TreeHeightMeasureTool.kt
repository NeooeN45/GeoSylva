package com.forestry.counter.domain.location

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.*

enum class SensorCapability {
    NONE,    // Pas d'accéléromètre → saisie manuelle uniquement
    BASIC,   // Accéléromètre
    MEDIUM,  // Accéléromètre avec gyroscope présent, sans fusion dans ce mode
    HIGH     // Vecteur de rotation fourni par Android
}

data class AngleMeasurement(
    val pitchDeg: Float,
    val avgPitchDeg: Float,      // Moyenne lissée des dernières lectures stables
    val stabilityScore: Float,
    val elapsedNanos: Long
)

data class TreeHeightResult(
    val heightM: Double,
    val capability: SensorCapability
)

object TreeHeightMeasureTool {

    /** Détecte le meilleur capteur disponible sur l'appareil. */
    fun detectCapability(context: Context): SensorCapability {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        return when {
            sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null -> SensorCapability.HIGH
            sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null &&
                sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null -> SensorCapability.MEDIUM
            sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null -> SensorCapability.BASIC
            else -> SensorCapability.NONE
        }
    }

    /** Axe optique de la caméra arrière, positif vers le haut. Un mouvement invalide la fenêtre. */
    fun pitchFlow(context: Context, capability: SensorCapability): Flow<AngleMeasurement?> =
        callbackFlow {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            val type = when (capability) {
                SensorCapability.HIGH -> Sensor.TYPE_ROTATION_VECTOR
                SensorCapability.BASIC, SensorCapability.MEDIUM -> Sensor.TYPE_ACCELEROMETER
                SensorCapability.NONE -> { close(); return@callbackFlow }
            }
            val sensor = sm.getDefaultSensor(type) ?: run { close(); return@callbackFlow }
            val matrix = FloatArray(9)
            val samples = AngleWindow()
            val listener = object : SensorEventListener {
                override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit

                override fun onSensorChanged(event: SensorEvent) {
                    val v = event.values
                    val pitch = if (type == Sensor.TYPE_ROTATION_VECTOR) {
                        SensorManager.getRotationMatrixFromVector(matrix, v)
                        Math.toDegrees(asin((-matrix[8]).toDouble().coerceIn(-1.0, 1.0))).toFloat()
                    } else {
                        TreeHeightRules.accelerometerAngle(v[0].toDouble(), v[1].toDouble(), v[2].toDouble())
                    }
                    trySend(samples.add(event.timestamp, pitch))
                }
            }
            if (!sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)) close()
            awaitClose { sm.unregisterListener(listener) }
        }

    /**
     * Flow d'altitude barométrique en temps réel (m).
     * Utilise TYPE_PRESSURE + SensorManager.getAltitude().
     * Retourne null si le capteur n'est pas disponible.
     */
    fun barometerAltitudeFlow(context: Context): Flow<Float>? {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_PRESSURE) ?: return null
        val buffer = ArrayDeque<Float>(5)
        return callbackFlow {
            val listener = object : SensorEventListener {
                override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}
                override fun onSensorChanged(event: SensorEvent) {
                    val hPa = event.values[0]
                    val alt = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, hPa)
                    buffer.addLast(alt)
                    if (buffer.size > 5) buffer.removeFirst()
                    trySend(buffer.average().toFloat())
                }
            }
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            awaitClose { sm.unregisterListener(listener) }
        }
    }

    /**
     * Méthode des tangentes pour un arbre dont la cime est à la verticale du pied.
     * Une base absente signifie une visée unique sur terrain plat. Zéro est un angle mesuré.
     * Référence American Forests, Tree-Measuring Guidelines, p. 33–34.
     */
    fun calculateHeight(
        distanceM: Double,
        angleTopDeg: Double,
        angleBaseDeg: Double? = null,
        phoneHeightM: Double = 1.5,
        capability: SensorCapability = SensorCapability.BASIC
    ): TreeHeightResult? =
        TreeHeightRules.height(distanceM, angleTopDeg, angleBaseDeg, phoneHeightM)
            ?.let { TreeHeightResult(it, capability) }
}
