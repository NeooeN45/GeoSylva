package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.calculation.CubageMeasure.*

/** La grandeur et l'unité restent attachées au résultat, même lorsque les deux sont en m³. */
internal enum class CubageQuantity(val title: String, val unit: String = "m³") {
    ALGAN("Volume Algan, houppier compris"),
    LOCAL("Volume de la table d’aménagement"),
    CLASS("Volume par classe de tour"),
    STEM7("Bois fort à la découpe de 7 cm"),
    CUT("Bois à la découpe choisie"), RATE("Décroissance du tour", "cm/m"),
    AERIAL("Volume aérien, branches comprises"),
    WHOLE("Tige entière sur écorce"),
    STAND("Volume du peuplement", "m³/ha"),
    LOG("Volume géométrique de la grume"),
    STACK("Enveloppe de la pile", "m³ apparents"),
}

internal enum class CubageMeasure(val label: String, val text: Boolean = false) {
    D("Diamètre à 1,30 m (cm)"), C("Circonférence à 1,30 m (cm)"),
    N("Numéro de tarif"), N_BROAD("Tarif des feuillus"), N_CONIFER("Tarif des résineux"),
    FAMILY("Famille observée"), ZONE("Domaine d’application"),
    HO("Hauteur dominante (m)"), H("Hauteur totale (m)"), CUT("Hauteur de découpe (m)"),
    F("Coefficient de forme"), LENGTH("Longueur (m)"), LOSS("Décroissance du tour (cm/m)"),
    C_MID("Tour à mi-longueur (cm)"),
    ROW("Essence ou groupe de référence"), G("Surface terrière (m²/ha)"), HM("Hauteur moyenne (m)"),
    PB("Petits bois · 20–25 cm (m²/ha)"), BM("Bois moyens · 30–45 cm (m²/ha)"),
    GB("Gros bois · 50–65 cm (m²/ha)"), TGB("Très gros bois · 70 cm et plus (m²/ha)"),
    SERIES("Série du guide"), BARK("Convention d’écorce"),
    SECTION("Type des mesures de section"), START("Base (cm)"), MID("Mi-longueur (cm)"), END("Fin bout (cm)"),
    WIDTH("Largeur (m)"), MEAN("Hauteur moyenne de pile (m)"),
    PROTOCOL("Référence du protocole", true), REF("Publication ou ajustement", true),
    TREE_SPECIES("Essence observée", true), AREA("Territoire observé", true),
    SPECIES("Essence du modèle", true), REGION("Territoire du modèle", true),
    D_MIN("Diamètre minimal (cm)"), D_MAX("Diamètre maximal (cm)"),
    H_MIN("Hauteur minimale (m)"), H_MAX("Hauteur maximale (m)"),
    A("Multiplicateur a"), B("Exposant b du diamètre"), E("Exposant c de la hauteur"),
}

internal enum class CubageSection(val title: String) {
    STANDING("Arbres sur pied"), HEIGHT("Hauteurs et découpe"), CANOPY("Arbre entier"),
    STANDS("Peuplement à l’hectare"), HARVEST("Bois abattus"), CHECKS("Cas de référence"),
}

