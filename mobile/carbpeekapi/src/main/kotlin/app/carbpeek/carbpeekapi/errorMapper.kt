package app.carbpeek.carbpeekapi

import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.getOrNull
import app.carbpeek.core.common.outcomeOf
import app.carbpeek.shared.contract.ErrorCode
import app.carbpeek.shared.contract.ErrorEnvelope
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.ContentConvertException
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException

internal suspend fun HttpResponse.toAppError(): AppError =
    if (status == HttpStatusCode.NotFound && errorCode() == ErrorCode.NOT_FOUND) {
        AppError.NotFound
    } else {
        AppError.Http(status.value)
    }

internal fun Throwable.toReportError(): AppError =
    when (this) {
        is ContentConvertException -> AppError.Parsing
        is SerializationException -> AppError.Parsing
        is NoTransformationFoundException -> AppError.Parsing
        is IOException -> AppError.Network
        else -> AppError.Unknown(this)
    }

private suspend fun HttpResponse.errorCode(): ErrorCode? =
    outcomeOf(mapError = AppError::Unknown) { body<ErrorEnvelope>() }.getOrNull()?.error?.code
