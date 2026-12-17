package app.carbpeek.server.report

import app.carbpeek.server.config.AppConfig
import app.carbpeek.server.db.PostgresTestDatabase
import app.carbpeek.server.db.generated.app.tables.references.REPORT
import app.carbpeek.server.serverModule
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.junit.BeforeClass
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.Socket
import javax.imageio.ImageIO
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

private const val HOST = "127.0.0.1"
private const val TIMEOUT_MILLIS = 30_000
private const val TIME_TO_NOTICE_A_CLOSED_CONNECTION = 1_000L
private const val CREATED = "HTTP/1.1 201 Created"
private const val TOO_LARGE = "HTTP/1.1 413"
private const val UNAVAILABLE = "HTTP/1.1 503"
private const val BAD_REQUEST = "HTTP/1.1 400"
private const val PARALLEL_UPLOADS = 8
private const val TIME_TO_START_READING = 1_000L

class ReportUploadTest {

    private val id = Uuid.random()
    private val front = createJpeg()
    private val nutrition = createJpeg()
    private val start = formStart(id)
    private val form = form(id)

    @BeforeTest
    fun setUp() =
        runBlocking {
            PostgresTestDatabase.clean()
        }

    @Test
    fun `when the same report is sent twice then one row and its photos are stored`() {
        val answers = List(2) { send(body = form) }

        assertEquals(expected = listOf(CREATED, CREATED), actual = answers)
        assertEquals(expected = listOf(listOf("front", "nutrition", "ingredients")), actual = storedPhotoNames())
        assertEquals(expected = 3, actual = S3MockTestStorage.keys("reports/$id/").size)
        assertContentEquals(expected = front, actual = S3MockTestStorage.read("reports/$id/front.jpg"))
        assertContentEquals(expected = nutrition, actual = S3MockTestStorage.read("reports/$id/nutrition.jpg"))
    }

    @Test
    fun `when the connection breaks during the upload then nothing is stored and the next try is complete`() {
        listOf(start.size, start.size - 1, form.size - front.size / 2, form.size - 1).forEach { sent ->
            sendAndClose(body = form, sent = sent)
            Thread.sleep(TIME_TO_NOTICE_A_CLOSED_CONNECTION)

            assertEquals(expected = emptyList(), actual = storedPhotoNames(), message = "$sent of ${form.size} bytes")
        }

        assertEquals(expected = CREATED, actual = send(body = form))
        assertEquals(expected = listOf(listOf("front", "nutrition", "ingredients")), actual = storedPhotoNames())
    }

    @Test
    fun `when a too large body is announced then it is refused before it is sent`() {
        val answer = send(body = ByteArray(0), declaredLength = 100_000_000)

        assertEquals(expected = TOO_LARGE, actual = answer.take(TOO_LARGE.length))
    }

    @Test
    fun `when eight uploads stall then the ninth is refused until the time limit ends them`() {
        val stalled = List(PARALLEL_UPLOADS) { Socket(HOST, port).apply { soTimeout = TIMEOUT_MILLIS } }
        try {
            stalled.forEach { it.getOutputStream().write(headers(form.size) + start) }
            Thread.sleep(TIME_TO_START_READING)

            assertEquals(expected = UNAVAILABLE, actual = send(body = form).take(UNAVAILABLE.length))
            stalled.forEach { socket ->
                val answer = socket.getInputStream().bufferedReader().readLine()
                assertEquals(expected = BAD_REQUEST, actual = answer.take(BAD_REQUEST.length))
            }
            assertEquals(expected = emptyList(), actual = storedPhotoNames())
            assertEquals(expected = CREATED, actual = send(body = form))
        } finally {
            stalled.forEach(Socket::close)
        }
    }

