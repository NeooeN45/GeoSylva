package com.forestry.counter.presentation.screens.forestry

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.forestry.counter.R
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Vues d'ambiance pour le choix rapide. La loupe n'affiche jamais une illustration comme spécimen. */
internal object ForestIllustrations {
    private val boards = listOf(
        "CH_SESSILE PIN_MARITIME HETRE_COMMUN DOUGLAS_VERT CHATAIGNIER EPICEA_COMMUN CH_PEDONCULE CH_PUBESCENT CH_ROUGE CH_VERT CH_LIEGE CHARME",
        "FRENE_ELEVE FRENE_OXYPHYLLE ERABLE_SYC ERABLE_PLANE ERABLE_CHAMP BOUL_VERRUQ BOUL_PUBESC AULNE_GLUT AULNE_BLANC TIL_PET_FEUIL TIL_GR_FEUIL ORME_CHAMP",
        "ORME_LISSE ORME_MONT ROBINIER NOYER_COMMUN NOYER_NOIR CERISIER_MERIS CORMIER PEUPLIER_NOIR PEUPLIER_TREMB PEUPLIER_HYBR SAULE_BLANC SAULE_FRAGILE",
        "SAULE_MARSAULT NOISETIER SORB_OISEL ALISIER_BLANC ALISIER_TORM POMMIER_SAUV POIRIER_SAUV FUSAIN HOUX PLATANE MICOCOULIER ACACIA_3EPINES",
        "PIN_SYLVESTRE PIN_NOIR_AUTR PIN_LARICIO PIN_WEYMOUTH PIN_ALEP PIN_PIGNON PIN_CEMBRO PIN_MUGO EPICEA_SITKA SAPIN_PECTINE SAPIN_NORDMANN MEL_EUROPE",
        "MEL_JAPON MEL_HYBRIDE CEDRE_ATLAS CEDRE_LIBAN THUYA_GEANT CYPRES_PROVENCE SEQUOIA_TOUJOURS_VERT SAPIN_GRANDIS SAPIN_CEPHALONIE SAPIN_ESPAGNE PIN_SALZMANN PIN_MONTEREY",
        "CRYPTOMERE CYPRES_CHAUVE TSUGA_HETEROPHYLLE EPICEA_OMORIKA GENEVRIER GENEVRIER_CADE GENEVRIER_PHENICIE IF MARRONNIER CH_TAUZIN CH_KERMES ERABLE_MONTPELLIER",
        "ERABLE_OBIER FRENE_FLEURS AULNE_CORSE TULIPIER EUCALYPTUS_GUNNII EUCALYPTUS_GLOBULUS CORNOUILLER_MALE CORNOUILLER_SANG SUREAU_NOIR AUBEPINE_MONOGYNE PRUNELLIER BUIS",
        "TROENE VIORNE_LANTANE VIORNE_OBIER GENETS_SCORPION MURIER_BLANC FIGUIER ARBRE_JUDEE OLIVIER _1 _2 _3 _4",
    )
    private val positions = buildMap<String, Pair<Int, Int>> {
        boards.forEachIndexed { index, row ->
            row.split(" ").forEachIndexed { cell, key ->
                if (!key.startsWith("_")) put(key, (index + 1) to cell)
            }
        }
        put("TREMBLE", getValue("PEUPLIER_TREMB"))
        put("SORBIER_DOMESTIQUE", getValue("CORMIER"))
    }

    fun cell(code: String): Pair<Int, Int>? = positions[code]
    private val cache = LruCache<Int, ImageBitmap>(3)
    private val locks = Array(boards.size) { Any() }

    suspend fun load(assets: AssetManager, id: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        synchronized(locks[id - 1]) {
            cache.get(id) ?: try {
                assets.open("essences-ia/foret-$id.png").use {
                    BitmapFactory.decodeStream(it)?.asImageBitmap()?.also { image -> cache.put(id, image) }
                }
            } catch (_: IOException) { null }
        }
    }
}

@Composable
internal fun ForestIllustration(code: String, modifier: Modifier, fallback: @Composable () -> Unit) {
    val position = ForestIllustrations.cell(code)
    if (position == null) { fallback(); return }
    val (id, index) = position
    val assets = LocalContext.current.assets
    val sheet by key(id) { produceState<ImageBitmap?>(null, id) { value = ForestIllustrations.load(assets, id) } }
    val image = sheet
    if (image == null) { fallback(); return }
    val description = stringResource(R.string.wood_illustration)
    Canvas(modifier.semantics { contentDescription = description }) {
        val x = index % 3
        val y = index / 3
        val left = image.width * x / 3 + 2
        val top = image.height * y / 4 + 2
        val right = image.width * (x + 1) / 3 - 2
        val bottom = image.height * (y + 1) / 4 - 2
        drawImage(image, IntOffset(left, top), IntSize(right - left, bottom - top),
            dstSize = IntSize(size.width.toInt(), size.height.toInt()))
    }
}
