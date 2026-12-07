package com.luxmap.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal fun chainToLatest(vararg tested: Migration): Array<Migration> {
    val end = tested.maxOf { it.endVersion }
    val untouched =
        (end until DATABASE_VERSION).map { version ->
            object : Migration(version, version + 1) {
                override fun migrate(db: SupportSQLiteDatabase) = Unit
            }
        }
    return (tested.toList() + untouched).toTypedArray()
}