    @Test
    fun `when the space is used up then only a known report succeeds until an old one is deleted`() {
        val newId = Uuid.random()
        val newForm = form(newId)
        assertEquals(expected = CREATED, actual = send(body = form))
        useAllSpace()

        assertEquals(expected = UNAVAILABLE, actual = send(body = newForm).take(UNAVAILABLE.length))
        assertEquals(expected = 1, actual = storedPhotoNames().size)
        assertEquals(expected = emptyList(), actual = S3MockTestStorage.keys("reports/$newId/"))
        assertEquals(expected = CREATED, actual = send(body = form))

        runBlocking { PostgresTestDatabase.clean() }
        assertEquals(expected = CREATED, actual = send(body = newForm))
    }

    private fun useAllSpace() {
        runBlocking {
            PostgresTestDatabase.database.transaction {
                update(REPORT).set(REPORT.PHOTO_BYTES, S3MockTestStorage.config.maxStoredPhotoBytes).execute()
            }
        }
    }

    private fun form(id: Uuid): ByteArray =
        formStart(id) + photoPart(name = "ingredients", bytes = front) + "--cut--\r\n".toByteArray()

    private fun formStart(id: Uuid): ByteArray =
        textPart("""{"type":"MISSING_PRODUCT","id":"$id","barcode":"3017620422003"}""") +
            photoPart(name = "front", bytes = front) +
            photoPart(name = "nutrition", bytes = nutrition)

    private fun send(
        body: ByteArray,
        declaredLength: Int = body.size,
    ): String =
        connect { socket ->
            socket.getOutputStream().write(headers(declaredLength) + body)
            socket.getOutputStream().flush()
            socket.getInputStream().bufferedReader().readLine()
        }

    private fun sendAndClose(
        body: ByteArray,
        sent: Int,
    ) = connect { socket ->
        socket.getOutputStream().write(headers(body.size) + body.copyOf(sent))
        socket.getOutputStream().flush()
    }

    private fun <T> connect(block: (Socket) -> T): T =
        Socket(HOST, port).use { socket ->
            socket.soTimeout = TIMEOUT_MILLIS
            block(socket)
        }

    private fun headers(length: Int): ByteArray =
        listOf(
            "POST /v1/reports HTTP/1.1",
            "Host: $HOST",
            "X-Install-Id: ${Uuid.random()}",
            "Content-Type: multipart/form-data; boundary=cut",
            "Content-Length: $length",
            "",
            "",
        ).joinToString(separator = "\r\n").toByteArray()

    private fun textPart(json: String): ByteArray =
        "--cut\r\nContent-Disposition: form-data; name=report\r\n\r\n$json\r\n".toByteArray()

    private fun photoPart(
        name: String,
        bytes: ByteArray,
    ): ByteArray =
        (
            "--cut\r\nContent-Disposition: form-data; name=$name; filename=$name.jpg\r\n" +
                "Content-Length: ${bytes.size}\r\n\r\n"
        ).toByteArray() + bytes + "\r\n".toByteArray()

    private fun createJpeg(): ByteArray =
        ByteArrayOutputStream().use { output ->
            ImageIO.write(BufferedImage(300, 400, BufferedImage.TYPE_INT_RGB), "jpg", output)
            output.toByteArray()
        }

    private fun storedPhotoNames(): List<List<String?>> =
        runBlocking {
            PostgresTestDatabase.database.transaction {
                selectFrom(REPORT).fetch().map { it.photos.orEmpty().toList() }
            }
        }

    companion object {
        private val server by lazy {
            embeddedServer(factory = Netty, port = 0, host = HOST) { serverModule(createConfig()) }
        }
        private val port by lazy { runBlocking { server.engine.resolvedConnectors().first().port } }

        @BeforeClass
        @JvmStatic
        fun startServer() {
            server.start(wait = false)
        }

        @AfterClass
        @JvmStatic
        fun stopServer() {
            server.stop()
        }

        private fun createConfig(): AppConfig =
            AppConfig.fromEnvironment(emptyMap()).copy(
                database = PostgresTestDatabase.config,
                report = S3MockTestStorage.config,
            )
    }
}
