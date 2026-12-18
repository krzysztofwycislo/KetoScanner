plugins {
    id("carbpeek.android.library")
}

android {
    namespace = "app.carbpeek.feature.report.data"
}

dependencies {
    implementation(project(":feature:report:api"))
    implementation(project(":core:common"))
    implementation(project(":core:datastore"))
    implementation(project(":carbpeekapi"))
    implementation(libs.carbpeek.shared.contract)

    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime)
    implementation(libs.coil.core)

    testImplementation(project(":core:testing"))
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
