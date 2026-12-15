package app.carbpeek.shared.contract

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

class ReportResponseTest {

    private val sample = ReportResponse(id = Uuid.parse("3f0d6c1e-8a57-4b1c-9a52-6f1f0e2b7c11"))

    @Test
    fun `when a report response is encoded then it matches the golden file`() {
        val encoded = ApiJson.encodeToString(serializer = ReportResponse.serializer(), value = sample)

        assertEquals(expected = parseJson(readGolden("report-response.json")), actual = parseJson(encoded))
    }

    @Test
    fun `when the golden file is decoded then it gives the sample`() {
        val decoded = ApiJson.decodeFromString(
            deserializer = ReportResponse.serializer(),
            string = readGolden("report-response.json"),
        )

        assertEquals(expected = sample, actual = decoded)
    }
}
