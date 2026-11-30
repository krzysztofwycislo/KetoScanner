package app.carbpeek.server.product.importer

import app.carbpeek.server.db.Database
import app.carbpeek.server.db.generated.products.tables.records.ProductRecord
import app.carbpeek.server.db.generated.products.tables.references.IMPORT_RUN
import app.carbpeek.server.db.generated.products.tables.references.PRODUCT
import app.carbpeek.server.db.generated.products.tables.references.PRODUCT_MISSING
import app.carbpeek.server.product.toOffsetDateTime
import app.carbpeek.server.product.toRecord
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL.any
import org.jooq.impl.DSL.excluded
import kotlin.time.Instant

internal class JooqImportRepository(
    private val database: Database,
) : ImportRepository {
    private val updatedOnConflict: Map<Field<*>, Field<*>> =
        PRODUCT
            .fields()
            .filter { it != PRODUCT.BARCODE && it != PRODUCT.CREATED_AT }
            .associateWith { excluded(it) }

    private val storedIsNotNewer: Condition =
        PRODUCT.SOURCE_MODIFIED_AT.isNull.or(
            excluded(PRODUCT.SOURCE_MODIFIED_AT).ge(PRODUCT.SOURCE_MODIFIED_AT),
        )

    override suspend fun startRun(
        kind: ImportKind,
        source: String,
        startedAt: Instant,
    ): Long =
        database.transaction {
            val id = insertInto(IMPORT_RUN)
                .set(IMPORT_RUN.KIND, kind.name)
                .set(IMPORT_RUN.SOURCE, source)
                .set(IMPORT_RUN.STATUS, ImportRunStatus.RUNNING.name)
                .set(IMPORT_RUN.STARTED_AT, startedAt.toOffsetDateTime())
                .returningResult(IMPORT_RUN.ID)
                .fetchOne()
                ?.value1()
            checkNotNull(id)
        }

    override suspend fun findKnown(barcodes: Collection<String>): Set<String> {
        val asked = barcodes.toTypedArray()
        return database.transaction {
            select(PRODUCT.BARCODE)
                .from(PRODUCT)
                .where(PRODUCT.BARCODE.eq(any(*asked)))
                .unionAll(
                    select(PRODUCT_MISSING.BARCODE)
                        .from(PRODUCT_MISSING)
                        .where(PRODUCT_MISSING.BARCODE.eq(any(*asked))),
                ).fetch { it.value1() }
                .filterNotNull()
                .toSet()
        }
    }

    override suspend fun save(
        products: List<ImportedProduct>,
        importedAt: Instant,
    ): Int {
        if (products.isEmpty()) {
            return 0
        }
        return database.transaction {
            upsertNotOlder(products.map { it.toRecord(importedAt) })
                .also { forgetMissing(products.map { it.product.barcode }) }
        }
    }

    private fun DSLContext.upsertNotOlder(records: List<ProductRecord>): Int =
        records
            .drop(1)
            .fold(insertInto(PRODUCT).set(records.first())) { insert, record -> insert.newRecord().set(record) }
            .onConflict(PRODUCT.BARCODE)
            .doUpdate()
            .set(updatedOnConflict)
            .where(storedIsNotNewer)
            .execute()

    private fun DSLContext.forgetMissing(barcodes: List<String>) {
        deleteFrom(PRODUCT_MISSING)
            .where(PRODUCT_MISSING.BARCODE.eq(any(*barcodes.toTypedArray())))
            .execute()
    }

    override suspend fun finishSucceeded(
        runId: Long,
        result: ImportRunResult,
    ) {
        finish(runId = runId, result = result, status = ImportRunStatus.SUCCEEDED, failure = null)
    }

    override suspend fun finishFailed(
        runId: Long,
        result: ImportRunResult,
        failure: String,
    ) {
        finish(runId = runId, result = result, status = ImportRunStatus.FAILED, failure = failure)
    }

    private suspend fun finish(
        runId: Long,
        result: ImportRunResult,
        status: ImportRunStatus,
        failure: String?,
    ) {
        val counts = result.counts
        database.transaction {
            update(IMPORT_RUN)
                .set(IMPORT_RUN.STATUS, status.name)
                .set(IMPORT_RUN.FINISHED_AT, result.finishedAt.toOffsetDateTime())
                .set(IMPORT_RUN.SOURCE_VERSION, result.version)
                .set(IMPORT_RUN.FAILURE, failure)
                .set(IMPORT_RUN.LINES_READ, counts.linesRead)
                .set(IMPORT_RUN.MALFORMED, counts.malformed)
                .set(IMPORT_RUN.NOT_FOOD, counts.notFood)
                .set(IMPORT_RUN.INVALID_BARCODE, counts.invalidBarcode)
                .set(IMPORT_RUN.OUTSIDE_MARKET, counts.outsideMarket)
                .set(IMPORT_RUN.DUPLICATES, counts.duplicates)
                .set(IMPORT_RUN.SELECTED, counts.selected)
                .set(IMPORT_RUN.SELECTED_WITH_MACROS, counts.selectedWithMacros)
                .set(IMPORT_RUN.SAVED, counts.saved)
                .where(IMPORT_RUN.ID.eq(runId))
                .execute()
        }
    }
}

private fun ImportedProduct.toRecord(importedAt: Instant): ProductRecord =
    product.toRecord(fetchedAt = importedAt).apply {
        this.importedAt = importedAt.toOffsetDateTime()
        this.sourceModifiedAt = this@toRecord.sourceModifiedAt?.toOffsetDateTime()
    }
