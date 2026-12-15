package app.carbpeek.carbpeekapi

import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.getOrNull
import app.carbpeek.core.common.outcomeOf
import app.carbpeek.shared.contract.ErrorCode
import app.carbpeek.shared.contract.ErrorEnvelope
import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode

internal suspend fun HttpResponse.toAppError(): AppError =
    if (status == HttpStatusCode.NotFound && errorCode() == ErrorCode.NOT_FOUND) {
        AppError.NotFound
    } else {
        AppError.Http(status.value)
    }

private suspend fun HttpResponse.errorCode(): ErrorCode? =
    outcomeOf(mapError = AppError::Unknown) { body<ErrorEnvelope>() }.getOrNull()?.error?.code
