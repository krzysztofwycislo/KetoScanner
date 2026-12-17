package app.carbpeek.server.db

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import app.carbpeek.server.common.outcomeOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.exception.DataAccessException
import org.jooq.impl.DSL
import org.slf4j.Logger
import java.sql.SQLException
import javax.sql.DataSource
import kotlin.time.Duration.Companion.seconds

private val RETRY_AFTER = 30.seconds

internal class Database(
    private val dataSource: DataSource,
) {
    suspend fun <T> transaction(block: DSLContext.() -> T): T =
        withContext(Dispatchers.IO) {
            dataSource.connection.use { connection ->
                DSL
                    .using(connection, SQLDialect.POSTGRES)
                    .transactionResult { configuration -> configuration.dsl().block() }
            }
        }

    suspend fun <T> transactionOutcome(
        logger: Logger,
        block: DSLContext.() -> T,
    ): Outcome<T> =
        outcomeOf(
            mapError = { e ->
                logger.warn("Query failed: {}, SQL state {}", e::class.java.name, sqlStateOrNull(e))
                ServerError.Unavailable(retryAfter = RETRY_AFTER)
            },
        ) {
            transaction(block)
        }

    private fun sqlStateOrNull(error: Exception): String? =
        when (error) {
            is DataAccessException -> error.sqlState()
            is SQLException -> error.sqlState
            else -> null
        }
}
