package app.carbpeek.server.product.importer

import app.carbpeek.server.common.catching
import kotlin.time.Clock

internal class ImportRunRecorder(
    private val repository: ImportRepository,
    private val clock: Clock,
) {
    suspend fun record(
        dump: ProductDump,
        block: suspend (ImportRun) -> Unit,
    ): ImportCounts {
        val run = start(dump)
        catching(
            onFailure = { e ->
                recordFailure(run = run, failure = e)
                throw e
            },
        ) {
            block(run)
        }
        repository.finishSucceeded(runId = run.id, result = resultOf(run))
        return run.counts
    }

    private suspend fun start(dump: ProductDump): ImportRun {
        val startedAt = clock.now()
        val id = repository.startRun(kind = dump.kind, source = dump.source, startedAt = startedAt)
        return ImportRun(id = id, startedAt = startedAt, kind = dump.kind, dumpCoversUntil = dump.coversUntil)
    }

    private suspend fun recordFailure(
        run: ImportRun,
        failure: Exception,
    ) {
        catching(onFailure = { e -> failure.addSuppressed(e) }) {
            repository.finishFailed(runId = run.id, result = resultOf(run), failure = failure::class.java.name)
        }
    }

    private fun resultOf(run: ImportRun): ImportRunResult =
        ImportRunResult(
            finishedAt = clock.now(),
            version = run.version,
            counts = run.counts,
            coveredUntil = run.coveredUntil,
        )
}
