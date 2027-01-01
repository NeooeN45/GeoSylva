package com.forestry.counter.presentation.screens.forestry

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import com.forestry.counter.data.packs.*
import com.forestry.counter.domain.calculation.synthesisSurface
import com.forestry.counter.domain.calculation.SynthesisSurface
import com.forestry.counter.domain.usecase.export.TimberAnalysis
import com.forestry.counter.domain.usecase.pack.PackManager
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun FieldContext.weatherNote(): String {
    val date = YearMonth.parse(month).format(DateTimeFormatter.ofPattern("MMMM uuuu", Locale.FRANCE))
    val post = station.name.lowercase(Locale.FRANCE).replaceFirstChar { it.titlecase(Locale.FRANCE) }
    return "Météo-France · $post à ${balanceNumber(stationDistanceM / 1000, 1)} km du centre\n" +
        "$date · ${balanceNumber(station.rainMm, 1)} mm de pluie · ${balanceNumber(station.meanC, 1)} °C en moyenne" +
        " · pic de vent instantané à 10 m de hauteur ${balanceNumber(station.gustKmh, 1)} km/h. Mesures à la station."
}

internal fun Proximity.waterNote() =
    "BD TOPAGE 2025 · extrait local de Lanmary · $label à ${balanceNumber(metres / 1000, 2)} km du contour. " +
        "Cours d’eau cartographié le plus proche. Les fossés ne sont pas recensés ici."

internal fun FieldReferences.LaserSurvey.laserNote(): String {
    val date = LocalDate.parse(flight).format(DateTimeFormatter.ofPattern("dd/MM/uuuu"))
    return "LiDAR HD · vol du $date\nAltitude moyenne du sol ${balanceNumber(terrainM, 1)} m IGN69" +
        " · sol interpolé sur ${percent(coveragePct)} des mailles." +
        (p95M?.let { " Végétation haute (> 1,50 m) · P95 ${balanceNumber(it, 1)} m sur les maxima de $highCells mailles de 1 m². " +
            "Cette statistique ne mesure pas la hauteur des tiges martelées." } ?: "")
}

/** Même tolérance que synthesisSurface. Un contour différent ne redimensionne jamais le relevé. */
internal fun SynthesisSurface.wholeLotRate(contourM2: Double, m3: Double, archived: Boolean): Double? {
    val measured = m2 ?: return null
    if (archived || reason != "ENTIRE_PARCEL" || !m3.isFinite() || m3 < 0 ||
        !measured.isFinite() || measured <= 0 || !contourM2.isFinite() || contourM2 <= 0 ||
        kotlin.math.abs(measured - contourM2) > maxOf(0.01, measured * 1e-6)) return null
    return (m3 * 10000 / measured).takeIf(Double::isFinite)
}

/** Lecture à la demande du fond courant. Le détail reste indépendant du tarif, du tri et des devis. */
@Composable
internal fun SaleFieldContext(a: TimberAnalysis) {
    val parcel = a.source.parcel
    if (parcel.geometrieIgnWkt.isNullOrBlank() && parcel.shape.isNullOrBlank()) return
    val app = LocalContext.current.applicationContext
    val packs = remember(app) { PackManager.getInstance(app) }
    val status by packs.packState.collectAsState()
    if (status.activePacks.none { it.id == "fr-department-24" && it.version == "24.2" }) return
    key(parcel, status.activePacks) {
        val lookup by produceState<ParcelMapInfo?>(null) {
            value = ParcelInfoSource(app).load(parcel, false)
        }
        val info = lookup
        if (info != null) SaleFieldDetails(a, info)
    }
}

@Composable
private fun SaleFieldDetails(a: TimberAnalysis, info: ParcelMapInfo) {
    val parcel = a.source.parcel
    val context = info.context ?: return
    val field = context.field ?: return
    var opened by remember { mutableStateOf(false) }
    val local = info.locality?.municipality
    BalanceRow("Contexte de la parcelle", Icons.Default.Map, "sale_field",
        listOfNotNull(local, "Dordogne · v${context.version}").joinToString(" · "), selected = opened) {
        opened = !opened
    }
    if (opened) {
        val area = info.footprint?.area
        if (area != null && area.isFinite() && area > 0) {
            val ha = area / 10000
            val plot = a.source.plot
            val measured = synthesisSurface(parcel, listOf(plot), a.source.trees, plot.id)
            val rate = measured.wholeLotRate(area, a.volume.totalM3, a.source.snapshot != null)
                ?.let { " · ${balanceNumber(it)} m³/ha pour ce lot" }.orEmpty()
            BalanceNote("Surface du contour · ${balanceNumber(ha, 2)} ha$rate", Modifier.testTag("sale_field_area"))
        }
        context.layers["vegetation"]?.entries?.firstOrNull()?.let { (type, fraction) ->
            BalanceNote("BD Forêt V2 · $type · ${percent(fraction)} du contour. Cartographie historique.")
        }
        context.machines["porteur"]?.get(3)?.let {
            BalanceNote("IGN ACCESSFOR · porteur, classe 0–250 m · ${percent(it)} du contour. Accès à vérifier sur place.")
        }
        field.laser?.let { BalanceNote(it.laserNote(), Modifier.testTag("sale_field_lidar")) }
        field.river?.let { BalanceNote(it.waterNote(), Modifier.testTag("sale_field_water")) }
        BalanceNote(field.weatherNote(), Modifier.testTag("sale_field_weather"))
        BalanceNote("Données de contexte uniquement. Le cubage reste fondé sur le relevé et les tarifs choisis. Les prix proviennent des offres saisies.")
    }
}
