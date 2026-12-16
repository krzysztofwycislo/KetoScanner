package app.carbpeek.feature.report.ui.state

import androidx.lifecycle.SavedStateHandle
import kotlin.uuid.Uuid

internal class DraftReportId(private val savedStateHandle: SavedStateHandle) {

    fun getOrCreate(): Uuid =
        savedStateHandle.get<String>(KEY_REPORT_ID)?.let(Uuid::parse)
            ?: Uuid.random().also { savedStateHandle[KEY_REPORT_ID] = it.toString() }

    fun clear() {
        savedStateHandle.remove<String>(KEY_REPORT_ID)
    }

    private companion object {
        const val KEY_REPORT_ID = "reportId"
    }
}
