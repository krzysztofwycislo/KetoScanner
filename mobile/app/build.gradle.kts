import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    id("carbpeek.app-version")
    id("carbpeek.compose")
}

val serverUrl: String = providers.gradleProperty("carbpeek.serverUrl").get()
val localProperties = Properties().apply {
    providers
        .fileContents(rootProject.layout.projectDirectory.file("local.properties"))
        .asText
        .orNull
        ?.let { load(it.reader()) }
}

android {
    namespace = "app.carbpeek"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "app.carbpeek"

        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            val debugServerUrl = localProperties.getProperty("carbpeek.debugServerUrl", serverUrl)
            buildConfigField(type = "String", name = "SERVER_URL", value = "\"$debugServerUrl\"")
        }
        release {
            optimization {
                enable = true
            }
            proguardFiles("proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField(type = "String", name = "SERVER_URL", value = "\"$serverUrl\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":feature:product:api"))
    implementation(project(":feature:analysis:api"))
    implementation(project(":feature:history:api"))
    implementation(project(":feature:analysis:domain"))
    implementation(project(":carbpeekapi"))
    implementation(project(":openfoodapi"))
    implementation(project(":core:common"))
    implementation(project(":core:database"))
    implementation(project(":core:designsystem"))
    implementation(project(":feature:history:data"))
    implementation(project(":feature:product:data"))
    implementation(project(":feature:history:ui"))
    implementation(project(":feature:home:ui"))
    implementation(project(":feature:product:ui"))
    implementation(project(":feature:scanner:ui"))
    implementation(project(":feature:favourites:data"))
    implementation(project(":feature:favourites:ui"))
    implementation(project(":feature:preferences:data"))
    implementation(project(":feature:preferences:ui"))
    implementation(project(":feature:about:ui"))
    implementation(project(":feature:onboarding:ui"))
    implementation(project(":feature:report:api"))
    implementation(project(":feature:report:data"))
    implementation(project(":feature:report:ui"))
    implementation(project(":feature:preferences:api"))
    implementation(project(":core:datastore"))

    // kotlin
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.datetime)

    // androidx
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.viewmodel.savedstate)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.work.runtime)

    // navigation
    implementation(libs.androidx.navigation.compose)

    // image loading
    implementation(libs.coil.compose)
    implementation(libs.coil.network.ktor3)
    implementation(libs.ktor.client.okhttp)

    // di
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.koin.compose.viewmodel)

    // google play
    implementation(libs.play.review.ktx)

    // maintenance
    debugImplementation(libs.leakcanary.android)

    // test
    testImplementation(project(":core:testing"))
    testImplementation(libs.kotlin.test.junit)
}
