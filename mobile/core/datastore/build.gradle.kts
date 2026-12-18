plugins {
    id("carbpeek.android.library")
}

android {
    namespace = "app.carbpeek.core.datastore"
}

dependencies {
    api(libs.androidx.datastore.preferences)

    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)

    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
