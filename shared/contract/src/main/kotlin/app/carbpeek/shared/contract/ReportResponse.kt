package app.carbpeek.shared.contract

import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

@Serializable
data class ReportResponse(
    val id: Uuid,
)
