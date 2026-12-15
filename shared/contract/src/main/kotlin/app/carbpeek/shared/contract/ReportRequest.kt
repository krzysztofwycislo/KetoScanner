package app.carbpeek.shared.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

@Serializable
sealed interface ReportRequest {
    val id: Uuid
    val barcode: String
}

@Serializable
@SerialName("ISSUE")
data class IssueReportRequest(
    override val id: Uuid,
    override val barcode: String,
    val reason: ReportReason,
    val details: String? = null,
    val expectedRating: ReportRating? = null,
    val dietMode: ReportDietMode? = null,
) : ReportRequest

@Serializable
@SerialName("MISSING_PRODUCT")
data class MissingProductReportRequest(
    override val id: Uuid,
    override val barcode: String,
) : ReportRequest

@Serializable
enum class ReportReason {
    RATING,
    NUTRITION,
    PRODUCT,
    OTHER,
}

@Serializable
enum class ReportRating {
    GOOD,
    NEUTRAL,
    NOT_ADVISED,
}

@Serializable
enum class ReportDietMode {
    KETO,
    LOW_CARB,
}
