package app.carbpeek.server.product.importer

import app.carbpeek.server.db.PostgresTestDatabase
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PostgresImportLockTest {

    private val dataSource = PostgresTestDatabase.dataSource

    @Test
    fun `when a second import asks for the lock while the first holds it then it is refused`() =
        runBlocking {
            val second = PostgresImportLock(dataSource)

            val refused = PostgresImportLock(dataSource).withLock {
                assertFailsWith<ImportBusyException> { second.withLock { "second" } }
            }

            assertEquals(expected = "Another import is running", actual = refused.message)
        }

    @Test
    fun `when the lock is held then another session sees it`() =
        runBlocking {
            val held = PostgresImportLock(dataSource).withLock { advisoryLocks() }

            assertEquals(expected = 1, actual = held)
        }

    @Test
    fun `when the first import has ended then no session holds the lock`() =
        runBlocking {
            val result = PostgresImportLock(dataSource).withLock { "first" }

            assertEquals(expected = "first", actual = result)
            assertEquals(expected = 0, actual = advisoryLocks())
        }

    @Test
    fun `when the import throws then the exception reaches the caller and no session holds the lock`() =
        runBlocking {
            val failure = IOException("Open Food Facts dump answered HTTP 429")

            val thrown = assertFailsWith<IOException> {
                PostgresImportLock(dataSource).withLock { throw failure }
            }

            assertEquals(expected = failure, actual = thrown)
            assertEquals(expected = 0, actual = advisoryLocks())
        }

    private fun advisoryLocks(): Int =
        dataSource.connection.use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery("select count(*) from pg_locks where locktype = 'advisory'").use { result ->
                    result.next()
                    result.getInt(1)
                }
            }
        }
}
