package app.carbpeek.server.report

import app.carbpeek.server.config.ReportConfig
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3Configuration
import java.net.URI
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

private const val REGION = "auto"
private val CALL_TIMEOUT = 8.seconds

internal fun createS3Client(config: ReportConfig): S3Client =
    S3Client
        .builder()
        .endpointOverride(URI.create(config.endpoint))
        .region(Region.of(REGION))
        .credentialsProvider(
            StaticCredentialsProvider.create(
                AwsBasicCredentials.create(config.accessKey.value, config.secretKey.value),
            ),
        ).serviceConfiguration(
            S3Configuration
                .builder()
                .pathStyleAccessEnabled(true)
                .chunkedEncodingEnabled(false)
                .build(),
        ).requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
        .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
        .httpClientBuilder(UrlConnectionHttpClient.builder().socketTimeout(CALL_TIMEOUT.toJavaDuration()))
        .overrideConfiguration { it.apiCallTimeout(CALL_TIMEOUT.toJavaDuration()) }
        .build()
