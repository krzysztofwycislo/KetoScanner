package app.carbpeek.core.common

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SingleFlight<K, V>(private val scope: CoroutineScope) {

    private val mutex = Mutex()
    private val running = mutableMapOf<K, Deferred<V>>()

    suspend fun run(key: K, block: suspend () -> V): V {
        val flight = mutex.withLock {
            running.getOrPut(key) { start(key = key, block = block) }
        }
        return flight.await()
    }

    private fun start(key: K, block: suspend () -> V): Deferred<V> =
        scope.async {
            try {
                block()
            } finally {
                mutex.withLock { running.remove(key) }
            }
        }
}
