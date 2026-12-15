package app.carbpeek.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class BarcodeTest {

    @Test
    fun `when two barcodes have the same value then they are equal`() {
        assertEquals(Barcode(EAN), Barcode(EAN))
    }

    @Test
    fun `when barcode is created then value round-trips`() {
        assertEquals(EAN, Barcode(EAN).value)
    }

    @Test
    fun `when leading zeros are missing or extra then the barcode gets 8 or 13 digits`() {
        val cases = mapOf(
            "4963406" to "04963406",
            "04963406" to "04963406",
            "049000042566" to "0049000042566",
            "0049000042566" to "0049000042566",
            "00049000042566" to "0049000042566",
            "000049000042566" to "0049000042566",
            "0000049634067" to "49634067",
            "000000004963406" to "04963406",
            "3017620422003" to "3017620422003",
            "03017620422003" to "3017620422003",
            "2000000000008" to "2000000000008",
            "1" to "00000001",
        )

        cases.forEach { (entered, expected) ->
            assertEquals(
                expected = Barcode(expected),
                actual = Barcode(entered).normalized(),
                message = "entered: $entered",
            )
        }
    }

    @Test
    fun `when there are other characters between the digits then only the digits count`() {
        val cases = mapOf(
            "0 49000 02891 1" to "0049000028911",
            "0-49000-02891-1" to "0049000028911",
            "049000028911x" to "0049000028911",
            "0496 3406" to "04963406",
            " 04963406" to "04963406",
            "04963406\n" to "04963406",
            "-4963406" to "04963406",
            "49634O6" to "00496346",
        )

        cases.forEach { (entered, expected) ->
            assertEquals(
                expected = Barcode(expected),
                actual = Barcode(entered).normalized(),
                message = "entered: $entered",
            )
        }
    }

    @Test
    fun `when 14 or more digits remain then they are kept`() {
        listOf("13017620422000", "301762042200312").forEach { value ->
            assertEquals(expected = Barcode(value), actual = Barcode(value).normalized())
        }
    }

    @Test
    fun `when a normalized barcode is normalized again then it stays the same`() {
        listOf("04963406", "0049000042566", "13017620422000").forEach { value ->
            assertEquals(expected = Barcode(value), actual = Barcode(value).normalized())
        }
    }

    @Test
    fun `when the value has no ASCII digits or only zeros then it stays as it was`() {
        val notBarcodes = listOf(
            "",
            "abc",
            "0",
            "0-0",
            "00000000",
            "٠٤٩٦٣٤٠٦",
            "４９６３４０６７",
        )

        notBarcodes.forEach { value ->
            assertEquals(
                expected = Barcode(value),
                actual = Barcode(value).normalized(),
                message = "value: $value",
            )
        }
    }

    private companion object {
        const val EAN = "5901234123457"
    }
}
