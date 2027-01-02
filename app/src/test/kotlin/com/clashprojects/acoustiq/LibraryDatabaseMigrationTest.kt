package com.clashprojects.acoustiq

import androidx.sqlite.db.SupportSQLiteDatabase
import com.clashprojects.acoustiq.library.db.LibraryDatabase
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class LibraryDatabaseMigrationTest {

    @Test
    fun migration3To4AddsManualFieldsColumnWithDefaultZero() {
        assertEquals(3, LibraryDatabase.MIGRATION_3_4.startVersion)
        assertEquals(4, LibraryDatabase.MIGRATION_3_4.endVersion)

        val statements = mutableListOf<String>()
        val db = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.size == 1 && args[0] is String) {
                statements.add(args[0] as String)
                return@newProxyInstance Unit
            }
            error("Unexpected call: ${method.name}")
        } as SupportSQLiteDatabase

        LibraryDatabase.MIGRATION_3_4.migrate(db)
        assertEquals(
            listOf("ALTER TABLE track_tag_overrides ADD COLUMN manual_fields INTEGER NOT NULL DEFAULT 0"),
            statements,
        )
    }
}
