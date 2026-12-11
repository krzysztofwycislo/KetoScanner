package app.carbpeek.server.product.importer

import app.carbpeek.server.common.catching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.sql.Connection
import javax.sql.DataSource

private const val LOCK_KEY = 7_107_001L
private const val TRY_LOCK = "select pg_try_advisory_lock(?)"
private const val UNLOCK = "select pg_advisory_unlock(?)"

internal class PostgresImportLock(
    private val dataSource: DataSource,
) : ImportLock {
    override suspend fun <T> withLock(block: suspend () -> T): T {
        val connection = withContext(Dispatchers.IO) { dataSource.connection }
        try {
            return holding(connection = connection, block = block)
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { connection.close() }
        }
    }

    private suspend fun <T> holding(
        connection: Connection,
        block: suspend () -> T,
    ): T {
        if (!connection.callWithKey(TRY_LOCK)) {
            throw ImportBusyException()
        }
        val result = try {
            block()
        } catch (e: Throwable) {
            unlockAfterFailure(connection = connection, failure = e)
            throw e
        }
        unlock(connection)
        return result
    }

    private suspend fun unlockAfterFailure(
        connection: Connection,
        failure: Throwable,
    ) {
        catching(onFailure = { e -> failure.addSuppressed(e) }) { unlock(connection) }
    }

    private suspend fun unlock(connection: Connection) {
        withContext(NonCancellable) { connection.callWithKey(UNLOCK) }
    }
}

private suspend fun Connection.callWithKey(sql: String): Boolean =
    withContext(Dispatchers.IO) {
        prepareStatement(sql).use { statement ->
            statement.setLong(1, LOCK_KEY)
            statement.executeQuery().use { result ->
                result.next()
                result.getBoolean(1)
            }
        }
    }