internal enum class ExtraMethod(
    val section: CubageSection, val title: String, val quantity: CubageQuantity,
    val source: String, val guide: String, vararg val fields: CubageMeasure,
) {
    ALGAN(CubageSection.STANDING, "Algan · table commune", CubageQuantity.ALGAN,
        "Massenet 2010 et Gaudin 1996", "Classes de 20 à 100 cm par pas de 5 cm. Les dix cases en désaccord sont exclues.", N, D),
    LOBSANN(CubageSection.STANDING, "Algan · Lobsann n° 12", CubageQuantity.LOCAL,
        "ONF · Lobsann 2009–2028, p. 80", "Table locale des feuillus de 15 à 130 cm, par pas de 5 cm.", ZONE, D),
    REICHSHOFFEN(CubageSection.STANDING, "Algan · Reichshoffen", CubageQuantity.LOCAL,
        "ONF · Reichshoffen 2006–2025, p. 85 et 187",
        "Édition historique. Feuillus n° 13 et résineux n° 11. Classes de 15 à 120 cm par pas de 5 cm.", ZONE, FAMILY, D),
    C_RAPID(CubageSection.STANDING, "Schaeffer rapide · tour", CubageQuantity.CLASS,
        "Massenet 2010, tableau 4", "Tour mesuré de 50 à 300 cm par pas de 10 cm. Aucune conversion depuis une classe de diamètre.", N, C),
    C_SLOW(CubageSection.STANDING, "Schaeffer lent · tour", CubageQuantity.CLASS,
        "Massenet 2010, tableau 6", "Tour mesuré de 50 à 300 cm par pas de 10 cm. Aucune conversion depuis une classe de diamètre.", N, C),
    DOUGLAS_HO(CubageSection.HEIGHT, "Douglas · futaie régulière", CubageQuantity.STEM7,
        "AFOCEL–ONF, p. 145–151", "Douglas en France. Diamètre de 20 à 75 cm et hauteur dominante représentative du peuplement.", ZONE, D, HO),
    DOUGLAS_HT(CubageSection.HEIGHT, "Douglas · par arbre", CubageQuantity.STEM7,
        "AFOCEL–ONF, p. 145–151", "Douglas en France. Diamètre de 20 à 75 cm et hauteur totale de chaque arbre, y compris pour un Douglas isolé en mélange.", ZONE, D, H),
    FORM(CubageSection.HEIGHT, "Coefficient de forme", CubageQuantity.CUT,
        "CNPF Bourgogne-Franche-Comté · f × g × H",
        "Utilisez le facteur de la découpe et de l’écorce choisies, supérieur à 0 et au plus égal à 1.", BARK, D, CUT, F),
    CALIBRATION(CubageSection.HEIGHT, "Mesurer la décroissance", CubageQuantity.RATE,
        "CNPF · fiche 26", "Tour à 1,30 m pris à 1 m au-dessus de la section d’abattage. Longueur depuis cette section, supérieure à 2 m.", C, C_MID, LENGTH),
    TAPER(CubageSection.HEIGHT, "Décroissance du tour", CubageQuantity.CUT,
        "CNPF · fiche 26", "Tour à 1,30 m pris à 1 m au-dessus de la section d’abattage. Longueur depuis cette section, au moins 2 m.", C, LENGTH, LOSS),
    EMERGE(CubageSection.CANOPY, "EMERGE · complet", CubageQuantity.AERIAL,
        "Annexe 13 du Label bas-carbone 2025, équation 30",
        "Tour sur écorce et hauteur totale. Les lignes insuffisantes sont exclues. Domaine individuel à vérifier.", ROW, C, H),
    EMERGE_ONF(CubageSection.CANOPY, "EMERGE · simplifié ONF", CubageQuantity.AERIAL,
        "ONF · Rendez-vous techniques 44, 2014, p. 28",
        "Tour sur écorce et hauteur totale. Facteur de la ligne choisie avec correction de hauteur. Domaine individuel à vérifier.", ROW, C, H),
    EMERGE_31(CubageSection.CANOPY, "Label bas-carbone · équation 31", CubageQuantity.AERIAL,
        "Annexe 13 du 14 février 2025, équation 31",
        "Contrôle de la formule imprimée, sans correction de hauteur. Tour sur écorce et hauteur totale. Aucun calcul de crédits.", C, H),
    SCHUMACHER(CubageSection.CANOPY, "Schumacher-Hall · ajustement local", CubageQuantity.WHOLE,
        "a × Dᵇ × Hᶜ · paramètres de l’opérateur",
        "Tige sur écorce. Utilisez un ajustement documenté en cm, m et m³ avec un multiplicateur et des exposants positifs. Les noms et les territoires doivent correspondre.",
        TREE_SPECIES, AREA, D, H, REF, SPECIES, REGION, D_MIN, D_MAX, H_MIN, H_MAX, A, B, E),
    ALSACE_HEIGHT(CubageSection.STANDS, "Essence et hauteur moyenne", CubageQuantity.STAND,
        "CNPF Grand Est · collines alsaciennes, p. 47",
        "Uniquement dans le domaine du guide. Hauteur de 10 à 40 m par pas de 5 m. Les cases extrapolées sont exclues.", ZONE, ROW, G, HM),
    ALSACE_GROUP(CubageSection.STANDS, "Catégories de grosseur", CubageQuantity.STAND,
        "CNPF Grand Est · collines alsaciennes, p. 47",
        "Entrez les quatre surfaces terrières en m²/ha, hors perches. Saisissez 0 si une catégorie est absente.", ZONE, SERIES, N, PB, BM, GB, TGB),
    HUBER(CubageSection.HARVEST, "Huber", CubageQuantity.LOG, "FAO · tableau 6.6 · Huber",
        "Mesurez la section à mi-longueur. Conservez la même convention d’écorce.", BARK, SECTION, LENGTH, MID),
    SMALIAN(CubageSection.HARVEST, "Smalian", CubageQuantity.LOG, "FAO · tableau 6.6 · Smalian",
        "Mesurez les deux extrémités, dans la même unité et avec la même convention d’écorce.", BARK, SECTION, LENGTH, START, END),
    NEWTON(CubageSection.HARVEST, "Newton", CubageQuantity.LOG, "FAO · tableau 6.6 · Newton",
        "Mesurez les deux extrémités et la section à mi-longueur. Aucune section déduite.", BARK, SECTION, LENGTH, START, MID, END),
    STACK(CubageSection.HARVEST, "Pile rectangulaire", CubageQuantity.STACK,
        "Enveloppe rectangulaire · longueur × largeur × hauteur moyenne",
        "Le résultat inclut le vide entre les bois. Aucune conversion automatique en volume plein.", LENGTH, WIDTH, MEAN, PROTOCOL),
    CHAUDE_16(CubageSection.CHECKS, "Chaudé n° 16 · 12 repères", CubageQuantity.CUT,
        "CNPF Bourgogne-Franche-Comté, p. 6", "Tableau d’exemple sur Douglas, sur écorce, fin bout 18 cm. Douze couples publiés uniquement. Aucune interpolation.", D, CUT),
    ;

    /** Seules ces méthodes savent traiter un relevé de diamètres sans reconstruire les mesures. */
    val onSurvey get() = this in setOf(ALGAN, LOBSANN, REICHSHOFFEN, DOUGLAS_HO, DOUGLAS_HT)

    fun options(field: CubageMeasure): Map<String, String> = when (field) {
        N, N_BROAD, N_CONIFER -> (1..20).associate { it.toString() to "N° $it" }
        SECTION -> mapOf("DIAM" to "Diamètres en cm", "TOUR" to "Circonférences en cm")
        SERIES -> mapOf("ALGAN" to "Algan", "RAPID" to "Schaeffer rapide", "SLOW" to "Schaeffer lent")
        ROW -> when (this) {
            ALSACE_HEIGHT -> AlsaceStand.Species.entries.associate { it.name to it.commonName() }
            EMERGE, EMERGE_ONF -> HeightVolumeEvidence.EmergeRow.entries.filterNot { it.insufficient }
                .associate { it.name to it.commonName() }
            else -> emptyMap()
        }
        BARK -> mapOf("OVER_BARK" to "Sur écorce", "UNDER_BARK" to "Sous écorce")
        FAMILY -> mapOf("FEUILLUS" to "Feuillus · n° 13", "RESINEUX" to "Résineux · n° 11")
        ZONE -> when (this) {
            ALSACE_HEIGHT, ALSACE_GROUP -> mapOf("ALSACE" to "Collines alsaciennes · guide CNPF")
            DOUGLAS_HO -> mapOf(name to "Douglas en futaie régulière en France")
            DOUGLAS_HT -> mapOf(name to "Douglas en France · hauteurs totales")
            LOBSANN -> mapOf(name to "Feuillus de l’aménagement de Lobsann")
            REICHSHOFFEN -> mapOf(name to "Aménagement historique de Reichshoffen")
            else -> emptyMap()
        }
        else -> emptyMap()
    }
}

