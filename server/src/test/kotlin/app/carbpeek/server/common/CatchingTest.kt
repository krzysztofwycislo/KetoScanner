package app.carbpeek.server.common

import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class CatchingTest {
    @Test
    fun `when the block succeeds then its value is returned`() {
        val result = catching(onFailure = { -1 }) { 42 }

        assertEquals(expected = 42, actual = result)
    }

    @Test
    fun `when the block fails then onFailure gets the exception and gives the result`() {
        val failure = IllegalStateException("broken")
        val received = mutableListOf<Exception>()

        val result = catching(
            onFailure = { e ->
                received += e
                -1
            },
        ) {
            throw failure
        }

        assertEquals(expected = -1, actual = result)
        assertEquals(expected = listOf<Exception>(failure), actual = received)
    }

    @Test
    fun `when the block is cancelled then the cancellation is rethrown and onFailure is not called`() {
        var failureHandled = false

        assertFailsWith<CancellationException> {
            catching(onFailure = { failureHandled = true }) {
                throw CancellationException("cancelled")
            }
        }

        assertFalse(failureHandled)
    }
}
