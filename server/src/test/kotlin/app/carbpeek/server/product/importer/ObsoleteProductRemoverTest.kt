package app.carbpeek.server.product.importer

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant

private val coveredUntil = Instant.parse("2026-11-29T06:40:00Z")

class ObsoleteProductRemoverTest {

    private val repository = FakeImportRepository()
    private val remover = ObsoleteProductRemover(repository)

    @Test
    fun `when at most 5 percent are obsolete then they are removed and the selected barcodes are cleared`() =
        runTest {
            repository.imported = 100
            repository.obsolete = 5

            val removed = remover.remove(coveredUntil)

            assertEquals(expected = 5L, actual = removed)
            assertEquals(expected = listOf(coveredUntil), actual = repository.recorded.removals)
            assertEquals(expected = 1, actual = repository.recorded.selectedCleared)
        }

    @Test
    fun `when more than 5 percent are obsolete then the removal is refused and nothing is removed`() =
        runTest {
            repository.imported = 100
            repository.obsolete = 6

            val error = assertFailsWith<IllegalStateException> { remover.remove(coveredUntil) }

            assertEquals(expected = "Refused to remove 6 of 100 imported products", actual = error.message)
            assertEquals(expected = emptyList(), actual = repository.recorded.removals)
            assertEquals(expected = 0, actual = repository.recorded.selectedCleared)
        }

    @Test
    fun `when the run has no coverage then nothing is removed`() =
        runTest {
            repository.obsolete = 1

            val removed = remover.remove(null)

            assertEquals(expected = 0L, actual = removed)
            assertEquals(expected = emptyList(), actual = repository.recorded.removals)
        }
}
