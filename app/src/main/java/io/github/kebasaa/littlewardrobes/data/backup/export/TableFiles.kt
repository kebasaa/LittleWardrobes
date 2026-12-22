package io.github.kebasaa.littlewardrobes.data.backup.export

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.reference.CatalogueNames
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.io.OutputStream
import java.util.Base64
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// The tables of a DatabaseCopy as JSON and CSV, row by row. The columns come from the database, so that none
// can be forgotten. The streams are left open.

/** An array with an object for each row, one per line. The values are as in the database. */
internal fun SQLiteDatabase.writeJson(table: String, output: OutputStream) {
    val writer = output.bufferedWriter()
    rowsOf(table) { rows ->
        val names = rows.columnNames
        writer.write("[")
        while (rows.moveToNext()) {
            writer.write(if (rows.isFirst) "\n" else ",\n")
            val row = names.withIndex().associate { (index, name) -> name to rows.jsonAt(index) }
            writer.write(JsonObject(row).toString())
        }
        writer.write("\n]\n")
    }
    writer.flush()
}

/**
 * RFC 4180: lines end with CR LF, and a text with a comma, quote or line break is quoted. An empty field is a
 * missing value, `""` an empty text.
 *
 * @param extra columns that are only here, after those of the table.
 */
internal fun SQLiteDatabase.writeCsv(table: String, extra: ExtraColumns?, output: OutputStream) {
    val writer = output.bufferedWriter()
    rowsOf(table) { rows ->
        writer.write(csvLine(rows.columnNames.asList() + extra?.names.orEmpty()))
        while (rows.moveToNext()) {
            val values = (0 until rows.columnCount).map { rows.textAt(it) }
            writer.write(csvLine(values + extra?.valuesOf?.invoke(rows).orEmpty()))
        }
    }
    writer.flush()
}

/** @property valuesOf for the row at which the cursor is, as many as [names]. */
internal class ExtraColumns(val names: List<String>, val valuesOf: (Cursor) -> List<String?>)

/**
 * What the keys in `InventoryLine` mean, so that its CSV file can be read without the app. The names of the
 * catalogue are in the language of the phone. Shoes have their EU shoe size and no age.
 */
internal fun SQLiteDatabase.inventoryLineNames(
    names: CatalogueNames,
    sizes: SizeSlots,
    shoeSizes: ShoeSizes,
): ExtraColumns {
    /** The name by ID. An unknown key is from a newer version of the app and stays without one. */
    fun namesOf(table: String, nameOf: (String) -> String): Map<String, String?> =
        rawQuery("SELECT id, customName, builtInKey FROM `$table`", null).use { rows ->
            buildMap {
                while (rows.moveToNext()) {
                    val key = rows.getString(2)
                    val name = rows.getString(1)?.ifBlank { null } ?: key?.let { knownOrNull { nameOf(it) } }
                    put(rows.getString(0), name)
                }
            }
        }

    val itemNames = namesOf(Tables.INVENTORY_ITEM, names::item)
    val categoryNames = namesOf(Tables.INVENTORY_CATEGORY, names::category)
    val categoryOfItem = rawQuery("SELECT id, categoryId FROM InventoryItem", null).use { rows ->
        buildMap { while (rows.moveToNext()) put(rows.getString(0), rows.getString(1)) }
    }
    return ExtraColumns(listOf("itemName", "categoryName", "euSize", "ageLabel")) { row ->
        val itemId = row.getString(row.getColumnIndexOrThrow("itemId"))
        val sizeKey = row.getString(row.getColumnIndexOrThrow("sizeKey"))
        val size = sizeKey?.let { sizes[it] }
        val shoeSize = sizeKey?.let { shoeSizes[it] }
        listOf(
            itemNames[itemId],
            categoryOfItem[itemId]?.let { categoryNames[it] },
            (size?.euSize ?: shoeSize?.euSize)?.toString(),
            size?.let { knownOrNull { names.ageLabel(it.key) } },
        )
    }
}

private fun knownOrNull(name: () -> String): String? = try {
    name()
} catch (_: IllegalArgumentException) {
    null
}

private fun <T> SQLiteDatabase.rowsOf(table: String, block: (Cursor) -> T): T =
    rawQuery("SELECT * FROM `$table` ORDER BY rowid", null).use(block)

private fun Cursor.jsonAt(index: Int): JsonElement = when (getType(index)) {
    Cursor.FIELD_TYPE_NULL -> JsonNull
    Cursor.FIELD_TYPE_INTEGER -> JsonPrimitive(getLong(index))
    Cursor.FIELD_TYPE_FLOAT -> JsonPrimitive(getDouble(index))
    else -> JsonPrimitive(textAt(index))
}

/** Not `getString` for a number with decimals, which gives only 15 digits. */
private fun Cursor.textAt(index: Int): String? = when (getType(index)) {
    Cursor.FIELD_TYPE_FLOAT -> getDouble(index).toString()
    Cursor.FIELD_TYPE_BLOB -> Base64.getEncoder().encodeToString(getBlob(index))
    else -> getString(index)
}

internal fun csvLine(values: List<String?>): String = values.joinToString(",", postfix = "\r\n") { value ->
    when {
        value == null -> ""
        value.isEmpty() || value.any { it == ',' || it == '"' || it == '\n' || it == '\r' } ->
            "\"" + value.replace("\"", "\"\"") + "\""
        else -> value
    }
}
