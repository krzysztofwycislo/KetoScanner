plugins {
    id("carbpeek.kotlin.library")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(project(":feature:product:api"))
    implementation(project(":core:common"))
    implementation(libs.carbpeek.shared.contract)

    api(libs.ktor.client.core)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)

    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.ktor.client.okhttp)
}
