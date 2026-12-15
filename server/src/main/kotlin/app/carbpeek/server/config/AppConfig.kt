package app.carbpeek.server.config

import kotlin.time.Duration

data class AppConfig(
    val port: Int,
    val environment: Environment,
    val database: DatabaseConfig,
    val meta: MetaConfig,
    val product: ProductConfig,
    val http: HttpConfig,
    val productImport: ProductImportConfig,
    val report: ReportConfig,
) {
    companion object {
        fun fromEnvironment(env: Map<String, String>): AppConfig = EnvironmentReader(env).read()
    }
}

enum class Environment {
    DEV,
    STAGING,
    PROD,
}

data class DatabaseConfig(
    val url: String,
    val user: String,
    val password: String,
    val poolSize: Int,
) {
    override fun toString(): String = "DatabaseConfig(url=$url, user=$user, password=***, poolSize=$poolSize)"
}

data class MetaConfig(
    val serverVersion: String,
    val minSupportedVersionCode: Int,
)

data class ProductConfig(
    val freshFor: Duration,
    val notFoundFreshFor: Duration,
    val offRequestsPerMinute: Int,
)

data class ProductImportConfig(
    val dumpUrl: String,
    val dailyIndexUrl: String,
)

data class ReportConfig(
    val endpoint: String,
    val bucket: String,
    val accessKey: String,
    val secretKey: String,
    val perHourPerIp: Int,
    val perHour: Int,
    val uploadTimeLimit: Duration,
) {
    override fun toString(): String =
        "ReportConfig(endpoint=$endpoint, bucket=$bucket, accessKey=***, secretKey=***, " +
            "perHourPerIp=$perHourPerIp, perHour=$perHour, uploadTimeLimit=$uploadTimeLimit)"
}

data class HttpConfig(
    val productRequestsPerMinutePerIp: Int,
    val behindCloudflare: Boolean,
)
