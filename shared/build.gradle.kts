import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    val appleTargets =
        listOf(
            iosX64(),
            iosArm64(),
            iosSimulatorArm64(),
        )

    appleTargets.forEach { target ->
        target.binaries.framework {
            baseName = "SmaCodeShared"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.components.resources)
            implementation("io.insert-koin:koin-core:4.0.1")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
            implementation("io.ktor:ktor-client-core:3.0.3")
            // Ktor 3.0.3 publishes SSE framing as ktor-sse; the client-sse module is not
            // available for this version in the configured repositories. Content negotiation is
            // intentionally not installed: the transport reads bodies as text and decodes them
            // with the shared lenient Json instance, matching the legacy client.
            implementation("io.ktor:ktor-sse:3.0.3")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("io.ktor:ktor-client-mock:3.0.3")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
        }
        androidMain.dependencies {
            implementation("io.ktor:ktor-client-okhttp:3.0.3")
        }
        iosMain.dependencies {
            implementation("io.ktor:ktor-client-darwin:3.0.3")
        }
    }
}

android {
    namespace = "com.yugahashimoto.smacode.shared"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // The transport contract fixtures live in commonTest resources so every target sees the same
    // files; Android unit tests need them on the JVM classpath explicitly.
    sourceSets {
        getByName("test").resources.srcDir("src/commonTest/resources")
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.yugahashimoto.smacode.shared.generated.resources"
}
