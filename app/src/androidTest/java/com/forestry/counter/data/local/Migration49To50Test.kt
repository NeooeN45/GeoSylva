package com.forestry.counter.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration49To50Test {
    @Test fun la_visite_existante_ne_recoit_aucune_mesure_par_defaut() {
        val ins = InstrumentationRegistry.getInstrumentation()
        val context = ins.targetContext
        val name = "TEST-station-" + java.util.UUID.randomUUID() + ".db"
        net.sqlcipher.database.SQLiteDatabase.loadLibs(context)
        fun factory() = net.sqlcipher.database.SupportFactory("TEST-station-49".toByteArray(), null, false)
        try {
            val helper = MigrationTestHelper(ins, ForestryDatabase::class.java.name, factory())
            helper.createDatabase(name, 49).use { db ->
                db.execSQL("PRAGMA foreign_keys=OFF")
                db.execSQL("""INSERT INTO station_diagnostics(id,parcelleId,observerName,observationDate,isDraft,photosJson,
                    commune,exposition,positionTopo,texture,pierrosite,humus,testHcl,drainage,rocheMere,
                    gradientHydrique,gradientTrophique,gradientLumineux,gradientHumique,especesIndicatricesJson,
                    especesXerophiles,especesMesophiles,especesHygrophiles,notes,version)
                    VALUES('test','parcel','',1,1,'[]','','N','CRETE','SABLEUSE','FAIBLE','MULL','NEGATIF',
                    'BON','',1,2,3,4,'[]',0,0,0,'ancienne fiche',4)""")
            }
            val room = Room.databaseBuilder(context, ForestryDatabase::class.java, name)
                .openHelperFactory(factory()).addMigrations(*DatabaseMigrations.ALL).build()
            try {
                val db = room.openHelper.writableDatabase
                assertEquals(51, db.version)
                db.query("SELECT surveyJson,notes,version,gradientHydrique FROM station_diagnostics WHERE id='test'").use {
                    assertTrue(it.moveToFirst())
                    assertTrue(it.isNull(0))
                    assertEquals("ancienne fiche",it.getString(1))
                    assertEquals(4,it.getInt(2))
                    assertEquals(1,it.getInt(3))
                }
            } finally { room.close() }
        } finally { context.deleteDatabase(name) }
    }
}
