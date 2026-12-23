package com.forestry.counter.domain.model

import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.MathContext

private fun Double.decimal() = BigDecimal.valueOf(this)
private fun Iterable<IbpZone>.cumulExact(nombre: (IbpZone) -> Double) =
    fold(BigDecimal.ZERO) { somme, zone -> somme + nombre(zone).decimal() }

/** Relevé IBP France 3.2 du 02/02/2026, pp. 3-4 et 20-21. Les pourcentages vont de 0 à 100.
 * Les tables 4 et 5 des Méthodes du 09/09/2025 distinguent la placette et le groupe.
 * -1 indique une donnée insuffisante. Zéro est toujours une observation explicite.
 */
object IbpCnpf {
    const val FICHE = "https://www.cnpf.fr/sites/socle/files/2026-04/IBP_FR_v3_2_260202.pdf"
    const val METHODES = "https://www.cnpf.fr/sites/socle/files/2026-04/IBP_met_fr_250909.pdf"

    fun a(genres:Int, couvertPct:Double?, cas:Int, exceptionCas2:Boolean=false): Int {
        if (genres !in 0..GenresIbp.autorises(cas).size || couvertPct == null || couvertPct !in 0.0..100.0 || cas !in 1..4) return -1
        val note = if (cas == 3 || (cas == 2 && exceptionCas2)) when(genres) {
            0 -> 0
            1 -> 1
            2 -> 2
            else -> 5
        } else when (genres) {
            0,1 -> 0
            2 -> 1
            3,4 -> 2
            else -> 5
        }
        return if (couvertPct < 50.0) minOf(2,note) else note
    }

    fun b(strates:Int) = when (strates) {
        1 -> 0
        2 -> 1
        3,4 -> 2
        5 -> 5
        else -> -1
    }

    internal fun densite(gros:Double, moyens:Double, vivant:Boolean): Int = when {
        !gros.isFinite() || !moyens.isFinite() || gros < 0 || moyens < 0 -> -1
        gros >= (if (vivant) 5 else 3) -> 5
        gros >= 1 -> 2
        gros + moyens >= 1 -> 1
        else -> 0
    }

    fun bois(gros:Int, moyens:Int, surfaceM2:Double, vivant:Boolean=false): Int {
        if (gros < 0 || moyens < 0 || !surfaceM2.isFinite() || surfaceM2 <= 0.0) return -1
        // Comparer les produits avant division pour conserver exactement les seuils.
        return when {
            gros * 10_000.0 >= surfaceM2 * (if (vivant) 5 else 3) -> 5
            gros * 10_000.0 >= surfaceM2 -> 2
            (gros.toLong() + moyens) * 10_000.0 >= surfaceM2 -> 1
            else -> 0
        }
    }

    fun f(groupes:List<Int>, surfaceM2:Double, regroupe:Boolean=false):Int {
        if (groupes.size != 15 || groupes.any { it < 0 } || !surfaceM2.isFinite() || surfaceM2 <= 0) return -1
        // Unité de comparaison : arbres × 10 000. Tableau 4, exemples à 0,20 et 0,33 ha.
        val limite = if (!regroupe && (surfaceM2 == 2000.0 || surfaceM2 == 3300.0)) 10_000.0 else 2 * surfaceM2
        val brut = groupes.sumOf { minOf(it * 10_000.0, limite) }
        return when {
            brut >= 8 * surfaceM2 -> 5
            brut >= 3 * surfaceM2 -> 2
            brut >= 2 * surfaceM2 -> 1
            else -> 0
        }
    }

    /** Adaptation des peuplements linéaires de largeur inférieure à 15 m, fiche p. 6. */
    fun boisLineaire(gros:Int, moyens:Int, longueurM:Double, vivant:Boolean):Int {
        if (gros < 0 || moyens < 0 || !longueurM.isFinite() || longueurM <= 0) return -1
        return when {
            gros * 1000.0 >= longueurM * (if (vivant) 20 else 15) -> 5
            gros * 1000.0 >= longueurM * 9 -> 2
            moyens * 1000.0 >= longueurM * 9 -> 1
            else -> 0
        }
    }

