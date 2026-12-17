package app.carbpeek.server.report

import app.carbpeek.server.config.ReportConfig
import app.carbpeek.server.config.Secret
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.utility.DockerImageName
import software.amazon.awssdk.services.s3.S3Client
import kotlin.time.Duration.Companion.seconds

private const val PORT = 9090
private const val BUCKET = "test-bucket"

internal object S3MockTestStorage {
    val config: ReportConfig by lazy {
        val container = startContainer()
        ReportConfig(
            endpoint = "http://${container.host}:${container.getMappedPort(PORT)}",
            bucket = BUCKET,
            accessKey = Secret("test"),
            secretKey = Secret("test"),
            perHourPerIp = 1000,
            perHour = 1000,
            maxStoredPhotoBytes = 50_000_000_000,
            uploadTimeLimit = 3.seconds,
        )
    }

    val client: S3Client by lazy { createS3Client(config) }

    fun read(key: String): ByteArray = client.getObjectAsBytes { it.bucket(BUCKET).key(key) }.asByteArray()

    fun contentType(key: String): String = client.headObject { it.bucket(BUCKET).key(key) }.contentType()

    fun keys(prefix: String): List<String> =
        client.listObjectsV2 { it.bucket(BUCKET).prefix(prefix) }.contents().map { it.key() }

    private fun startContainer(): GenericContainer<*> {
        val image = checkNotNull(System.getProperty("carbpeek.s3MockImage")) { "carbpeek.s3MockImage is not set" }
        return GenericContainer(DockerImageName.parse(image))
            .withExposedPorts(PORT)
            .withEnv("COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS", BUCKET)
            .waitingFor(Wait.forHttp("/favicon.ico").forPort(PORT))
            .apply { start() }
    }
}
