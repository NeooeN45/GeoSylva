package com.forestry.counter.security

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteOpenHelper

/** Le pilote doit pouvoir ouvrir d’autres connexions WAL jusqu’à la fermeture de Room. */
class SecureSqlCipherOpenHelperFactory(passphrase: ByteArray) : SupportSQLiteOpenHelper.Factory {
    private var pendingKey: ByteArray? = passphrase.copyOf().also {
        require(it.size == 32 && it.any { byte -> byte != 0.toByte() }) { "DATABASE_KEY_INVALID" }
    }

    @Synchronized
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val ownedKey = checkNotNull(pendingKey) { "DATABASE_FACTORY_ALREADY_USED" }
        pendingKey = null
        return try {
            SecureHelper(configuration, ownedKey)
        } catch (failure: Throwable) {
            ownedKey.fill(0)
            throw failure
        }
    }

    private class SecureHelper(
        private val configuration: SupportSQLiteOpenHelper.Configuration,
        private val ownedKey: ByteArray,
    ) : SupportSQLiteOpenHelper {
        private var closed = false
        private var prepared = false
        private val helper: SQLiteOpenHelper

        init {
            System.loadLibrary("sqlcipher")
            // Version minimale à zéro. Seules les migrations Room peuvent modifier une base existante.
            helper = object : SQLiteOpenHelper(
                configuration.context, configuration.name, ownedKey, null, configuration.callback.version,
                0, LegacySqlCipherRecovery.preserveOnCorruption, null, false,
            ) {
                override fun onConfigure(db: SQLiteDatabase) = configuration.callback.onConfigure(db)
                override fun onCreate(db: SQLiteDatabase) = configuration.callback.onCreate(db)
                override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = configuration.callback.onUpgrade(db, old, new)
                override fun onDowngrade(db: SQLiteDatabase, old: Int, new: Int) = configuration.callback.onDowngrade(db, old, new)
                override fun onOpen(db: SQLiteDatabase) = configuration.callback.onOpen(db)
            }
        }

        override val databaseName: String? get() = configuration.name

        @Synchronized
        override fun setWriteAheadLoggingEnabled(enabled: Boolean) {
            check(!closed) { "DATABASE_CLOSED" }
            helper.setWriteAheadLoggingEnabled(enabled)
        }

        override val writableDatabase: SupportSQLiteDatabase
            @Synchronized get() {
                check(!closed) { "DATABASE_CLOSED" }
                if (!prepared) {
                    val name = checkNotNull(configuration.name) { "DATABASE_NAME_REQUIRED" }
                    // La vérification attend l’ouverture effective sur le fil de travail de Room.
                    LegacySqlCipherRecovery.prepare(configuration.context, name, ownedKey)
                    prepared = true
                }
                return helper.writableDatabase
            }

        override val readableDatabase: SupportSQLiteDatabase get() = writableDatabase

        @Synchronized
        override fun close() {
            try { helper.close() } finally {
                closed = true
                ownedKey.fill(0)
            }
        }
    }
}