    fun fLineaire(groupes:List<Int>, longueurM:Double):Int {
        if (groupes.size != 15 || groupes.any { it < 0 } || !longueurM.isFinite() || longueurM <= 0) return -1
        val total = groupes.fold(BigDecimal.ZERO) { cumul,n ->
            cumul + minOf((n * 1000.0).decimal(),longueurM.decimal() * 7.toBigDecimal())
        }
        return when {
            total >= longueurM.decimal() * 25.toBigDecimal() -> 5
            total >= longueurM.decimal() * 15.toBigDecimal() -> 2
            total >= longueurM.decimal() * 12.toBigDecimal() -> 1
            else -> 0
        }
    }

    fun g(pct:Double, cas:Int, exceptionCas2:Boolean=false) = when {
        pct !in 0.0..100.0 || cas !in 1..4 -> -1
        pct == 0.0 -> 0
        pct < 1.0 -> 2
        pct <= 5.0 || cas == 3 || (cas == 2 && exceptionCas2) -> 5
        else -> 2
    }

    fun h(continuite:String) = when (continuite) {
        "RECENTE" -> 0
        "PARTIELLE", "SOL_TRAVAILLE" -> 2
        "ANCIENNE" -> 5
        else -> -1
    }

    fun ij(types:Int) = when(types) {
        0 -> 0
        1 -> 2
        in 2..12 -> 5
        else -> -1
    }

    fun j(surfacesM2:List<Double>) = if (surfacesM2.size != 12 || surfacesM2.any { !it.isFinite() || it < 0 }) -1
        else ij(surfacesM2.count { it > 20.0 })

    /** Le groupe est constitué explicitement par le technicien. On ne moyenne jamais les notes. */
    fun groupe(zones:List<IbpZone>):IbpAnswers {
        val vide = IbpAnswers.new()
        if (zones.size < 2) return vide
        val base = zones.first()
        if (zones.any { z -> !z.pretPourGroupe || z.groupe.trim() != base.groupe.trim() ||
                z.cas != base.cas || z.exceptionCas2 != base.exceptionCas2 }) return vide
        val total = zones.cumulExact { requireNotNull(it.surfaceM2) }
        val surface = total.toDouble()
        if (!surface.isFinite() || surface <= 0.0) return vide
        fun mesures(k:String) = zones.map { it.mesures.getValue(k) }
        fun moyenne(k:String,i:Int) = zones.fold(BigDecimal.ZERO) { somme,z ->
            somme + z.mesures.getValue(k).valeurs[i].decimal() * requireNotNull(z.surfaceM2).decimal()
        }.divide(total, MathContext.DECIMAL128).toDouble()
        fun cumul(k:String,i:Int) = mesures(k).sumOf { it.valeurs[i].toLong() }.let {
            if (it > Int.MAX_VALUE) -1 else it.toInt()
        }
        fun boisDuGroupe(k:String) = bois(cumul(k,0),cumul(k,1),surface,k=="E")
        val continuite = mesures("H").map { h(it.choix.single()) }.distinct()
        val roches = List(12) { index -> zones.cumulExact { it.mesures.getValue("J").surfaceRoche(index) }.toDouble() }
        return vide.copy(
            e1 = a(mesures("A").flatMap { it.choix }.distinct().size,moyenne("A",0),base.cas,base.exceptionCas2),
            e2 = b((0..4).count { moyenne("B",it) >= 20.0 }),
            bms = boisDuGroupe("C"), bmc = boisDuGroupe("D"), gb = boisDuGroupe("E"),
            dmh = f(List(15){ cumul("F",it) },surface,true),
            vs = g(moyenne("G",0),base.cas,base.exceptionCas2),
            cf = continuite.singleOrNull() ?: 2,
            co = ij(mesures("I").flatMap { it.choix }.distinct().size),
            hc = j(roches)
        )
    }

    fun classePeuplement(points:Int) = when (points) {
        in 0..7 -> "Faible"
        in 8..14 -> "Assez faible"
        in 15..21 -> "Moyenne"
        in 22..28 -> "Assez forte"
        in 29..35 -> "Forte"
        else -> "À compléter"
    }

    fun classeContexte(points:Int) = when (points) {
        in 0..5 -> "Faible"
        in 6..10 -> "Moyenne"
        in 11..15 -> "Forte"
        else -> "À compléter"
    }
}

@Serializable
enum class MethodeIbp(val titre: String) {
    INCONNUE("À choisir"), PLEIN("Parcours en plein"), PARTIEL("Parcours partiel"),
    TYPOLOGIQUE("Échantillonnage typologique"), SYSTEMATIQUE("Échantillonnage systématique")
}

/** Les identifiants sont stables, indépendants du tri et des traductions de l’interface.
 * Un couvert classé n'est jamais transformé en mesure numérique pour une moyenne.
 */
