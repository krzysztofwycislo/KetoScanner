package app.carbpeek.server.config

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

class AppConfigTest {

    @Test
    fun `when the environment is empty then dev defaults are used`() {
        val config = AppConfig.fromEnvironment(emptyMap())

        assertEquals(
            expected = AppConfig(
                port = 8080,
                environment = Environment.DEV,
                database = DatabaseConfig(
                    url = "jdbc:postgresql://localhost:5432/carbpeek",
                    user = "carbpeek",
                    password = "carbpeek",
                    poolSize = 10,
                ),
                meta = MetaConfig(serverVersion = "dev", minSupportedVersionCode = 0),
                product = ProductConfig(
                    freshFor = 7.days,
                    notFoundFreshFor = 1.days,
                    offRequestsPerMinute = 10,
                ),
                http = HttpConfig(productRequestsPerMinutePerIp = 60, behindCloudflare = false),
                productImport = ProductImportConfig(
                    dumpUrl = "https://static.openfoodfacts.org/data/openfoodfacts-products.jsonl.gz",
                    dailyIndexUrl = "https://static.openfoodfacts.org/data/delta/index.txt",
                ),
                report = ReportConfig(
                    endpoint = "http://localhost:9090",
                    bucket = "dev-report-photos",
                    accessKey = "dev",
                    secretKey = "dev",
                    perHourPerIp = 20,
                    perHour = 200,
                    uploadTimeLimit = 120.seconds,
                ),
            ),
            actual = config,
        )
    }

    @Test
    fun `when every variable is set then all values are read`() {
        val env = mapOf(
            "PORT" to "9000",
            "ENVIRONMENT" to "prod",
            "DB_URL" to "jdbc:postgresql://db:5432/prod",
            "DB_USER" to "server",
            "DB_PASSWORD" to "s3cret",
            "DB_POOL_SIZE" to "4",
            "MIN_SUPPORTED_VERSION_CODE" to "12",
            "SERVER_VERSION" to "1.2.3",
            "PRODUCT_FRESH_HOURS" to "48",
            "PRODUCT_NOT_FOUND_HOURS" to "6",
            "OFF_REQUESTS_PER_MINUTE" to "5",
            "PRODUCT_REQUESTS_PER_MINUTE_PER_IP" to "30",
            "BEHIND_CLOUDFLARE" to "true",
            "OFF_DUMP_URL" to "https://mirror.example.org/products.jsonl.gz",
            "OFF_DAILY_INDEX_URL" to "https://mirror.example.org/delta/index.txt",
            "REPORT_PHOTOS_ENDPOINT" to "https://storage.example.org",
            "REPORT_PHOTOS_BUCKET" to "photos",
            "REPORT_PHOTOS_ACCESS_KEY" to "acc3ss",
            "REPORT_PHOTOS_SECRET_KEY" to "s3cret",
            "REPORTS_PER_HOUR_PER_IP" to "3",
            "REPORTS_PER_HOUR" to "40",
        )

        val config = AppConfig.fromEnvironment(env)

        assertEquals(
            expected = AppConfig(
                port = 9000,
                environment = Environment.PROD,
                database = DatabaseConfig(
                    url = "jdbc:postgresql://db:5432/prod",
                    user = "server",
                    password = "s3cret",
                    poolSize = 4,
                ),
                meta = MetaConfig(serverVersion = "1.2.3", minSupportedVersionCode = 12),
                product = ProductConfig(
                    freshFor = 48.hours,
                    notFoundFreshFor = 6.hours,
                    offRequestsPerMinute = 5,
                ),
                http = HttpConfig(productRequestsPerMinutePerIp = 30, behindCloudflare = true),
                productImport = ProductImportConfig(
                    dumpUrl = "https://mirror.example.org/products.jsonl.gz",
                    dailyIndexUrl = "https://mirror.example.org/delta/index.txt",
                ),
                report = ReportConfig(
                    endpoint = "https://storage.example.org",
                    bucket = "photos",
                    accessKey = "acc3ss",
                    secretKey = "s3cret",
                    perHourPerIp = 3,
                    perHour = 40,
                    uploadTimeLimit = 120.seconds,
                ),
            ),
            actual = config,
        )
    }

