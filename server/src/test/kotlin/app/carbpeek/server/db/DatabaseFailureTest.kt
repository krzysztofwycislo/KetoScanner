package app.carbpeek.server.db

import app.carbpeek.server.LogRecorder
import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.runBlocking
import org.jooq.exception.DataAccessException
import org.slf4j.LoggerFactory
import java.sql.Connection
import java.sql.SQLException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

private const val SECRET_TEXT = "my secret report text"
private const val SQL_STATE = "57014"

class DatabaseFailureTest {

    private val logger = LoggerFactory.getLogger(DatabaseFailureTest::class.java)
    private val sqlError = SQLException(SECRET_TEXT, SQL_STATE)

    @Test
    fun `when a query fails then it is unavailable and the log has the class and the SQL state only`() {
        listOf(sqlError, DataAccessException(SECRET_TEXT, sqlError)).forEach { error ->
            LogRecorder().use { log ->
                val database = Database(FailingDataSource(error))

                val outcome = runBlocking { database.transactionOutcome(logger) { fetch("select 1") } }

                val text = log.text()
                assertEquals(
                    expected = Outcome.Failure(ServerError.Unavailable(retryAfter = 30.seconds)),
                    actual = outcome,
                )
                assertTrue(
                    actual = "Query failed: ${error::class.java.name}, SQL state $SQL_STATE" in text,
                    message = text,
                )
                assertFalse(actual = SECRET_TEXT in text, message = text)
            }
        }
    }
}

private class FailingDataSource(
    private val error: Exception,
) : HikariDataSource() {
    override fun getConnection(): Connection = throw error
}
