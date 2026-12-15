package app.carbpeek.server.http

private const val MARKER_PREFIX = 0xFF
private const val MARKER_SIZE = 2
private const val LENGTH_SIZE = 2
private const val BYTE_BITS = 8
private const val STUFFED_BYTE = 0x00
private const val START_OF_IMAGE = 0xD8
private const val END_OF_IMAGE = 0xD9
private const val START_OF_SCAN = 0xDA
private const val EXIF_OR_XMP = 0xE1
private const val IPTC = 0xED
private val METADATA_MARKERS = setOf(EXIF_OR_XMP, IPTC)
private val RESTART_MARKERS = 0xD0..0xD7
private val FRAME_MARKERS = 0xC0..0xCF
private val HEADER_MARKERS = 0xDA..0xFE

internal fun isCleanJpeg(bytes: ByteArray): Boolean = JpegCheck(bytes).isClean()

private class JpegCheck(
    private val bytes: ByteArray,
) {
    private var position = 0
    private var hasImageData = false

    fun isClean(): Boolean {
        if (readMarker() != START_OF_IMAGE) {
            return false
        }
        while (true) {
            val marker = readMarker()
            if (marker == END_OF_IMAGE) {
                return hasImageData && position == bytes.size
            }
            if (!isAllowed(marker) || !skipSegment()) {
                return false
            }
            if (marker == START_OF_SCAN) {
                skipImageData()
            }
        }
    }

    private fun isAllowed(marker: Int?): Boolean =
        marker != null && marker !in METADATA_MARKERS && (marker in FRAME_MARKERS || marker in HEADER_MARKERS)

    private fun readMarker(): Int? {
        if (byteAt(position) != MARKER_PREFIX) {
            return null
        }
        while (byteAt(position + 1) == MARKER_PREFIX) {
            position++
        }
        return byteAt(position + 1).also { position += MARKER_SIZE }
    }

    private fun skipSegment(): Boolean {
        val high = byteAt(position) ?: return false
        val low = byteAt(position + 1) ?: return false
        val length = (high shl BYTE_BITS) or low
        position += length
        return length >= LENGTH_SIZE && position <= bytes.size
    }

    private fun skipImageData() {
        hasImageData = true
        while (position < bytes.size && !isMarkerAt(position)) {
            position++
        }
    }

    private fun isMarkerAt(index: Int): Boolean {
        val next = byteAt(index + 1)
        return byteAt(index) == MARKER_PREFIX && next != STUFFED_BYTE && next !in RESTART_MARKERS
    }

    private fun byteAt(index: Int): Int? = bytes.getOrNull(index)?.toUByte()?.toInt()
}
