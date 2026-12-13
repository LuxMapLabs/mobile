package com.luxmap.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// The tested migrations run as they are; every other step up to DATABASE_VERSION is a no-op, so a later migration
// that also reshapes the tested table must be passed in too.
internal fun chainToLatest(vararg tested: Migration): Array<Migration> {
    val start = tested.minOf { it.startVersion }
    val covered = tested.flatMap { (it.startVersion until it.endVersion).toList() }.toSet()
    val untouched =
        (start until DATABASE_VERSION).filter { it !in covered }.map { version ->
            object : Migration(version, version + 1) {
                override fun migrate(db: SupportSQLiteDatabase) = Unit
            }
        }
    return (tested.toList() + untouched).toTypedArray()
}
