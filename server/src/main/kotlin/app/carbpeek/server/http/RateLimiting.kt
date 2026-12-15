package app.carbpeek.server.http

import app.carbpeek.server.config.HttpConfig
import app.carbpeek.server.config.ReportConfig
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.RateLimitProviderConfig
import io.ktor.server.plugins.ratelimit.RateLimiter
import io.ktor.server.request.header
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private const val CLOUDFLARE_CLIENT_IP = "CF-Connecting-IP"

internal val PRODUCT_RATE_LIMIT = RateLimitName("products")

internal val REPORT_IP_RATE_LIMIT = RateLimitName("reports-per-ip")
internal val REPORT_TOTAL_RATE_LIMIT = RateLimitName("reports-total")

internal fun Application.installRateLimiting(
    http: HttpConfig,
    report: ReportConfig,
) {
    install(RateLimit) {
        register(PRODUCT_RATE_LIMIT) {
            rateLimiter(limit = http.productRequestsPerMinutePerIp, refillPeriod = 1.minutes)
            requestKey { call -> call.clientIp(http) }
            answerRetryAfter()
        }
        register(REPORT_IP_RATE_LIMIT) {
            rateLimiter(limit = report.perHourPerIp, refillPeriod = 1.hours)
            requestKey { call -> call.clientIp(http) }
            answerRetryAfter()
        }
        register(REPORT_TOTAL_RATE_LIMIT) {
            rateLimiter(limit = report.perHour, refillPeriod = 1.hours)
            answerRetryAfter()
        }
    }
}

private fun RateLimitProviderConfig.answerRetryAfter() {
    modifyResponse { call, state ->
        if (state is RateLimiter.State.Exhausted) {
            call.setRetryAfter(state.toWait)
        }
    }
}

private fun ApplicationCall.clientIp(config: HttpConfig): String =
    request
        .header(CLOUDFLARE_CLIENT_IP)
        ?.takeIf { config.behindCloudflare && it.isNotBlank() }
        ?: request.origin.remoteAddress
