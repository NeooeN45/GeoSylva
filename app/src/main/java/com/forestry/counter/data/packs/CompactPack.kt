package com.forestry.counter.data.packs

import android.database.sqlite.SQLiteDatabase
import com.forestry.counter.domain.location.ParcelBounds
import com.forestry.counter.domain.location.ParcelGeometry
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.Inflater
import kotlinx.serialization.json.*

/** Contrat GSIE par blocs. Le fichier est authentifié avant toute ouverture SQLite. */
internal object CompactPack {
    const val FORMAT = "gsie.forestry.sqlite.v3"
    const val RELIEF_CREDIT = "Crédits Mapzen Terrain Tiles / Skadi, USGS, NOAA, Copernicus selon la source"
    private const val OPEN = "Licence Ouverte / Etalab 2.0"
    private const val MAX_BLOCK = 990_000
    private val sources = mapOf(
        "cadastre" to ("etalab-pci" to "2026-09-01"),
        "lieux" to ("etalab-lieux-dits" to "2026-09-01"),
        "public_forests" to ("onf-public-forest-extents-wfs-2026" to "2026-12-18"),
        "onf_parcels" to ("onf-public-forest-parcels-arcgis-2026" to "2026-04-28"),
        "vegetation" to ("ign-bdforet-v2" to "2019-01-09"),
        "anciennete" to ("ign-forets-anciennes" to "2025-05-01"),
        "ser" to ("ign-ser" to "2010-12-01"),
        "zonages" to ("patrinat-inpn" to "2026-12-18"),
        "relief" to ("mapzen-skadi" to "2016-04"),
        "porteur" to ("ign-accessfor" to "2025-01-01"),
        "skidder" to ("ign-accessfor" to "2025-01-01"),
        "routes" to ("ign-bdtopo" to "2026-09-15"),
        "eau" to ("ign-bdtopo" to "2026-09-15"),
        "plans_eau" to ("ign-bdtopo" to "2026-09-15"),
    )
    fun supports(m: AdministrativeManifest) =
        m.minReaderVersion == if (m.version == "24.2") FieldReferences.READER else 3

    fun verify(m: AdministrativeManifest) {
        require(supports(m) && m.labelCount == 0 && m.territoryId == "department:24" &&
            m.packId == "fr-department-24" && m.regionCode == "75")
        val keys = m.layers.map { it.layer }.toSet()
        require(keys.size == m.layers.size && keys == sources.keys)
        require(m.featureCount in 1..5_000_000 && m.layers.sumOf { it.featureCount.toLong() } == m.featureCount.toLong())
        require(m.layers.sumOf { it.quarantinedCount } == m.quarantinedCount)
        for (c in m.layers) {
            require(sources[c.layer] == (c.sourceId to c.sourceEdition) && c.featureCount in 1..2_000_000)
            require(c.coverage == "complete" && c.acquisitionSha256.matches(Regex("[0-9a-f]{64}")))
            require(c.attribution.isNotBlank() && c.attribution.length <= 1000)
            require(c.quarantinedCount in 0..c.featureCount &&
                (c.quarantinedCount == 0 || c.layer == "onf_parcels" || c.layer == "cadastre"))
            when (c.layer) {
                "onf_parcels" -> require(c.licence == OfflineForestryLayerStore.ONF_LICENCE &&
                    c.attribution.contains("© ONF Paris, 2026") && c.attribution.contains(c.sourceEdition))
                "relief" -> require(c.licence == RELIEF_CREDIT && c.attribution.contains("Skadi"))
                else -> require(c.licence == OPEN)
            }
        }
        val c = m.layers.single { it.layer == "cadastre" }
        require(m.sourceId == c.sourceId && m.sourceEdition == c.sourceEdition &&
            m.licence == c.licence && m.attribution == c.attribution)
    }

