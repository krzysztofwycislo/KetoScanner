package app.carbpeek.server.config

import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

private const val DEV_DB_URL = "jdbc:postgresql://localhost:5432/carbpeek"
private const val DEV_DB_CREDENTIAL = "carbpeek"
private const val DEV_PHOTOS_ENDPOINT = "http://localhost:9090"
private const val DEV_PHOTOS_BUCKET = "dev-report-photos"
private const val DEV_PHOTOS_CREDENTIAL = "dev"
private val REPORT_UPLOAD_TIME_LIMIT = 120.seconds
private const val BYTES_PER_GB = 1_000_000_000L
private const val OFF_FULL_EXPORT_URL = "https://static.openfoodfacts.org/data/openfoodfacts-products.jsonl.gz"
private const val OFF_DAILY_INDEX_URL = "https://static.openfoodfacts.org/data/delta/index.txt"

internal class EnvironmentReader(
    private val env: Map<String, String>,
) {
    private val problems = mutableListOf<String>()

    fun read(): AppConfig {
        val port = int(name = "PORT", default = 8080)
        val environment = environment()
        val config = AppConfig(
            port = port,
            environment = environment ?: Environment.DEV,
            database = database(isDev = environment == Environment.DEV),
            meta = meta(),
            product = product(),
            http = http(),
            productImport = productImport(),
            report = report(isDev = environment == Environment.DEV),
        )
        check(problems.isEmpty()) { "Invalid server configuration: ${problems.joinToString(separator = "; ")}" }
        return config
    }

    private fun environment(): Environment? {
        val raw = value("ENVIRONMENT") ?: return Environment.DEV
        val environment = Environment.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        if (environment == null) {
            problems += "ENVIRONMENT must be one of dev, staging, prod"
        }
        return environment
    }

    private fun database(isDev: Boolean): DatabaseConfig =
        DatabaseConfig(
            url = connection(name = "DB_URL", devDefault = DEV_DB_URL, isDev = isDev),
            user = connection(name = "DB_USER", devDefault = DEV_DB_CREDENTIAL, isDev = isDev),
            password = Secret(connection(name = "DB_PASSWORD", devDefault = DEV_DB_CREDENTIAL, isDev = isDev)),
            poolSize = int(name = "DB_POOL_SIZE", default = 10),
        )

    private fun meta(): MetaConfig =
        MetaConfig(
            serverVersion = value("SERVER_VERSION") ?: "dev",
            minSupportedVersionCode = int(name = "MIN_SUPPORTED_VERSION_CODE", default = 0),
        )

    private fun product(): ProductConfig =
        ProductConfig(
            freshFor = positiveInt(name = "PRODUCT_FRESH_HOURS", default = 168).hours,
            notFoundFreshFor = positiveInt(name = "PRODUCT_NOT_FOUND_HOURS", default = 24).hours,
            offRequestsPerMinute = positiveInt(name = "OFF_REQUESTS_PER_MINUTE", default = 10),
        )

    private fun http(): HttpConfig =
        HttpConfig(
            productRequestsPerMinutePerIp = positiveInt(name = "PRODUCT_REQUESTS_PER_MINUTE_PER_IP", default = 60),
            behindCloudflare = boolean(name = "BEHIND_CLOUDFLARE", default = false),
        )

    private fun productImport(): ProductImportConfig =
        ProductImportConfig(
            dumpUrl = value("OFF_DUMP_URL") ?: OFF_FULL_EXPORT_URL,
            dailyIndexUrl = value("OFF_DAILY_INDEX_URL") ?: OFF_DAILY_INDEX_URL,
        )

    private fun report(isDev: Boolean): ReportConfig =
        ReportConfig(
            endpoint = connection(name = "REPORT_PHOTOS_ENDPOINT", devDefault = DEV_PHOTOS_ENDPOINT, isDev = isDev),
            bucket = connection(name = "REPORT_PHOTOS_BUCKET", devDefault = DEV_PHOTOS_BUCKET, isDev = isDev),
            accessKey = Secret(
                connection(name = "REPORT_PHOTOS_ACCESS_KEY", devDefault = DEV_PHOTOS_CREDENTIAL, isDev = isDev),
            ),
            secretKey = Secret(
                connection(name = "REPORT_PHOTOS_SECRET_KEY", devDefault = DEV_PHOTOS_CREDENTIAL, isDev = isDev),
            ),
            perHourPerIp = positiveInt(name = "REPORTS_PER_HOUR_PER_IP", default = 10),
            perHour = positiveInt(name = "REPORTS_PER_HOUR", default = 50),
            maxStoredPhotoBytes = positiveInt(name = "REPORT_PHOTOS_MAX_GB", default = 50) * BYTES_PER_GB,
            uploadTimeLimit = REPORT_UPLOAD_TIME_LIMIT,
        )

    private fun connection(
        name: String,
        devDefault: String,
        isDev: Boolean,
    ): String {
        val raw = value(name)
        return when {
            raw != null -> {
                raw
            }

            isDev -> {
                devDefault
            }

            else -> {
                problems += "$name is required"
                ""
            }
        }
    }

    private fun positiveInt(
        name: String,
        default: Int,
    ): Int {
        val number = int(name = name, default = default)
        if (number < 1) {
            problems += "$name must be at least 1"
        }
        return number
    }

    private fun int(
        name: String,
        default: Int,
    ): Int {
        val raw = value(name) ?: return default
        return raw.toIntOrNull() ?: default.also { problems += "$name is not a number" }
    }

    private fun boolean(
        name: String,
        default: Boolean,
    ): Boolean {
        val raw = value(name) ?: return default
        return raw.toBooleanStrictOrNull() ?: default.also { problems += "$name must be true or false" }
    }

    private fun value(name: String): String? = env[name]?.takeIf { it.isNotBlank() }
}
