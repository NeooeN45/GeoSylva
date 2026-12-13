package com.forestry.counter.domain.usecase.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.forestry.counter.domain.diagnostic.Deperis
import com.forestry.counter.domain.diagnostic.DeperisGrade
import com.forestry.counter.domain.diagnostic.DeperisRecord
import com.forestry.counter.domain.diagnostic.DeperisSeal
import com.forestry.counter.domain.diagnostic.deperisDigest
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.cos

/**
 * Rapport autonome A4. Répartition, périmètre et carte inspirés des publications du DSF.
 * https://draaf.auvergne-rhone-alpes.agriculture.gouv.fr/IMG/html/2601.html
 * https://agriculture.gouv.fr/telecharger/150170
 * Une visite GeoSylva ne prouve aucun plan d'échantillonnage à l'échelle d'un massif.
 */
internal object DeperisPdf {
    private const val GAUCHE = 34
    private const val DROITE = 561
    private const val LARGEUR = DROITE - GAUCHE
    private val encre = Color.rgb(25, 38, 42)
    private val secondaire = Color.rgb(65, 81, 87)
    private val foret = Color.rgb(15, 73, 62)
    private val gris = Color.rgb(190, 201, 202)
    private val pale = Color.rgb(236, 241, 240)
    private val lignePaire = Color.rgb(247, 249, 249)
    private val titre = Typeface.create("serif", Typeface.BOLD)
    private val classes = DeperisGrade.entries.filter { it != DeperisGrade.MORT }
    private val blancs = Regex("[\\n\\r\\t]")

    private fun couleur(classe: DeperisGrade) = when (classe) {
        DeperisGrade.A -> Color.rgb(18, 83, 61)
        DeperisGrade.B -> Color.rgb(60, 117, 75)
        DeperisGrade.C -> Color.rgb(98, 117, 41)
        DeperisGrade.D -> Color.rgb(159, 87, 11)
        DeperisGrade.E -> Color.rgb(170, 61, 31)
        DeperisGrade.F -> Color.rgb(128, 34, 51)
        DeperisGrade.MORT -> Color.rgb(53, 61, 68)
    }

    private fun pourcentage(effectif: Int, total: Int): String =
        if (total == 0) "n.d." else String.format(Locale.FRANCE, "%.1f %%", 100.0 * effectif / total)

