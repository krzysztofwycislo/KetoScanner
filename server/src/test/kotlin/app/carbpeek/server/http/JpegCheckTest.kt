package app.carbpeek.server.http

import app.carbpeek.server.report.TEST_JPEG
import app.carbpeek.server.report.createJpeg
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JpegCheckTest {

    private val startOfImage = bytesOf(0xFF, 0xD8)
    private val afterStart = TEST_JPEG.drop(startOfImage.size).toByteArray()

    @Test
    fun `when a JPEG has no metadata then it is clean`() {
        assertTrue(isCleanJpeg(TEST_JPEG))
        assertTrue(isCleanJpeg(createJpeg(size = 100_000)))
    }

    @Test
    fun `when a JPEG has another application segment or fill bytes then it is clean`() {
        assertTrue(isCleanJpeg(withSegment(marker = 0xE2, content = "ICC_PROFILE")))
        assertTrue(isCleanJpeg(startOfImage + bytesOf(0xFF, 0xFF) + afterStart))
    }

    @Test
    fun `when a JPEG has an EXIF or XMP block then it is refused`() {
        assertFalse(isCleanJpeg(withSegment(marker = 0xE1, content = "Exif")))
        assertFalse(isCleanJpeg(withSegment(marker = 0xE1, content = "http://ns.adobe.com/xap/1.0/")))
    }

    @Test
    fun `when a JPEG has an IPTC block then it is refused`() {
        assertFalse(isCleanJpeg(withSegment(marker = 0xED, content = "Photoshop 3.0")))
    }

    @Test
    fun `when a JPEG has a comment then it is clean`() {
        assertTrue(isCleanJpeg(withSegment(marker = 0xFE, content = "made by a camera")))
    }

    @Test
    fun `when a second image with EXIF follows the first then it is refused`() {
        assertFalse(isCleanJpeg(TEST_JPEG + withSegment(marker = 0xE1, content = "Exif")))
    }

    @Test
    fun `when an EXIF block follows the image data then it is refused`() {
        val withoutEnd = TEST_JPEG.dropLast(2).toByteArray()

        assertFalse(isCleanJpeg(withoutEnd + segment(marker = 0xE1, content = "Exif") + bytesOf(0xFF, 0xD9)))
    }

    @Test
    fun `when the file is cut anywhere then it is refused`() {
        TEST_JPEG.indices.forEach { size ->
            assertFalse(actual = isCleanJpeg(TEST_JPEG.copyOf(size)), message = "first $size bytes")
        }
    }

    @Test
    fun `when the file is no JPEG then it is refused`() {
        val files = listOf(
            "GIF89a".toByteArray(),
            bytesOf(0x89, 0x50, 0x4E, 0x47),
            bytesOf(0xFF, 0xD8, 0xFF, 0xD9),
            startOfImage + bytesOf(0xFF, 0xE0, 0x00, 0x01) + afterStart,
            startOfImage + bytesOf(0xFF, 0x01) + afterStart,
            startOfImage + startOfImage + afterStart,
        )

        files.forEachIndexed { index, file ->
            assertFalse(actual = isCleanJpeg(file), message = "file $index")
        }
    }

    private fun withSegment(
        marker: Int,
        content: String,
    ): ByteArray = startOfImage + segment(marker = marker, content = content) + afterStart

    private fun segment(
        marker: Int,
        content: String,
    ): ByteArray = bytesOf(0xFF, marker, 0x00, content.length + 2) + content.toByteArray()

    private fun bytesOf(vararg values: Int): ByteArray = values.map(Int::toByte).toByteArray()
}
