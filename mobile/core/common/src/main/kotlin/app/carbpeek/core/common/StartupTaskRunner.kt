package app.carbpeek.core.common

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class StartupTaskRunner(
    private val tasks: List<StartupTask>,
    private val scope: CoroutineScope,
    private val errorReporter: ErrorReporter,
) {

    fun start() {
        tasks.forEach(::launch)
    }

    private fun launch(task: StartupTask) {
        scope.launch {
            outcomeOf(mapError = AppError::Unknown) { task.run() }
                .onFailure { error -> errorReporter.report(tag = TAG, message = "Startup task failed", error = error) }
        }
    }

    private companion object {
        const val TAG = "StartupTaskRunner"
    }
}
