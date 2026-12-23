package com.forestry.counter.domain.usecase.export

import com.forestry.counter.domain.model.*
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class IbpQgisTerrainTest {
    @Test fun lesBrouillonsNeSontPasDesNotesNullesEtLesZerosSontExportes() {
        val zone = IbpZone(methode=MethodeIbp.PLEIN,cas=1,surfaceM2=10000.0,
            mesures=mapOf("C" to IbpMesure(valeurs=listOf(0.0,0.0),cas=1)))
        val visite = IbpEvaluation("id","placette","parcelle",0L,0L,0L,
            evaluatorName="Essai \"IBP\" \\ A",answers=zone.reponses(),latitude=45.2,longitude=0.8)
        val flux = ByteArrayOutputStream()
        IbpQgisExporter.export(listOf(visite),"Démonstration",flux)
        val fichiers = mutableMapOf<String,String>()
        ZipInputStream(flux.toByteArray().inputStream()).use { zip ->
            while (true) {
                val entree = zip.nextEntry ?: break
                fichiers[entree.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        val point = Json.parseToJsonElement(fichiers.getValue("ibp_points.geojson")).jsonObject
            .getValue("features").jsonArray.single().jsonObject.getValue("properties").jsonObject
        assertEquals(visite.evaluatorName,point.getValue("evaluateur").jsonPrimitive.content)
        assertEquals(0,point.getValue("C").jsonPrimitive.int)
        for (cle in listOf("A","B","D","score_total","score_A","score_B")) assertEquals(JsonNull,point.getValue(cle))
        assertEquals("",point.getValue("niveau").jsonPrimitive.content)
        val colonnes = fichiers.getValue("ibp_all.csv").lines().last().split(',')
        for (i in 7..10) assertTrue(colonnes[i].isEmpty())
        assertEquals("0",colonnes[16])
    }
}
