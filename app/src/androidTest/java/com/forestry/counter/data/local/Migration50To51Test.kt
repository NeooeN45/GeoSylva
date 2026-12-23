package com.forestry.counter.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration50To51Test {
    @Test fun les_anciennes_rives_sont_preservees_et_ne_deviennent_pas_des_visites() {
        val ins = InstrumentationRegistry.getInstrumentation()
        val context = ins.targetContext
        val name = "TEST-rive-" + java.util.UUID.randomUUID() + ".db"
        net.sqlcipher.database.SQLiteDatabase.loadLibs(context)
        fun factory() = net.sqlcipher.database.SupportFactory("TEST-rive-50".toByteArray(), null, false)
        try {
            val helper = MigrationTestHelper(ins, ForestryDatabase::class.java.name, factory())
            helper.createDatabase(name, 50).use { db ->
                db.execSQL("INSERT INTO parcelles(parcelleId, name, createdAt, updatedAt) VALUES('parcelle-1', 'Test', 1, 1)")
                db.execSQL("""INSERT INTO ripisylve_observation
                   (id, parcelleId, observerName, observationDate, createdAt, updatedAt,
                    isDraft, photosJson, sectionLengthM, sectionNotes, continuitePct,
                    largeurMode, strateHerbacee, strateArbustive, strateArborescente,
                    nbEspecesObservees, especesObserveesCsv, diamAutoFromDendro,
                    hasTresPetitBois, hasPetitBois, hasMoyenBois, hasGrosBois,
                    microhabitatCavites, microhabitatFissures, microhabitatDecollementEcorce,
                    microhabitatChampignons, microhabitatBoisMort, microhabitatTresGrosBois,
                    sanitairePct, invasivesPct, invasivesCsv, inadapteesMode,
                    stabilitePct, globalNotes)
               VALUES ('rip-1', 'parcelle-1', 'Observer', 1000, 1000, 2000,
                       1, '[]', 10.0, 'notes', 50.0, 'UNE_RANGEE', 1, 1, 1,
                       3, 'sp1,sp2,sp3', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                       80.0, 0.0, '', 'ABSENCE', 70.0, 'notes')""".trimIndent())
            }
            val room = Room.databaseBuilder(context, ForestryDatabase::class.java, name)
                .openHelperFactory(factory()).addMigrations(*DatabaseMigrations.ALL).build()
            try {
                val db = room.openHelper.writableDatabase
                assertEquals(51, db.version)
                db.query("SELECT globalNotes,continuitePct,nbEspecesObservees FROM ripisylve_observation WHERE id='rip-1'").use {
                    assertTrue(it.moveToFirst())
                    assertEquals("notes", it.getString(0))
                    assertEquals(50.0, it.getDouble(1), 0.0)
                    assertEquals(3, it.getInt(2))
                }
                db.query("SELECT COUNT(*) FROM ripisylve_visites").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(0, it.getInt(0))
                }
            } finally { room.close() }
        } finally { context.deleteDatabase(name) }
    }
}