    private val schema = setOf(
        "CREATE TABLE pack_metadata(key TEXT PRIMARY KEY NOT NULL,value TEXT NOT NULL)",
        "CREATE TABLE blocks(id INTEGER PRIMARY KEY,layer TEXT NOT NULL,x0 REAL NOT NULL,y0 REAL NOT NULL,x1 REAL NOT NULL,y1 REAL NOT NULL,n INTEGER NOT NULL,sz INTEGER NOT NULL)",
        "CREATE TABLE contents(id INTEGER PRIMARY KEY,data BLOB NOT NULL)",
        "CREATE INDEX block_layer ON blocks(layer,x0)",
    )

    fun checkSchema(db: SQLiteDatabase) {
        val definitions = mutableSetOf<String>()
        db.rawQuery("SELECT sql FROM sqlite_master WHERE sql IS NOT NULL", null).use {
            while (it.moveToNext()) require(definitions.add(it.getString(0)))
        }
        require(definitions == schema) { "Schéma de stockage par blocs non reconnu" }
    }

    fun checkIndex(db: SQLiteDatabase, m: AdministrativeManifest) {
        val counts = mutableMapOf<String, Long>()
        db.rawQuery("SELECT layer,sum(n) FROM blocks GROUP BY layer", null).use {
            while (it.moveToNext()) counts[it.getString(0)] = it.getLong(1)
        }
        require(counts == m.layers.associate { it.layer to it.featureCount.toLong() })
        val invalid = """SELECT 1 FROM blocks b LEFT JOIN contents c ON b.id=c.id
            WHERE c.id IS NULL OR typeof(c.data)!='blob' OR length(c.data) NOT BETWEEN 1 AND 1000000
            OR b.sz NOT BETWEEN 1 AND 990000 OR b.n NOT BETWEEN 1 AND 256
            OR b.x0>b.x1 OR b.y0>b.y1 LIMIT 1"""
        db.rawQuery(invalid, null).use { require(!it.moveToFirst()) { "Bloc absent ou invalide" } }
        db.rawQuery("SELECT (SELECT count(*) FROM contents)=(SELECT count(*) FROM blocks)", null).use {
            require(it.moveToFirst() && it.getInt(0) == 1)
        }
    }

    fun inflate(compressed: ByteArray, expected: Int): ByteArray {
        require(expected in 1..MAX_BLOCK && compressed.size in 1..1_000_000)
        val reader = Inflater()
        try {
            reader.setInput(compressed)
            val bytes = ByteArray(expected)
            var offset = 0
            while (offset < expected) {
                val n = reader.inflate(bytes, offset, expected - offset)
                require(n > 0) { "Trame de données incomplète" }
                offset += n
            }
            require(reader.finished() && reader.remaining == 0) { "Taille de bloc incohérente" }
            return bytes
        } finally { reader.end() }
    }

    /** Un anneau cadastral est conservé à sa précision source, sept décimales en degrés. */
    fun geometry(bytes: ByteArray): String = buildString {
        val b = ByteBuffer.wrap(bytes)
        fun n() = b.short.toInt() and 65535
        var total = 0
        val parts = n()
        require(parts in 1..200)
        append("{\"type\":\"MultiPolygon\",\"coordinates\":[")
        repeat(parts) { p ->
            if (p > 0) append(',')
            append('[')
            val rings = n()
            require(rings in 1..2000)
            repeat(rings) { r ->
                if (r > 0) append(',')
                append('[')
                val count = n()
                total += count
                require(count in 4..4000 && total <= 8000)
                var x = b.int
                var y = b.int
                val x0 = x
                val y0 = y
                repeat(count) { i ->
                    if (i > 0) {
                        append(',')
                        val dx = b.short
                        if (dx == Short.MIN_VALUE) { x = b.int; y = b.int }
                        else {
                            x = Math.addExact(x, dx.toInt())
                            y = Math.addExact(y, b.short.toInt())
                        }
                    }
                    append('[').append(x / 1e7).append(',').append(y / 1e7).append(']')
                }
                require(x == x0 && y == y0)
                append(']')
            }
            append(']')
        }
        require(!b.hasRemaining())
        append("]}")
    }

