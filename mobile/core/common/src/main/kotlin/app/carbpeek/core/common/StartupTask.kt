package app.carbpeek.core.common

fun interface StartupTask {
    suspend fun run()
}
