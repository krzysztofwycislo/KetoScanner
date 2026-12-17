package app.carbpeek.server.http

import app.carbpeek.server.common.ServerError
import app.carbpeek.shared.contract.ApiError
import app.carbpeek.shared.contract.ErrorCode
import app.carbpeek.shared.contract.ErrorEnvelope
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.PayloadTooLargeException
import io.ktor.server.plugins.UnsupportedMediaTypeException
import io.ktor.server.plugins.callid.callId
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.header
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.DurationUnit

private const val NO_STORE = "no-store"

internal class ErrorResponseException(
    val error: ServerError,
    override val message: String,
    val cacheControl: String = NO_STORE,
) : Exception(message)

private data class ErrorReply(
    val status: HttpStatusCode,
    val code: ErrorCode,
    val message: String,
    val cacheControl: String = NO_STORE,
)

internal fun Application.installErrorHandling() {
    val logger = log
    install(StatusPages) {
        status(HttpStatusCode.NotFound) { call, status ->
            respondError(
                call = call,
                reply = ErrorReply(
                    status = status,
                    code = ErrorCode.NOT_FOUND,
                    message = "Not found",
                ),
            )
        }
        status(
            HttpStatusCode.MethodNotAllowed,
            HttpStatusCode.NotAcceptable,
            HttpStatusCode.UnsupportedMediaType,
        ) { call, status ->
            respondError(
                call = call,
                reply = ErrorReply(
                    status = status,
                    code = ErrorCode.INVALID_REQUEST,
                    message = "Invalid request",
                ),
            )
        }
        status(HttpStatusCode.TooManyRequests) { call, status ->
            respondError(
                call = call,
                reply = ErrorReply(
                    status = status,
                    code = ErrorCode.RATE_LIMITED,
                    message = "Too many requests",
                ),
            )
        }
        exception<ErrorResponseException> { call, cause ->
            respondError(call = call, cause = cause)
        }
        exception<BadRequestException> { call, _ ->
            respondError(
                call = call,
                reply = ErrorReply(
                    status = HttpStatusCode.BadRequest,
                    code = ErrorCode.INVALID_REQUEST,
                    message = "Invalid request",
                ),
            )
        }
        exception<UnsupportedMediaTypeException> { call, _ ->
            respondError(
                call = call,
                reply = ErrorReply(
                    status = HttpStatusCode.UnsupportedMediaType,
                    code = ErrorCode.INVALID_REQUEST,
                    message = "Invalid request",
                ),
            )
        }
        exception<PayloadTooLargeException> { call, _ ->
            respondError(
                call = call,
                reply = ErrorReply(
                    status = HttpStatusCode.PayloadTooLarge,
                    code = ErrorCode.PAYLOAD_TOO_LARGE,
                    message = "Payload too large",
                ),
            )
        }
        exception<UpgradeRequiredException> { call, _ ->
            respondError(
                call = call,
                reply = ErrorReply(
                    status = HttpStatusCode.UpgradeRequired,
                    code = ErrorCode.UPGRADE_REQUIRED,
                    message = "Upgrade required",
                ),
            )
        }
        exception<Throwable> { call, cause ->
            logger.error("Unhandled exception", cause)
            respondError(
                call = call,
                reply = ErrorReply(
                    status = HttpStatusCode.InternalServerError,
                    code = ErrorCode.INTERNAL,
                    message = "Internal error",
                ),
            )
        }
    }
}

internal fun setRetryAfter(
    call: ApplicationCall,
    wait: Duration,
) {
    val seconds = ceil(wait.toDouble(DurationUnit.SECONDS)).toLong().coerceAtLeast(1)
    call.response.header(name = HttpHeaders.RetryAfter, value = seconds)
}

private suspend fun respondError(
    call: ApplicationCall,
    cause: ErrorResponseException,
) {
    val error = cause.error
    if (error is ServerError.Unavailable) {
        setRetryAfter(call = call, wait = error.retryAfter)
    }
    respondError(
        call = call,
        reply = ErrorReply(
            status = when (error) {
                ServerError.NotFound -> HttpStatusCode.NotFound
                ServerError.InvalidRequest -> HttpStatusCode.BadRequest
                is ServerError.Unavailable -> HttpStatusCode.ServiceUnavailable
                ServerError.Internal -> HttpStatusCode.InternalServerError
            },
            code = when (error) {
                ServerError.NotFound -> ErrorCode.NOT_FOUND
                ServerError.InvalidRequest -> ErrorCode.INVALID_REQUEST
                is ServerError.Unavailable -> ErrorCode.UNAVAILABLE
                ServerError.Internal -> ErrorCode.INTERNAL
            },
            message = cause.message,
            cacheControl = cause.cacheControl,
        ),
    )
}

private suspend fun respondError(
    call: ApplicationCall,
    reply: ErrorReply,
) {
    val envelope = ErrorEnvelope(
        error = ApiError(
            code = reply.code,
            message = reply.message,
            requestId = call.callId,
        ),
    )
    respondJson(
        call = call,
        serializer = ErrorEnvelope.serializer(),
        value = envelope,
        status = reply.status,
        cacheControl = reply.cacheControl,
    )
}