    fun read(raw: ByteArray, count: Int, bbox: DoubleArray?, scale: Int,
             visit: (ByteArray, ByteArray) -> Boolean): Boolean {
        require(count in 1..256)
        val b = ByteBuffer.wrap(raw)
        repeat(count) {
            val x = b.int; val y = b.int; val u = b.int; val v = b.int
            val l = b.int; val n = b.int
            require(u >= x && v >= y && l in 1..65536 && n in 1..MAX_BLOCK && l + n <= b.remaining())
            if (bbox != null && (bbox[0]*scale > u || bbox[1]*scale > v ||
                    bbox[2]*scale < x || bbox[3]*scale < y)) b.position(b.position() + l + n)
            else if (!visit(ByteArray(l).also { b.get(it) }, ByteArray(n).also { b.get(it) })) return false
        }
        require(!b.hasRemaining())
        return true
    }

    fun scan(db: SQLiteDatabase, layer: String, bbox: DoubleArray?, scale: Int,
             check: () -> Unit, visit: (ByteArray, ByteArray) -> Boolean): Boolean {
        val where = if (bbox == null) "" else " AND b.x1>=? AND b.y1>=? AND b.x0<=? AND b.y0<=?"
        val args = arrayOf(layer) + (bbox?.map { it.toString() } ?: emptyList())
        val sql = "SELECT b.n,b.sz,c.data FROM blocks b JOIN contents c ON c.id=b.id WHERE b.layer=?" + where
        db.rawQuery(sql, args).use { cursor ->
            var total = 0L
            while (cursor.moveToNext()) {
                check()
                total += cursor.getInt(1)
                if (total > 48L * 1024 * 1024) return false
                val raw = inflate(cursor.getBlob(2), cursor.getInt(1))
                if (!read(raw, cursor.getInt(0), bbox, scale, visit)) return false
            }
        }
        return true
    }

    fun features(db: SQLiteDatabase, m: AdministrativeManifest, c: ForestryLayerManifest,
                 bounds: ParcelBounds?, query: String?, limit: Int, check: () -> Unit): OfflineForestryResult {
        val features = mutableListOf<OfflineForestryFeature>()
        val excluded = mutableSetOf<String>()
        val box = bounds?.let { doubleArrayOf(it.west, it.south, it.east, it.north) }
        val complete = scan(db, c.layer, box, 10_000_000, check) { data, geom ->
            val props = data.decodeToString(throwOnInvalidSequence = true)
            val p = Json.parseToJsonElement(props).jsonObject
            fun key(k: String) = p.getValue(k).jsonPrimitive.content
            val cad = c.layer == "cadastre"
            val id = key(if (cad) "idu" else "reference")
            val title = when (c.layer) {
                "cadastre" -> key("section") + " " + key("numero")
                "public_forests" -> key("llib_frt")
                else -> key("ccod_prf")
            }
            if (query != null && !OfflineForestryLayerStore.searchKey(title).contains(query)) return@scan true
            if (features.size >= limit || excluded.size >= 50) return@scan false
            if (p["quarantaine"] == JsonPrimitive(true) || p["repare"] == JsonPrimitive(true)) {
                excluded.add(id)
                return@scan true
            }
            val text = if (cad) geometry(geom) else geom.decodeToString(throwOnInvalidSequence = true)
            val shape = try { ParcelGeometry.fromGeoJson(text) } catch (_: IllegalArgumentException) {
                excluded.add(id)
                return@scan true
            }
            if (bounds != null && (shape.bounds.east < bounds.west || shape.bounds.west > bounds.east ||
                shape.bounds.south > bounds.north || shape.bounds.north < bounds.south)) return@scan true
            val hash = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
                .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
            features += OfflineForestryFeature(c.sourceId, id, c.layer, title, text, props, hash,
                m.packId, m.version, m.territoryId, c.sourceEdition, c.attribution)
            true
        }
        return OfflineForestryResult(features, true, setOf(m.territoryId), !complete, unavailableSourceIds = excluded)
    }
}
