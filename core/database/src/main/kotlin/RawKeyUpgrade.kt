package com.usesecuro.core.database

import android.database.sqlite.SQLiteException
import java.io.File
import net.zetetic.database.DatabaseErrorHandler
import net.zetetic.database.sqlcipher.SQLiteDatabase

/** SQLCipher's raw-key form, `x'<64 hex digits>'`: used as the key directly, with no PBKDF2. */
internal fun rawKeyOf(secret: ByteArray): ByteArray = "x'${secret.toHexString()}'".toByteArray(Charsets.US_ASCII)

/**
 * Re-keys [database], created with [passphrase], to [rawKey]; runs once, before Room opens it.
 * SQLCipher's native library must be loaded. A database that opens with neither key can't be
 * read anyway: it's deleted, and the next sync refills the cache.
 */
internal fun upgradeToRawKey(database: File, passphrase: ByteArray, rawKey: ByteArray) {
    val legacy = try {
        SQLiteDatabase.openDatabase(database.path, passphrase, null, SQLiteDatabase.OPEN_READWRITE, KeepFile, null)
    } catch (_: SQLiteException) {
        if (!opensWith(database, rawKey)) deleteDatabaseFiles(database)
        return
    }
    legacy.use { db ->
        // Leave WAL first: it checkpoints the log into the main file, so the re-key covers every page.
        // Room turns WAL back on when it opens the database.
        db.rawQuery("PRAGMA journal_mode = DELETE", arrayOf<String>()).use { it.moveToFirst() }
        db.changePassword(rawKey)
    }
}

/** SQLCipher's default handler deletes a database it calls corrupt; a key check must never do that. */
private val KeepFile = DatabaseErrorHandler { _, _ -> }

private fun opensWith(database: File, key: ByteArray): Boolean = try {
    SQLiteDatabase.openDatabase(database.path, key, null, SQLiteDatabase.OPEN_READONLY, KeepFile, null).use { true }
} catch (_: SQLiteException) {
    false
}

private fun deleteDatabaseFiles(database: File) {
    listOf("", "-wal", "-shm", "-journal").forEach { suffix -> File(database.path + suffix).delete() }
}