@Serializable
data class IbpMesure(
    val choix: List<String> = emptyList(),
    val valeurs: List<Double> = emptyList(),
    val couvertHaut: Boolean? = null,
    val lineaire: Boolean = false,
    val cas: Int = 0,
) {
    fun surfaceRoche(type:Int) = valeurs.getOrNull(choix.indexOf(type.toString())) ?: 0.0
    fun idsDans(n:Int) = choix.distinct().size == choix.size && choix.all { s -> s.toIntOrNull()?.let { it in 0 until n && s==it.toString() } == true }
    fun effectifs(n:Int) = valeurs.size==n && valeurs.all { it in 0.0..Int.MAX_VALUE.toDouble() && it%1.0==0.0 }
    fun pourcentages(n:Int) = valeurs.size==n && valeurs.all { it in 0.0..100.0 }
}

@Serializable
data class IbpZone(
    val methode: MethodeIbp = MethodeIbp.INCONNUE,
    val cas: Int = 0,
    val exceptionCas2: Boolean = false,
    val surfaceM2: Double? = null,
    val groupe: String = "",
    val mesures: Map<String,IbpMesure> = emptyMap(),
    val lisiereHorsZoneM:Double = 0.0,
    val peuplementM2:Double?=null,
    val longueurM:Double?=null,
) {
    val lineaire get() = longueurM != null
    val systematique get() = methode == MethodeIbp.SYSTEMATIQUE
    val surfaceValide get() = surfaceM2 != null && surfaceM2.isFinite() && surfaceM2 > 0.0
    val parametresOk get() = methode != MethodeIbp.INCONNUE && cas in 1..4 &&
        (if (longueurM == null) surfaceValide else methode == MethodeIbp.PLEIN && longueurM.isFinite() && longueurM > 0) &&
        (!systematique || groupe.isNotBlank()) && (!exceptionCas2 || cas==2) && complementValide
    val complementValide get() = methode != MethodeIbp.PARTIEL || lisiereHorsZoneM == 0.0 ||
        (lisiereHorsZoneM.isFinite() && lisiereHorsZoneM > 0 && peuplementM2 != null &&
            peuplementM2.isFinite() && peuplementM2 > (surfaceM2 ?: 0.0))
    val pretPourGroupe get() = systematique && parametresOk && nombre == 10
    val nombre get() = IbpCriterionId.ALL.count { renseignee(it.displayCode) }
    fun renseignee(k:String) = mesures[k]?.let { valide(k,it) } == true

    /** Autorise des observations à revalider après un changement de méthode ou de cas. */
    fun structureValide():Boolean = cas in 0..4 && (longueurM == null || longueurM.isFinite() && longueurM > 0) && (surfaceM2 == null || surfaceValide) &&
        (peuplementM2 == null || peuplementM2.isFinite() && peuplementM2 > 0) &&
        lisiereHorsZoneM.isFinite() && lisiereHorsZoneM >= 0 && mesures.all { (code,m) ->
            m.cas in 0..4 && m.valeurs.all { it.isFinite() } && when (code) {
                "A" -> m.choix.all { it in GenresIbp.autorises(2) } && m.choix.distinct().size == m.choix.size &&
                    (m.pourcentages(1) || m.valeurs.isEmpty() && m.couvertHaut != null)
                "B" -> m.idsDans(5) && (m.valeurs.isEmpty() || m.pourcentages(5))
                "C","D","E" -> m.effectifs(2)
                "G" -> m.pourcentages(1) || m.lineaire && m.choix == listOf("LISIERE")
                else -> valide(code,m)
            }
        }

    fun valide(k:String, m:IbpMesure):Boolean {
        if (k in listOf("B","C","D","E") && m.cas != cas) return false
        return when (k) {
            "A" -> m.choix.distinct().size == m.choix.size &&
                m.choix.all { it in GenresIbp.autorises(cas) } &&
                (m.pourcentages(1) && (m.choix.isNotEmpty() || m.valeurs[0]==0.0) ||
                    (!systematique && m.valeurs.isEmpty() && m.couvertHaut != null && (m.choix.isNotEmpty() || !m.couvertHaut)))
            "B" -> (m.pourcentages(5) && m.choix.isEmpty()) ||
                (!systematique && m.valeurs.isEmpty() && m.idsDans(5))
            "C","D","E" -> m.effectifs(2)
            "F" -> m.effectifs(15)
            "G" -> m.lineaire == lineaire && (m.pourcentages(1) && m.choix.isEmpty() || lineaire && m.choix == listOf("LISIERE") && m.valeurs.isEmpty())
            "H" -> IbpCnpf.h(m.choix.singleOrNull().orEmpty()) >= 0
            "I" -> m.idsDans(11)
            "J" -> m.idsDans(12) && m.valeurs.size == m.choix.size && m.valeurs.all { it.isFinite() && it > 0 }
            else -> false
        }
    }

    /** À défaut de mesure ou de paramètres, aucune valeur de substitution n’est publiée. */
    fun reponses():IbpAnswers {
        val vide = IbpAnswers.new().copy(zone=this)
        if (!parametresOk || systematique) return vide
        return IbpCriterionId.ALL.fold(vide) { a,id ->
            val k = id.displayCode
            val m = mesures[k]
            if (m == null || !valide(k,m)) a else a.set(id,note(k,m))
        }
    }

    private fun note(k:String,m:IbpMesure):Int {
        val surface = surfaceM2
        return when(k) {
            "A" -> {
                // Sans pourcentage, seule la classe du couvert intervient dans le plafond.
                val n = IbpCnpf.a(m.choix.size, m.valeurs.singleOrNull() ?: 50.0, cas, exceptionCas2)
                if (m.valeurs.isEmpty() && m.couvertHaut == false) minOf(n,2) else n
            }
            "B" -> IbpCnpf.b(if (m.valeurs.isEmpty()) m.choix.size else m.valeurs.count { it >= 20.0 })
            "C","D","E" -> if (longueurM == null)
                IbpCnpf.bois(m.valeurs[0].toInt(),m.valeurs[1].toInt(),requireNotNull(surface),k=="E")
                else IbpCnpf.boisLineaire(m.valeurs[0].toInt(),m.valeurs[1].toInt(),longueurM,k=="E")
            "F" -> if (longueurM == null) IbpCnpf.f(m.valeurs.map { it.toInt() },requireNotNull(surface))
                else IbpCnpf.fLineaire(m.valeurs.map { it.toInt() },longueurM)
            "G" -> {
                if (lineaire && m.choix == listOf("LISIERE")) return 2
                val supplement = if (methode == MethodeIbp.PARTIEL && lisiereHorsZoneM>0.0)
                    (200.toBigDecimal() * lisiereHorsZoneM.decimal()).divide(requireNotNull(peuplementM2).decimal(),MathContext.DECIMAL128)
                    else BigDecimal.ZERO
                IbpCnpf.g((m.valeurs.single().decimal()+supplement).toDouble(),cas,exceptionCas2)
            }
            "H" -> IbpCnpf.h(m.choix.single())
            "I" -> IbpCnpf.ij(m.choix.size)
            "J" -> IbpCnpf.j(List(12){ m.surfaceRoche(it) })
            else -> -1
        }
    }
}

