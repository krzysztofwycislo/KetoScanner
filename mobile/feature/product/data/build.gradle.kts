plugins {
    id("carbpeek.android.library")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.carbpeek.feature.product.data"

    sourceSets {
        getByName("test") {
            resources.directories.add("../../../../shared/fixtures")
        }
    }
}

dependencies {
    implementation(project(":feature:product:api"))
    implementation(project(":core:database"))
    implementation(project(":core:common"))
    implementation(project(":carbpeekapi"))
    implementation(project(":openfoodapi"))

    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(project(":core:testing"))
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.ktor.client.mock)
}
