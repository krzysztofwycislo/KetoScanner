package app.carbpeek.server.product

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import app.carbpeek.server.common.outcomeOf
import app.carbpeek.server.db.Database
import app.carbpeek.server.db.generated.products.tables.references.PRODUCT
import app.carbpeek.server.db.generated.products.tables.references.PRODUCT_MISSING
import app.carbpeek.server.db.toOffsetDateTime
import org.jooq.DSLContext
import org.jooq.exception.DataAccessException
import org.slf4j.LoggerFactory
import java.sql.SQLException
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

private val RETRY_AFTER = 30.seconds

internal class JooqProductRepository(
    private val database: Database,
) : ProductRepository {
    private val logger = LoggerFactory.getLogger(JooqProductRepository::class.java)

    override suspend fun find(barcode: String): Outcome<StoredLookup?> =
        transaction {
            findProduct(barcode) ?: findMissing(barcode)
        }

    override suspend fun saveFound(
        product: Product,
        fetchedAt: Instant,
    ): Outcome<Unit> =
        transaction {
            val record = product.toRecord(fetchedAt)
            insertInto(PRODUCT)
                .set(record)
                .onConflict(PRODUCT.BARCODE)
                .doUpdate()
                .set(record)
                .execute()
            deleteFrom(PRODUCT_MISSING)
                .where(PRODUCT_MISSING.BARCODE.eq(product.barcode))
                .execute()
        }

    override suspend fun saveMissing(
        barcode: String,
        checkedAt: Instant,
    ): Outcome<Unit> =
        transaction {
            insertInto(PRODUCT_MISSING)
                .set(PRODUCT_MISSING.BARCODE, barcode)
                .set(PRODUCT_MISSING.CHECKED_AT, checkedAt.toOffsetDateTime())
                .onConflict(PRODUCT_MISSING.BARCODE)
                .doUpdate()
                .set(PRODUCT_MISSING.CHECKED_AT, checkedAt.toOffsetDateTime())
                .execute()
            deleteFrom(PRODUCT)
                .where(PRODUCT.BARCODE.eq(barcode))
                .execute()
        }

    private suspend fun <T> transaction(block: DSLContext.() -> T): Outcome<T> =
        outcomeOf(
            mapError = { e ->
                logger.warn(
                    "Product query failed: {}, SQL state {}",
                    e::class.java.name,
                    e.sqlStateOrNull(),
                )
                ServerError.Unavailable(retryAfter = RETRY_AFTER)
            },
        ) {
            database.transaction(block)
        }
}

private fun Exception.sqlStateOrNull(): String? =
    when (this) {
        is DataAccessException -> sqlState()
        is SQLException -> sqlState
        else -> null
    }

private fun DSLContext.findProduct(barcode: String): StoredLookup? =
    fetchOne(PRODUCT, PRODUCT.BARCODE.eq(barcode))?.let { record ->
        StoredLookup.Found(
            product = record.toProduct(),
            fetchedAt = checkNotNull(record.fetchedAt).toInstant().toKotlinInstant(),
            isImported = record.importedAt != null,
        )
    }

private fun DSLContext.findMissing(barcode: String): StoredLookup? =
    fetchOne(PRODUCT_MISSING, PRODUCT_MISSING.BARCODE.eq(barcode))?.let { record ->
        StoredLookup.Missing(checkedAt = checkNotNull(record.checkedAt).toInstant().toKotlinInstant())
    }
