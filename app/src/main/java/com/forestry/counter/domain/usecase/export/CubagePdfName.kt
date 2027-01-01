package com.forestry.counter.domain.usecase.export

import com.forestry.counter.domain.calculation.ExtraMethod
import com.forestry.counter.domain.model.SurveyPurpose

/** Nom proposé au sélecteur. Aucun libellé de parcelle, nom de personne ou identifiant de compte. */
internal fun cubagePdfName(
    purpose: SurveyPurpose?,
    revision: Int,
    fingerprint: String,
    method: ExtraMethod? = null,
): String {
    val survey = when (purpose) {
        SurveyPurpose.INVENTORY -> "inventaire"
        SurveyPurpose.MARKING -> "martelage"
        SurveyPurpose.COMBINED, null -> "releve"
    }
    val tariff = method?.name?.lowercase() ?: "estimatif"
    // Même préfixe que dans le pied du PDF. Il sert à reconnaître le lot, jamais à l'authentifier.
    val reference = if (fingerprint.length == 64 && fingerprint.all { it in '0'..'9' || it in 'a'..'f' }) {
        "-${fingerprint.take(12)}"
    } else ""
    return "GeoSylva-cubage-$tariff-$survey-r$revision$reference.pdf"
}
