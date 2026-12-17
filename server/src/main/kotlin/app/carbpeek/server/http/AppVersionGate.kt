package app.carbpeek.server.http

import app.carbpeek.server.config.MetaConfig
import app.carbpeek.shared.contract.ApiHeaders
import app.carbpeek.shared.contract.ApiPaths
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.header
import io.ktor.server.request.path

internal class UpgradeRequiredException : Exception("Upgrade required")

private val exemptPaths = setOf(ApiPaths.HEALTH, ApiPaths.META)

internal fun Application.installAppVersionGate(meta: MetaConfig) {
    val gate = createApplicationPlugin(name = "AppVersionGate") {
        onCall { call ->
            checkAppVersion(call = call, minSupportedVersionCode = meta.minSupportedVersionCode)
        }
    }
    install(gate)
}

private fun checkAppVersion(
    call: ApplicationCall,
    minSupportedVersionCode: Int,
) {
    if (call.request.path() in exemptPaths) {
        return
    }
    val versionCode = call.request.header(ApiHeaders.APP_VERSION_CODE)?.let(::parseVersionCode) ?: return
    if (versionCode < minSupportedVersionCode) {
        throw UpgradeRequiredException()
    }
}

private fun parseVersionCode(header: String): Int =
    header.toIntOrNull()?.takeIf { it >= 0 }
        ?: throw BadRequestException("Invalid ${ApiHeaders.APP_VERSION_CODE}")
