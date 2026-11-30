package app.carbpeek.server.common

import kotlin.coroutines.cancellation.CancellationException

internal inline fun <T> catching(
    onFailure: (Exception) -> T,
    block: () -> T,
): T =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onFailure(e)
    }