private fun AlsaceStand.Species.commonName() = when (this) {
    AlsaceStand.Species.CHATAIGNIER -> "Châtaignier"
    AlsaceStand.Species.CHENE_SESSILE -> "Chêne sessile"
    AlsaceStand.Species.CHENE_PEDONCULE -> "Chêne pédonculé"
    AlsaceStand.Species.ERABLE_CHAMPETRE -> "Érable champêtre"
    AlsaceStand.Species.ERABLE_SYCOMORE_OU_PLANE -> "Érable sycomore ou plane"
    AlsaceStand.Species.EPICEA -> "Épicéa"
    AlsaceStand.Species.MELEZE -> "Mélèze"
    AlsaceStand.Species.FRENE -> "Frêne"
    AlsaceStand.Species.HETRE -> "Hêtre"
    else -> name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
}

private fun HeightVolumeEvidence.EmergeRow.commonName() = when (this) {
    HeightVolumeEvidence.EmergeRow.QUERCUS_ROBUR_PETRAEA -> "Chêne sessile ou pédonculé"
    HeightVolumeEvidence.EmergeRow.PINUS_PINASTER -> "Pin maritime"
    HeightVolumeEvidence.EmergeRow.FAGUS_SYLVATICA -> "Hêtre"
    HeightVolumeEvidence.EmergeRow.PSEUDOTSUGA_MENZIESII -> "Douglas"
    HeightVolumeEvidence.EmergeRow.PINUS_SYLVESTRIS -> "Pin sylvestre"
    HeightVolumeEvidence.EmergeRow.PICEA_ABIES -> "Épicéa commun"
    HeightVolumeEvidence.EmergeRow.ABIES_ALBA -> "Sapin pectiné"
    HeightVolumeEvidence.EmergeRow.BETULA_PENDULA -> "Bouleau verruqueux"
    HeightVolumeEvidence.EmergeRow.CARPINUS_BETULUS -> "Charme"
    HeightVolumeEvidence.EmergeRow.FRAXINUS_EXCELSIOR -> "Frêne commun"
    HeightVolumeEvidence.EmergeRow.QUERCUS_PALUSTRIS -> "Chêne des marais"
    HeightVolumeEvidence.EmergeRow.QUERCUS_RUBRA -> "Chêne rouge"
    HeightVolumeEvidence.EmergeRow.ABIES_NORDMANNIANA -> "Sapin de Nordmann"
    HeightVolumeEvidence.EmergeRow.ABIES_SP -> "Sapins · genre Abies"
    HeightVolumeEvidence.EmergeRow.CEDRUS_ATLANTICA_LIBANI -> "Cèdre de l’Atlas ou du Liban"
    HeightVolumeEvidence.EmergeRow.LARIX_DECIDUA -> "Mélèze d’Europe"
    HeightVolumeEvidence.EmergeRow.PINUS_HALEPENSIS -> "Pin d’Alep"
    HeightVolumeEvidence.EmergeRow.PINUS_LARICIO -> "Pin laricio"
    HeightVolumeEvidence.EmergeRow.PINUS_NIGRA -> "Pin noir"
    HeightVolumeEvidence.EmergeRow.PINUS_STROBUS -> "Pin Weymouth"
    HeightVolumeEvidence.EmergeRow.PINUS_UNCINATA -> "Pin à crochets"
    HeightVolumeEvidence.EmergeRow.FEUILLUS -> "Feuillus · groupe général"
    HeightVolumeEvidence.EmergeRow.RESINEUX -> "Résineux · groupe général"
    else -> error("Ligne non qualifiée")
}