    @Test
    fun `when prod has no database or storage variables then all of them are named`() {
        val error = assertFailsWith<IllegalStateException> {
            AppConfig.fromEnvironment(mapOf("ENVIRONMENT" to "prod"))
        }

        val message = error.message.orEmpty()
        assertTrue("DB_URL" in message)
        assertTrue("DB_USER" in message)
        assertTrue("DB_PASSWORD" in message)
        assertTrue("REPORT_PHOTOS_ENDPOINT" in message)
        assertTrue("REPORT_PHOTOS_BUCKET" in message)
        assertTrue("REPORT_PHOTOS_ACCESS_KEY" in message)
        assertTrue("REPORT_PHOTOS_SECRET_KEY" in message)
    }

    @Test
    fun `when the environment name is unknown then it fails`() {
        val error = assertFailsWith<IllegalStateException> {
            AppConfig.fromEnvironment(mapOf("ENVIRONMENT" to "qa"))
        }

        assertTrue("ENVIRONMENT" in error.message.orEmpty())
    }

    @Test
    fun `when the port is not a number then it fails`() {
        val error = assertFailsWith<IllegalStateException> {
            AppConfig.fromEnvironment(mapOf("PORT" to "eighty"))
        }

        assertTrue("PORT" in error.message.orEmpty())
    }

    @Test
    fun `when several values are invalid then every problem is named at once`() {
        val error = assertFailsWith<IllegalStateException> {
            AppConfig.fromEnvironment(mapOf("DB_POOL_SIZE" to "many", "MIN_SUPPORTED_VERSION_CODE" to "x"))
        }

        val message = error.message.orEmpty()
        assertTrue("DB_POOL_SIZE" in message)
        assertTrue("MIN_SUPPORTED_VERSION_CODE" in message)
    }

    @Test
    fun `when a product or limit number is not at least 1 then it fails with the name of the variable`() {
        val names = listOf(
            "PRODUCT_FRESH_HOURS",
            "PRODUCT_NOT_FOUND_HOURS",
            "OFF_REQUESTS_PER_MINUTE",
            "PRODUCT_REQUESTS_PER_MINUTE_PER_IP",
            "REPORTS_PER_HOUR_PER_IP",
            "REPORTS_PER_HOUR",
        )

        names.forEach { name ->
            listOf("0", "-1", "many", "1.5").forEach { value ->
                val error = assertFailsWith<IllegalStateException>(message = "$name=$value") {
                    AppConfig.fromEnvironment(mapOf(name to value))
                }

                assertTrue(actual = name in error.message.orEmpty(), message = "$name=$value")
            }
        }
    }

    @Test
    fun `when the Cloudflare setting is not true or false then it fails with the name of the variable`() {
        listOf("yes", "1", "TRUE").forEach { value ->
            val error = assertFailsWith<IllegalStateException>(message = value) {
                AppConfig.fromEnvironment(mapOf("BEHIND_CLOUDFLARE" to value))
            }

            assertTrue(actual = "BEHIND_CLOUDFLARE" in error.message.orEmpty(), message = value)
        }
    }

    @Test
    fun `when the database config is printed then the password is hidden`() {
        val config = DatabaseConfig(
            url = "jdbc:postgresql://db:5432/prod",
            user = "server",
            password = "s3cret",
            poolSize = 4,
        )

        assertFalse("s3cret" in config.toString())
    }

    @Test
    fun `when the report config is printed then both keys are hidden`() {
        val config = ReportConfig(
            endpoint = "https://storage.example.org",
            bucket = "photos",
            accessKey = "acc3ss",
            secretKey = "s3cret",
            perHourPerIp = 20,
            perHour = 200,
            uploadTimeLimit = 120.seconds,
        )

        assertFalse("acc3ss" in config.toString())
        assertFalse("s3cret" in config.toString())
    }
}
