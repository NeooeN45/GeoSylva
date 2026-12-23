package com.forestry.counter.presentation.screens.onboarding

import androidx.annotation.StringRes
import com.forestry.counter.R
import com.forestry.counter.domain.journey.ProfessionJourneyResolver
import com.forestry.counter.domain.journey.ProfessionProfile

internal data class ProfessionOption(
    val profile: ProfessionProfile,
    @StringRes val labelRes: Int,
) {
    val code = requireNotNull(profile.code)

    // Une simple confirmation conserve la déclaration historique, notamment pour la source ONF.
    // Un nouveau choix de secteur ne donne jamais une affiliation à un organisme.
    fun codeForSave(previous: String?): String =
        if (previous != null && ProfessionJourneyResolver.resolve(previous).asSelection() == this) previous else code
}

/** L'ordre des lignes suit la maquette. Dix choix, indépendants des anciens codes conservés. */
internal val PROFESSION_OPTIONS = listOf(
    ProfessionOption(ProfessionProfile.PUBLIC_TECHNICIAN, R.string.profession_technician_public),
    ProfessionOption(ProfessionProfile.PRIVATE_TECHNICIAN, R.string.profession_technician_private),
    ProfessionOption(ProfessionProfile.EXPERT, R.string.profession_expert_forestier),
    ProfessionOption(ProfessionProfile.LOGGING_CONTRACTOR, R.string.profession_exploitant),
    ProfessionOption(ProfessionProfile.WORKSITE_SUPERVISOR, R.string.profession_conducteur_travaux),
    ProfessionOption(ProfessionProfile.TIMBER_TRADE, R.string.profession_commerce_bois),
    ProfessionOption(ProfessionProfile.OWNER, R.string.profession_proprietaire),
    ProfessionOption(ProfessionProfile.STUDENT, R.string.profession_etudiant),
    ProfessionOption(ProfessionProfile.RESEARCHER_TEACHER, R.string.profession_chercheur),
    ProfessionOption(ProfessionProfile.OTHER, R.string.profession_autre),
)

/** Présélection visuelle uniquement. Un ancien choix ambigu reste sans secteur. */
internal fun ProfessionProfile.asSelection(): ProfessionOption? {
    val target = when (this) {
        ProfessionProfile.ONF, ProfessionProfile.DDT -> ProfessionProfile.PUBLIC_TECHNICIAN
        ProfessionProfile.CNPF -> ProfessionProfile.PRIVATE_TECHNICIAN
        else -> this
    }
    return PROFESSION_OPTIONS.firstOrNull { it.profile == target }
}