object GenresIbp {
    val courants = linkedMapOf(
        "Quercus deciduae" to "Chênes à feuilles caduques", "Carpinus" to "Charme", "Fagus" to "Hêtre",
        "Acer" to "Érable", "Betula" to "Bouleau", "Sorbus" to "Alisier, cormier, sorbier",
        "Arbutus" to "Arbousier", "Alnus" to "Aulne", "Ostrya" to "Charme-houblon", "Castanea" to "Châtaignier",
        "Quercus sempervirens" to "Chênes à feuilles persistantes", "Cupressus" to "Cyprès", "Picea" to "Épicéa",
        "Fraxinus" to "Frêne", "Juniperus" to "Genévrier", "Taxus" to "If", "Larix" to "Mélèze",
        "Prunus" to "Merisier et autres pruniers", "Celtis" to "Micocoulier", "Juglans" to "Noyer",
        "Ulmus" to "Orme", "Populus" to "Peuplier", "Pinus" to "Pin", "Pyrus" to "Poirier",
        "Malus" to "Pommier", "Abies" to "Sapin", "Salix" to "Saule", "Tilia" to "Tilleul", "Tamarix" to "Tamaris"
    )
    private val etendus = courants + mapOf("Ceratonia" to "Caroubier", "Cercis" to "Arbre de Judée",
        "Olea" to "Olivier", "Phillyrea" to "Filaire", "Pistacia" to "Pistachier")
    fun autorises(cas:Int):Map<String,String> = if (cas==2 || cas==4) etendus else courants
}
