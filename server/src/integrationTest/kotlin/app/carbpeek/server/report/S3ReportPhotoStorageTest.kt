package app.carbpeek.server.report

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import kotlinx.coroutines.runBlocking
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.uuid.Uuid

private const val LARGEST_PHOTO = 4 * 1024 * 1024

class S3ReportPhotoStorageTest {

    private val storage = S3ReportPhotoStorage(client = S3MockTestStorage.client, config = S3MockTestStorage.config)
    private val key = "reports/${Uuid.random()}/front.jpg"

    @Test
    fun `when a photo of the largest size is stored then it reads back the same as a JPEG`() =
        runBlocking {
            val photo = Random.nextBytes(LARGEST_PHOTO)

            val outcome = storage.put(key = key, jpeg = photo)

            assertEquals(expected = Outcome.Success(Unit), actual = outcome)
            assertContentEquals(expected = photo, actual = S3MockTestStorage.read(key))
            assertEquals(expected = "image/jpeg", actual = S3MockTestStorage.contentType(key))
        }

    @Test
    fun `when a photo is stored again then it replaces the first`() =
        runBlocking {
            storage.put(key = key, jpeg = Random.nextBytes(100))
            val second = Random.nextBytes(50)

            storage.put(key = key, jpeg = second)

            assertContentEquals(expected = second, actual = S3MockTestStorage.read(key))
        }

    @Test
    fun `when the bucket does not exist then the storage is unavailable`() =
        runBlocking {
            val config = S3MockTestStorage.config.copy(bucket = "no-such-bucket")

            val outcome = S3ReportPhotoStorage(client = S3MockTestStorage.client, config = config)
                .put(key = key, jpeg = Random.nextBytes(10))

            assertIs<ServerError.Unavailable>(assertIs<Outcome.Failure>(outcome).error)
            Unit
        }
}
