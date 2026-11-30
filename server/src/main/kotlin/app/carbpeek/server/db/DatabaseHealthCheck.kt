package app.carbpeek.server.db

import app.carbpeek.server.common.catching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import org.slf4j.LoggerFactory
import javax.sql.DataSource
import kotlin.time.Duration.Companion.seconds

internal interface DatabaseHealthCheck {
    suspend fun isUp(): Boolean
}

internal class JdbcDatabaseHealthCheck(
    private val dataSource: DataSource,
) : DatabaseHealthCheck {
    private val logger = LoggerFactory.getLogger(JdbcDatabaseHealthCheck::class.java)

    override suspend fun isUp(): Boolean =
        catching(
            onFailure = { e ->
                logger.warn("Database health check failed: {}", e::class.java.name)
                false
            },
        ) {
            withTimeoutOrNull(2.seconds) {
                runInterruptible(Dispatchers.IO) {
                    dataSource.connection.use { it.isValid(1) }
                }
            } ?: false
        }
}