    fun render(seal: DeperisSeal, records: List<DeperisRecord>): ByteArray {
        require(records.isNotEmpty() && records.all { it.tree.visitId == seal.visitId })
        require(deperisDigest(seal.scope, records) == seal.hash)
        val rows = records.sortedWith(compareBy({ it.observedAt }, { it.observationId }))
        val date = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).apply {
            timeZone = TimeZone.getTimeZone("Europe/Paris")
        }
        val speciesPages = rows.groupBy { it.speciesCode }.toSortedMap().values.chunked(13)
        val tables = rows.chunked(14)
        val total = speciesPages.size + tables.size
        val document = PdfDocument()
        return try {
            repeat(total) { index ->
                val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
                try {
                    val bilan = index < speciesPages.size
                    val rendu = Page(page.canvas)
                    rendu.entete(
                        seal.scope, date.format(Date(rows.first().observedAt)), date.format(Date(seal.closedAt)),
                        bilan, index + 1, total,
                    )
                    if (bilan) {
                        rendu.bilan(rows, speciesPages[index], index, speciesPages.size)
                    } else {
                        rendu.registre(tables[index - speciesPages.size], date)
                    }
                    rendu.pied(seal)
                } finally {
                    document.finishPage(page)
                }
            }
            ByteArrayOutputStream().use { output -> document.writeTo(output); output.toByteArray() }
        } finally {
            document.close()
        }
    }

    /** Les coordonnées sont en points typographiques. Le texte reste sélectionnable et imprimable. */
    private class Page(private val canvas: Canvas) {
        private val pinceau = Paint(Paint.ANTI_ALIAS_FLAG)

        private fun rectangle(x: Int, y: Int, largeur: Int, hauteur: Int, couleur: Int) {
            pinceau.color = couleur
            canvas.drawRect(x.toFloat(), y.toFloat(), (x + largeur).toFloat(), (y + hauteur).toFloat(), pinceau)
        }

        private fun trait(y: Int, couleur: Int = gris, x: Int = GAUCHE, fin: Int = DROITE) {
            pinceau.color = couleur
            pinceau.strokeWidth = 0.6f
            canvas.drawLine(x.toFloat(), y.toFloat(), fin.toFloat(), y.toFloat(), pinceau)
        }

        private fun texte(
            valeur: String,
            x: Int,
            y: Int,
            largeur: Int,
            taille: Int = 10,
            gras: Boolean = false,
            couleur: Int = encre,
            droite: Boolean = false,
            police: Typeface? = null,
        ) {
            pinceau.color = couleur
            pinceau.typeface = police ?: if (gras) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            pinceau.textSize = taille.toFloat()
            val brut = valeur.replace(blancs, " ")
            while (pinceau.textSize > 8f && pinceau.measureText(brut) > largeur) pinceau.textSize -= .5f
            val libelle = if (pinceau.measureText(brut) <= largeur) brut else
                brut.take(pinceau.breakText(brut, true, largeur - pinceau.measureText("…"), null)) + "…"
            val debut = if (droite) x + largeur - pinceau.measureText(libelle) else x.toFloat()
            canvas.drawText(libelle, debut, y.toFloat(), pinceau)
        }

        fun entete(perimetre: String, debut: String, cloture: String, bilan: Boolean, page: Int, total: Int) {
            texte("GeoSylva", GAUCHE, 32, 75, 13, true, foret)
            texte("SANTÉ DES FORÊTS     /     RAPPORT DE VISITE", 115, 32, 325, 9, true, secondaire)
            texte("Page $page / $total", 450, 32, 111, 9, true, secondaire, droite = true)
            rectangle(GAUCHE, 42, LARGEUR, 2, foret)
            texte(if (bilan) "État sanitaire des houppiers" else "Registre des arbres",
                GAUCHE, 73, 407, 22, police = titre)
            texte("DEPERIS", 448, 73, 113, 15, true, foret, droite = true)
            texte(perimetre, GAUCHE, 96, LARGEUR, 13, true, foret)
            texte("Début de visite   $debut     /     Clôture   $cloture     /     Heure de Paris",
                GAUCHE, 113, LARGEUR, 10, couleur = secondaire)
            trait(125)
        }

        private fun section(numero: String, libelle: String, y: Int) {
            texte(numero, GAUCHE, y, 22, 10, true, foret)
            texte(libelle, 60, y, 384, 13, true)
        }

        fun bilan(
            lignes: List<DeperisRecord>,
            essences: List<List<DeperisRecord>>,
            index: Int,
            pagesEssences: Int,
        ) {
            val notes = lignes.map { it.tree.grade }
            val stats = Deperis.summary(notes)
            val repartition = notes.groupingBy { it }.eachCount()
            section("01", "État général des arbres observés", 147)
            texte("Observés   ${lignes.size}       /       Vivants notés   ${stats.living}       /       Morts   ${stats.dead}",
                GAUCHE, 166, LARGEUR, 11, true, secondaire)
            val phrase = if (stats.living == 0) {
                "Aucun arbre vivant noté. Les proportions de dégradation ne sont pas définies."
            } else {
                "Dégradés (D à F)   ${stats.degraded} sur ${stats.living}   (${pourcentage(stats.degraded, stats.living)})" +
                    "      /      Dont très dégradés (E et F)   ${stats.severelyDegraded}   (${pourcentage(stats.severelyDegraded, stats.living)})"
            }
            texte(phrase, GAUCHE, 184, LARGEUR, 11, true, foret)

            // La part des classes concerne les vivants. Les effectifs restent lisibles en niveaux de gris.
            val y = 198
            rectangle(GAUCHE, y, LARGEUR, 22, pale)
            texte("Classe DEPERIS", 41, y + 15, 113, 10, true)
            texte("Effectif", 41, y + 36, 113)
            texte("Part des vivants", 41, y + 53, 113)
            classes.forEachIndexed { i, classe ->
                val x = 165 + i * 66
                val nombre = repartition[classe] ?: 0
                rectangle(x, y, 65, 3, couleur(classe))
                texte(classe.name, x, y + 16, 57, 11, true, couleur(classe), droite = true)
                texte(nombre.toString(), x, y + 36, 57, droite = true)
                texte(pourcentage(nombre, stats.living), x, y + 53, 57, droite = true)
            }
            trait(259)

            section("02", "Résultats par essence", 284)
            if (pagesEssences > 1) texte(
                "Tableau ${index + 1} / $pagesEssences", 443, 284, 118, 9, couleur = secondaire, droite = true,
            )
            val limites = listOf(199, 249, 308, 359, 412, 467, 510, 561)
            fun ligne(yLigne: Int, nom: String, valeurs: List<String>, entete: Boolean) {
                texte(nom, 41, yLigne, limites.first() - 47, 10, entete, if (entete) foret else encre)
                valeurs.forEachIndexed { i, value ->
                    texte(value, limites[i] + 1, yLigne, limites[i + 1] - limites[i] - 7,
                        if (entete) 9 else 10, entete, if (entete) foret else encre, droite = true)
                }
            }
            rectangle(GAUCHE, 295, LARGEUR, 21, pale)
            ligne(309, "Essence", listOf("Total", "Vivants", "D à F", "E et F", "% D à F", "Morts", "GPS"), true)
            essences.forEachIndexed { i, groupe ->
                val s = Deperis.summary(groupe.map { it.tree.grade })
                if (i % 2 == 1) rectangle(GAUCHE, 316 + 18 * i, LARGEUR, 18, lignePaire)
                ligne(329 + i * 18, groupe.first().tree.species, listOf(
                    groupe.size.toString(), s.living.toString(), s.degraded.toString(), s.severelyDegraded.toString(),
                    pourcentage(s.degraded, s.living), s.dead.toString(), groupe.count { it.position != null }.toString(),
                ), false)
            }
            val basTableau = 316 + 18 * essences.size
            trait(basTableau)
            texte("Le pourcentage D à F est calculé sur les vivants de chaque essence. Les classes E et F sont incluses dans D à F.",
                GAUCHE, basTableau + 14, LARGEUR, 9, couleur = secondaire)
            if (index == 0) {
                val haut = maxOf(380, basTableau + 38)
                section("03", "Répartition spatiale", haut)
                carte(lignes, haut + 11, 677)
            } else {
                texte("La carte du relevé figure en première page. Les arbres sont détaillés dans le registre.",
                    GAUCHE, basTableau + 38, LARGEUR, couleur = secondaire)
            }
            trait(693)
            texte("Portée du relevé", GAUCHE, 710, LARGEUR, 10, true, foret)
            texte("Le classement décrit le houppier au jour de la visite. Il ne prédit pas l’évolution de l’arbre.",
                GAUCHE, 726, LARGEUR)
            texte("Les résultats concernent les arbres notés. Aucune extrapolation à la parcelle ou au massif.",
                GAUCHE, 740, LARGEUR)
            texte("Référence   Département de la santé des forêts, méthode DEPERIS et fiches de notation par essence.",
                GAUCHE, 755, LARGEUR, 9, couleur = secondaire)
        }

        /** Croquis local en projection équirectangulaire, sans fond distant ni contour inventé. */
        private fun carte(lignes: List<DeperisRecord>, haut: Int, bas: Int) {
            val points = lignes.filter { it.position != null }
            val hauteur = bas - haut
            val largeur = 286
            val gauche = 348
            val espace = DROITE - gauche
            val precisions = points.map { requireNotNull(it.position).accuracyM }
            val photos = lignes.count { !it.tree.photoId.isNullOrBlank() }
            val suivis = lignes.count { !it.tree.previousId.isNullOrBlank() }
            val precision = when {
                precisions.isEmpty() -> "n.d."
                precisions.max() == precisions.min() -> String.format(Locale.FRANCE, "%.1f m", precisions.first())
                else -> String.format(Locale.FRANCE, "%.1f à %.1f m", precisions.min(), precisions.max())
            }
            val infos = listOf(
                "Arbres localisés" to "${points.size} / ${lignes.size}",
                "Couverture GPS" to pourcentage(points.size, lignes.size),
                "Précision déclarée" to precision,
                "Photos référencées" to photos.toString(),
                "Arbres déjà suivis" to suivis.toString(),
            )
            val pas = (hauteur / 5).coerceAtMost(24)
            infos.forEachIndexed { i, (libelle, valeur) ->
                val y = haut + i * pas + (pas * 0.72).toInt()
                texte(libelle, gauche, y, 108, 10, couleur = secondaire)
                texte(valeur, gauche + 110, y, espace - 110, 10, true, droite = true)
                trait(haut + (i + 1) * pas, gris, gauche, DROITE)
            }
            rectangle(GAUCHE, haut, largeur, hauteur, lignePaire)
            fun sansCroquis(motif: String) {
                val y = haut + hauteur / 2
                texte("Croquis indisponible", GAUCHE + 15, y - 10, largeur - 30, 11, true, foret)
                texte(motif, GAUCHE + 15, y + 7, largeur - 30)
                texte("Aucune position n’a été déduite.", GAUCHE + 15, y + 21, largeur - 30, 9, couleur = secondaire)
            }
            if (points.size < 2) {
                sansCroquis(if (points.isEmpty()) "Aucune coordonnée enregistrée." else "Un seul arbre est localisé. Voir le registre.")
                return
            }
            val ouest = points.minOf { requireNotNull(it.position).longitude }
            val est = points.maxOf { requireNotNull(it.position).longitude }
            val nord = points.maxOf { requireNotNull(it.position).latitude }
            val sud = points.minOf { requireNotNull(it.position).latitude }
            val latitude = (nord + sud) / 2.0
            val facteur = cos(Math.toRadians(latitude))
            val echelle = maxOf((est - ouest) * facteur / (largeur - 66), (nord - sud) / (hauteur - 46))
            if (echelle <= 0.0 || est - ouest >= 1.0 || nord - sud >= 1.0 || abs(latitude) >= 85.0) {
                sansCroquis(if (echelle <= 0.0) "Les positions sont confondues." else "Étendue incompatible avec un croquis local.")
                return
            }
            if (hauteur >= 190) {
                val y = haut + 139
                texte("Lecture du croquis", gauche, y, espace, 10, true, foret)
                texte("Les lettres indiquent la classe de l’arbre.", gauche, y + 15, espace, 9)
                texte("M désigne un arbre mort. Les points proches", gauche, y + 28, espace, 9)
                texte("peuvent se superposer.", gauche, y + 41, espace, 9)
            }
            if (hauteur >= 247) {
                texte("Les positions et leur précision figurent dans", gauche, bas - 45, espace, 9, couleur = secondaire)
                texte("le registre. Le croquis ne représente aucune", gauche, bas - 32, espace, 9, couleur = secondaire)
                texte("limite foncière.", gauche, bas - 19, espace, 9, couleur = secondaire)
            }

            for (i in 1..4) {
                val x = GAUCHE + i * largeur / 5
                rectangle(x, haut, 1, hauteur, pale)
                trait(haut + i * hauteur / 5, pale, GAUCHE, GAUCHE + largeur)
            }
            val nordX = GAUCHE + largeur - 15
            texte("N", nordX - 3, haut + 13, 12, 9, true, foret)
            pinceau.color = foret
            pinceau.strokeWidth = 1.1f
            val nx = nordX.toFloat()
            val ny = haut + 17f
            canvas.drawLine(nx, ny, nx, ny + 16, pinceau)
            canvas.drawLine(nx, ny, nx - 3, ny + 6, pinceau)
            canvas.drawLine(nx, ny, nx + 3, ny + 6, pinceau)
            val centres = points.map { ligne ->
                val position = requireNotNull(ligne.position)
                val x = GAUCHE + largeur / 2.0 + (position.longitude - (ouest + est) / 2.0) * facteur / echelle
                val y = haut + hauteur / 2.0 - (position.latitude - latitude) / echelle
                x.toInt() to y.toInt()
            }
            // Les repères masqués par la densité restent tous présents dans le registre.
            val reperes = mutableListOf(RectF(nx - 6, ny - 14, nx + 6, ny + 18))
            centres.forEachIndexed { i, (x, y) ->
                val arbre = points[i].tree
                val classe = arbre.grade
                val lettre = if (classe == DeperisGrade.MORT) "M" else classe.name
                pinceau.color = Color.WHITE
                canvas.drawCircle(x.toFloat(), y.toFloat(), 9.5f, pinceau)
                pinceau.color = couleur(classe)
                canvas.drawCircle(x.toFloat(), y.toFloat(), 8.0f, pinceau)
                texte(lettre, x - 3, y + 3, 10, 9, true, Color.WHITE)
                if (points.size <= 50 && arbre.tag.length <= 8) {
                    pinceau.textSize = 9f
                    val largeurTag = pinceau.measureText(arbre.tag).toInt() + 4
                    val tagX = if (x + 12 + largeurTag > GAUCHE + largeur - 4) x - 12 - largeurTag else x + 12
                    val zone = RectF(tagX.toFloat(), y - 7f, (tagX + largeurTag).toFloat(), y + 7f)
                    if (tagX > GAUCHE && reperes.none { RectF.intersects(zone, it) } &&
                        centres.none { (cx, cy) -> zone.intersects(cx - 10f, cy - 10f, cx + 10f, cy + 10f) }
                    ) {
                        rectangle(tagX, y - 7, largeurTag, 14, lignePaire)
                        texte(arbre.tag, tagX + 1, y + 3, largeurTag - 1, 9, true)
                        reperes.add(zone)
                    }
                }
            }
        }

        fun registre(groupe: List<DeperisRecord>, date: SimpleDateFormat) {
            rectangle(GAUCHE, 140, LARGEUR, 24, pale)
            val x = listOf(41, 126, 300, 341, 400, 460)
            val largeurs = listOf(80, 168, 36, 54, 54, 94)
            listOf("Repère", "Essence", "MB", "MR/MA", "Classe", "Précision GPS").forEachIndexed { i, nom ->
                texte(nom, x[i], 156, largeurs[i], 10, true, foret)
            }
            trait(164, foret)
            groupe.forEachIndexed { i, ligne ->
                val y = 179 + i * 39
                val position = ligne.position
                val arbre = ligne.tree
                if (i % 2 == 1) rectangle(GAUCHE, y - 14, LARGEUR, 38, lignePaire)
                texte(arbre.tag, x[0], y, largeurs[0], 10, true)
                texte(arbre.species, x[1], y, largeurs[1])
                texte(ligne.branches.toString(), x[2], y, largeurs[2])
                texte("${ligne.criterion} ${ligne.loss}", x[3], y, largeurs[3])
                texte(arbre.grade.name, x[4], y, largeurs[4], 11, true, couleur(arbre.grade))
                texte(position?.let { String.format(Locale.FRANCE, "± %.1f m", it.accuracyM) } ?: "Non localisé",
                    x[5], y, largeurs[5])
                val gps = position?.let {
                    String.format(Locale.ROOT, "WGS84   %.6f   %.6f", it.latitude, it.longitude)
                } ?: "Position absente"
                val photo = if (arbre.photoId.isNullOrBlank()) "" else "    /    Photo"
                texte("${date.format(Date(ligne.observedAt))}    /    $gps    /    ${ligne.speciesCode}" +
                    "    /    ${ligne.observationId.take(8)}$photo", x[0], y + 15, 510, 9, couleur = secondaire)
                trait(y + 24)
            }
            texte("MB   Mortalité des branches     ·     MR   Manque de ramification     ·     MA   Manque d’aiguilles",
                GAUCHE, 733, LARGEUR, 10, true, foret)
            texte("Coordonnées en degrés décimaux, latitude puis longitude. La précision est celle annoncée par le téléphone.",
                GAUCHE, 751, LARGEUR, 9, couleur = secondaire)
        }

        fun pied(sceau: DeperisSeal) {
            trait(771, foret)
            texte("Visite   ${sceau.visitId}    ·    ${Deperis.PROTOCOL}", GAUCHE, 788, LARGEUR, 9, true, foret)
            texte("SHA-256 des observations   ${sceau.hash}", GAUCHE, 805, LARGEUR, 9, couleur = secondaire)
        }
    }
}
