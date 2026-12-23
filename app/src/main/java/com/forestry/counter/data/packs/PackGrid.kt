package com.forestry.counter.data.packs

import android.database.sqlite.SQLiteDatabase
import java.util.LinkedHashMap

/** Seuls les blocs nécessaires sont décompressés, même sur une frontière de tuile. */
internal class PackGrid(private val db: SQLiteDatabase, private val key: String, private val width: Int) {
    private val rows = LinkedHashMap<Pair<Int, Int>, ByteArray?>(16, 0.75f, true)
    fun get(x: Int, y: Int): Int {
        val a = Math.floorDiv(x, 256) * 256
        val b = Math.floorDiv(y, 256) * 256
        val pos = a to b
        if (pos !in rows) {
            if (rows.size >= 24) rows.remove(rows.keys.first())
            val sql = "SELECT b.sz,c.data FROM blocks b JOIN contents c ON b.id=c.id WHERE b.layer=? AND b.x0=? AND b.y0=?"
            rows[pos] = db.rawQuery(sql, arrayOf(key, a.toString(), b.toString())).use {
                if (!it.moveToFirst()) null else {
                    require(it.getInt(0) == 65536 * width)
                    CompactPack.inflate(it.getBlob(1), it.getInt(0))
                }
            }
        }
        val row = rows[pos] ?: return 0
        val index = ((y-b)*256 + x-a)*width
        return if (width == 1) row[index].toInt() and 255
        else (row[index].toInt() shl 8) or (row[index+1].toInt() and 255)
    }
}
