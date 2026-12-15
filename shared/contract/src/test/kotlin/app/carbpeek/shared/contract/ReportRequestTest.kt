package app.carbpeek.shared.contract

import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.uuid.Uuid

class ReportRequestTest {

    private val id = Uuid.parse("3f0d6c1e-8a57-4b1c-9a52-6f1f0e2b7c11")

    private val samples = mapOf(
        "report-issue.json" to IssueReportRequest(
            id = id,
            barcode = "3017620422003",
            reason = ReportReason.RATING,
            details = "The label says 4 g of carbs.",
            expectedRating = ReportRating.NOT_ADVISED,
            dietMode = ReportDietMode.LOW_CARB,
        ),
        "report-issue-minimal.json" to IssueReportRequest(
            id = id,
            barcode = "3017620422003",
            reason = ReportReason.OTHER,
        ),
        "report-missing-product.json" to MissingProductReportRequest(
            id = id,
            barcode = "04963406",
        ),
    )

    @Test
    fun `when a report is encoded then it matches its golden file`() {
        samples.forEach { (file, sample) ->
            val encoded = ApiJson.encodeToString(serializer = ReportRequest.serializer(), value = sample)

            assertEquals(expected = parseJson(readGolden(file)), actual = parseJson(encoded), message = file)
        }
    }

    @Test
    fun `when a golden file is decoded then it gives the sample`() {
        samples.forEach { (file, sample) ->
            assertEquals(expected = sample, actual = decode(readGolden(file)), message = file)
        }
    }

    @Test
    fun `when the reason is unknown then decoding fails`() {
        assertFailsWith<SerializationException> {
            decode("""{"type":"ISSUE","id":"$id","barcode":"3017620422003","reason":"PRICE"}""")
        }
    }

    @Test
    fun `when the type is unknown then decoding fails`() {
        assertFailsWith<SerializationException> {
            decode("""{"type":"PRAISE","id":"$id","barcode":"3017620422003"}""")
        }
    }

    @Test
    fun `when the id is not a UUID then decoding fails`() {
        assertFailsWith<IllegalArgumentException> {
            decode("""{"type":"MISSING_PRODUCT","id":"12","barcode":"3017620422003"}""")
        }
    }

    private fun decode(json: String): ReportRequest =
        ApiJson.decodeFromString(deserializer = ReportRequest.serializer(), string = json)
}
