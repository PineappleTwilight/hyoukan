package eu.kanade.tachiyomi.data.database

import android.content.Context
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import exh.log.xLogE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.File

// KMK -->
private const val DEFAULT_DATABASE_NAME = "tachiyomi.db"
private const val BACKUP_DIR_NAME = "database_backup"
private const val MAX_BACKUPS = 3
private const val BACKUP_INTERVAL_MS = 24L * 60 * 60 * 1000

private const val PRAGMA_QUICK_CHECK = "PRAGMA quick_check(1)"

internal enum class IntegrityResult { OK, CORRUPT, FAILED }

/** Maps `PRAGMA quick_check`'s single value to what the startup pass should do about it. */
internal fun integrityResultOf(verdict: String?): IntegrityResult = when (verdict?.lowercase()) {
    "ok" -> IntegrityResult.OK
    null -> IntegrityResult.FAILED
    else -> IntegrityResult.CORRUPT
}

/**
 * Runs [sql] on the app's own connection and returns column 0 of its first row.
 *
 * Top-level and Android-free so it can be asserted against a fake [SqlDriver]; reading `.value`
 * matters because SQLDelight's query result is lazy and a result nobody consumes never runs.
 */
internal fun SqlDriver.queryScalar(sql: String): String? {
    return executeQuery(
        identifier = null,
        sql = sql,
        mapper = { cursor ->
            val hasRow = cursor.next().value
            QueryResult.Value(if (hasRow) cursor.getString(0) else null)
        },
        parameters = 0,
    ).value
}

/** Checks the live database and creates standalone snapshots through the app's own driver. */
class DatabaseMaintenanceManager(
    private val context: Context,
    private val driver: SqlDriver,
    private val databaseName: String = DEFAULT_DATABASE_NAME,
) {

    private val backupDir get() = File(context.filesDir, BACKUP_DIR_NAME)
    private val backupPrefix get() = "$databaseName-snapshot-"

    suspend fun performStartupMaintenance() = withContext(Dispatchers.IO) {
        if (!context.getDatabasePath(databaseName).exists()) return@withContext

        when (integrityResultOf(runCatching { driver.queryScalar(PRAGMA_QUICK_CHECK) }.getOrNull())) {
            IntegrityResult.OK -> refreshBackup()
            // The driver still owns the database and its WAL. Leave both in place for recovery.
            IntegrityResult.CORRUPT -> xLogE("$databaseName failed the integrity check")
            IntegrityResult.FAILED -> Unit
        }
    }

    /** Creates a snapshot on the caller's I/O thread. The caller owns the returned file. */
    internal fun prepareSnapshot(): File? {
        val directory = File(context.cacheDir, "database_export")
        return runCatching {
            check(integrityResultOf(driver.queryScalar(PRAGMA_QUICK_CHECK)) == IntegrityResult.OK) {
                "Database failed the pre-export integrity check"
            }
            createSnapshot(directory)
        }
            .onFailure { xLogE("Failed to snapshot $databaseName for export", it) }
            .getOrNull()
    }

    private fun refreshBackup() {
        val now = System.currentTimeMillis()
        val newest = backups().maxByOrNull { it.name }
        if (newest != null && now - newest.lastModified() < BACKUP_INTERVAL_MS) return

        runCatching {
            val target = File(backupDir, "$backupPrefix$now.db")
            val snapshot = createSnapshot(backupDir)
            try {
                check(snapshot.renameTo(target)) { "Could not publish database backup" }
                backups().sortedByDescending { it.name }.drop(MAX_BACKUPS).forEach { it.delete() }
            } finally {
                snapshot.delete()
            }
        }.onFailure {
            xLogE("Failed to back up $databaseName", it)
        }
    }

    private fun backups(): List<File> = backupDir.listFiles()
        ?.filter { it.isFile && it.name.startsWith(backupPrefix) && it.name.endsWith(".db") }
        .orEmpty()

    private fun createSnapshot(directory: File): File {
        directory.mkdirs()
        val snapshot = File.createTempFile("snapshot-", ".tmp", directory)
        var completed = false
        try {
            val path = snapshot.absolutePath.replace("'", "''")
            driver.execute(null, "VACUUM INTO '$path'", 0).value
            check(snapshot.length() > 0L) { "Database snapshot is empty" }
            if (databaseName != DEFAULT_DATABASE_NAME) {
                val header = ByteArray(16)
                DataInputStream(snapshot.inputStream()).use { it.readFully(header) }
                check(!header.contentEquals("SQLite format 3\u0000".encodeToByteArray())) {
                    "Encrypted database snapshot has a plaintext header"
                }
            }
            completed = true
            return snapshot
        } finally {
            if (!completed) snapshot.delete()
        }
    }
}
// KMK <--
