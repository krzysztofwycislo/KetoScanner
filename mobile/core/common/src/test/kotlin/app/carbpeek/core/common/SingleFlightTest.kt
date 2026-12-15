package app.carbpeek.core.common

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SingleFlightTest {

    private val gate = CompletableDeferred<Unit>()
    private var runs = 0

    @Test
    fun `when two calls share a key then the block runs once and both get its value`() = runTest {
        val flights = createSingleFlight()

        val first = async { flights.run(KEY) { countAfterGate() } }
        val second = async { flights.run(KEY) { countAfterGate() } }
        runCurrent()
        gate.complete(Unit)

        assertEquals(1, first.await())
        assertEquals(1, second.await())
        assertEquals(1, runs)
    }

    @Test
    fun `when the keys differ then one call ends while the other is still running`() = runTest {
        val flights = createSingleFlight()
        val waiting = async { flights.run(KEY) { gate.await() } }
        runCurrent()

        flights.run(OTHER_KEY) { }

        assertTrue(waiting.isActive)
        gate.complete(Unit)
        waiting.await()
    }

    @Test
    fun `when a call ended with a value then the next one runs again`() = runTest {
        val flights = createSingleFlight()

        assertEquals(1, flights.run(KEY) { count() })
        assertEquals(2, flights.run(KEY) { count() })
    }

    @Test
    fun `when the block throws then every waiting caller gets the exception and the next call runs again`() = runTest {
        val flights = createSingleFlight()
        val callers = List(2) {
            async {
                assertFailsWith<IllegalStateException> { flights.run(KEY) { failAfterGate() } }
            }
        }
        runCurrent()
        gate.complete(Unit)

        callers.forEach { assertEquals(FAILURE, it.await().message) }
        assertEquals(1, runs)
        assertEquals(2, flights.run(KEY) { count() })
    }

    @Test
    fun `when the caller that started the work is cancelled then the work ends and a second caller gets its value`() =
        runTest {
            val flights = createSingleFlight()
            val starter = launch { flights.run(KEY) { countAfterGate() } }
            runCurrent()

            starter.cancel()
            runCurrent()
            val second = async { flights.run(KEY) { count() } }
            runCurrent()
            assertTrue(second.isActive)
            gate.complete(Unit)

            assertEquals(1, second.await())
            assertEquals(1, runs)
        }

    @Test
    fun `when the only caller is cancelled then the work still ends`() = runTest {
        val flights = createSingleFlight()
        val caller = launch { flights.run(KEY) { countAfterGate() } }
        runCurrent()

        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(1, runs)
    }

    @Test
    fun `when the work ends before the call has stored it then the next call still runs again`() = runTest {
        val flights = createSingleFlight(UnconfinedTestDispatcher(testScheduler))

        assertEquals(1, flights.run(KEY) { count() })
        assertFailsWith<IllegalStateException> { flights.run(KEY) { error(FAILURE) } }
        assertEquals(2, flights.run(KEY) { count() })
    }

    private fun TestScope.createSingleFlight(
        dispatcher: TestDispatcher = StandardTestDispatcher(testScheduler),
    ) = SingleFlight<String, Any>(CoroutineScope(SupervisorJob() + dispatcher))

    private fun count(): Int = ++runs

    private suspend fun countAfterGate(): Int {
        gate.await()
        return ++runs
    }

    private suspend fun failAfterGate(): Int {
        gate.await()
        runs++
        error(FAILURE)
    }

    private companion object {
        const val KEY = "key"
        const val OTHER_KEY = "other key"
        const val FAILURE = "boom"
    }
}
