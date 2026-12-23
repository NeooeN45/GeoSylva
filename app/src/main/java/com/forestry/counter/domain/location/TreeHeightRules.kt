package com.forestry.counter.domain.location

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.tan

/** Limites d'acceptation de l'outil, sans garantie de précision sur le terrain. */
internal object TreeHeightRules {
    private const val SECOND = 1_000_000_000L
    const val MIN_STABILITY = 0.82f
    const val GPS_TIMEOUT_MS = 15_000L

    fun decimal(text: String): Double? = text.trim().replace(',', '.')
        .takeIf { it.matches(Regex("""[+-]?(?:[0-9]+(?:\.[0-9]+)?|\.[0-9]+)""")) }
        ?.toDoubleOrNull()?.takeIf { it.isFinite() }

    /** La visée du pied remplace entièrement la hauteur de l'objectif, même pour zéro degré. */
    fun height(distance: Double, top: Double, foot: Double?, phone: Double): Double? {
        if (!distance.isFinite() || distance <= 0.0 || !validAngle(top)) return null
        val tip = distance * tan(Math.toRadians(top))
        val vertical = if (foot == null) {
            if (phone !in 0.3..2.5) return null
            tip + phone
        } else {
            if (!validAngle(foot) || top <= foot) return null
            tip - distance * tan(Math.toRadians(foot))
        }
        // Même domaine que la saisie manuelle. Ne jamais arrondir une visée impossible vers 0,5 m.
        return vertical.takeIf { it in 0.5..80.0 }
    }

    private fun validAngle(deg: Double) = deg.isFinite() && deg > -90.0 && deg < 90.0

    /** Caméra arrière orientée selon -Z. La norme XY rend la visée indépendante du roulis. */
    fun accelerometerAngle(x: Double, y: Double, z: Double): Float? {
        val horizontal = hypot(x, y)
        if (hypot(horizontal, z) !in 8.8..10.8) return null
        return Math.toDegrees(atan2(-z, horizontal)).toFloat()
    }

    fun canCapture(angle: AngleMeasurement?, nowNanos: Long): Boolean =
        angle != null && angle.avgPitchDeg.isFinite() && angle.avgPitchDeg > -90f &&
            angle.avgPitchDeg < 90f && angle.stabilityScore in MIN_STABILITY..1f &&
            angle.elapsedNanos > 0L && nowNanos >= angle.elapsedNanos &&
            nowNanos - angle.elapsedNanos <= SECOND / 2

    // Deux acquisitions distinctes. Une ancienne position ne doit jamais servir de deuxième point.
    fun acceptableFix(start: Long, now: Long, fix: Long, accuracyM: Float): Boolean =
        fix > 0L && fix >= start && now >= fix && now - fix <= 5 * SECOND &&
            accuracyM > 0f && accuracyM <= 15f

    fun distinctFixes(distanceM: Double, accuracy1: Float, accuracy2: Float): Boolean =
        distanceM.isFinite() && accuracy1 > 0f && accuracy1 <= 15f &&
            accuracy2 > 0f && accuracy2 <= 15f && distanceM > accuracy1.toDouble() + accuracy2

    /** Une seule destination sans ambiguïté. La mesure reste disponible en saisie rapide sinon. */
    fun singleDestination(classes: List<Int>, values: Map<Int, String>): Int? =
        classes.singleOrNull()?.takeIf { values[it].isNullOrBlank() }
}

/** Stabilité sur la durée, indépendamment de la fréquence des capteurs du téléphone. */
internal class AngleWindow {
    private val samples = ArrayDeque<Pair<Long, Float>>()

    fun add(time: Long, pitch: Float?): AngleMeasurement? {
        if (pitch == null || !pitch.isFinite() || time <= 0L) {
            samples.clear()
            return null
        }
        val last = samples.lastOrNull()?.first
        if (last != null && (time <= last || time - last > 200_000_000L)) samples.clear()
        while (samples.isNotEmpty() && time - samples.first().first > 500_000_000L) samples.removeFirst()
        samples.addLast(time to pitch)
        val spread = samples.maxOf { it.second } - samples.minOf { it.second }
        val stable = samples.size >= 4 && time - samples.first().first >= 300_000_000L
        val score = if (stable) (1f - spread / 8f).coerceIn(0f,1f) else 0f
        return AngleMeasurement(pitch, (samples.sumOf { it.second.toDouble() } / samples.size).toFloat(), score, time)
    }
}
