plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Keep AGP internal, KSP, test and runtime configurations on patched transitive versions.
configurations.configureEach {
    resolutionStrategy.eachDependency {
        when {
            requested.group == "org.apache.commons" && requested.name == "commons-lang3" && requested.version == "3.14.0" -> useVersion("3.18.0")
            requested.group == "io.netty" && requested.version?.startsWith("4.1.") == true && !requested.name.startsWith("netty-tcnative") -> useVersion("4.1.137.Final")
            requested.group == "com.google.guava" && requested.name == "guava" && requested.version in setOf("32.0.1-jre", "33.2.1-jre", "33.3.1-jre") -> useVersion("33.7.2-jre")
            requested.group == "com.google.protobuf" && requested.version == "3.24.4" && requested.name in setOf("protobuf-java", "protobuf-java-util", "protobuf-kotlin") -> useVersion("3.25.5")
            requested.group == "org.bouncycastle" && requested.version in setOf("1.78.1", "1.79") && requested.name in setOf("bcprov-jdk18on", "bcpkix-jdk18on", "bcutil-jdk18on") -> useVersion("1.86")
            requested.group == "org.apache.commons" && requested.name == "commons-compress" && requested.version == "1.21" -> useVersion("1.26.0")
            requested.group == "org.bitbucket.b_c" && requested.name == "jose4j" && requested.version == "0.9.5" -> useVersion("0.9.6")
            requested.group == "org.jdom" && requested.name == "jdom2" && requested.version == "2.0.6" -> useVersion("2.0.6.1")
            requested.group == "org.apache.httpcomponents" && requested.name == "httpclient" && requested.version == "4.5.6" -> useVersion("4.5.14")
        }
    }
}

val stableDebugKeystore = System.getenv("TRADER_KEYSTORE_PATH")
    ?.takeIf { it.isNotBlank() }
    ?.let { file(it) }
    ?.takeIf { it.isFile }
val stableDebugPassword = System.getenv("TRADER_KEYSTORE_PASSWORD")

android {
    namespace = "com.yusufculcu.trader"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.yusufculcu.trader"
        minSdk = 26
        targetSdk = 35
        versionCode = 19
        versionName = "0.16.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        if (stableDebugKeystore != null && !stableDebugPassword.isNullOrBlank()) {
            create("traderStableDebug") {
                storeFile = stableDebugKeystore
                storePassword = stableDebugPassword
                keyAlias = "trader-upload"
                keyPassword = stableDebugPassword
            }
        }
    }
    buildTypes {
        debug {
            // The existing CI workflow publishes this variant and cannot be
            // changed by the GitHub App integration yet, so the published
            // sideload APK must be non-debuggable here: Android and Play
            // Protect block debuggable sideloaded APKs on Yusuf's phone with
            // no settings route around it. Tradeoff: no debugger attach or
            // run-as on this variant, and debugImplementation dependencies
            // are still packaged. The installable variant below is the
            // cleaner long-term published build once the workflow can change.
            isDebuggable = false
            enableUnitTestCoverage = true
            // Sideload build: src/debug/AndroidManifest.xml removes the
            // accessibility service, because Play Protect automatically
            // blocks internet-sideloaded apps that declare one. App control
            // is operator-variant only; readiness text says so truthfully.
            buildConfigField("boolean", "ACCESSIBILITY_INCLUDED", "false")
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            if (stableDebugKeystore != null && !stableDebugPassword.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("traderStableDebug")
            }
        }
        release {
            isMinifyEnabled = false
            // Sideload-safe: no accessibility service declaration.
            buildConfigField("boolean", "ACCESSIBILITY_INCLUDED", "false")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Future published sideload build once the CI workflow can be changed
        // to build it: release-like and non-debuggable, but it must update the
        // existing app in place, so it keeps the .debug application ID suffix
        // and, in CI, the same persistent trader-upload signing key. Without
        // the stable key (local builds) it falls back to the debug key so the
        // variant still assembles. Until the workflow changes, CI publishes
        // the non-debuggable debug variant above instead.
        create("installable") {
            initWith(getByName("release"))
            isDebuggable = false
            isMinifyEnabled = false
            // Sideload build: src/installable/AndroidManifest.xml removes
            // the accessibility service for Play Protect. No app control.
            buildConfigField("boolean", "ACCESSIBILITY_INCLUDED", "false")
            applicationIdSuffix = ".debug"
            signingConfig = if (stableDebugKeystore != null && !stableDebugPassword.isNullOrBlank()) {
                signingConfigs.getByName("traderStableDebug")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        // Full operator build: the only variant that declares
        // TraderAccessibilityService, so it has real Android app control.
        // Play Protect blocks internet-sideloaded accessibility apps, so
        // this variant is for ADB install or Play distribution only, never
        // a downloaded-APK sideload. Same package suffix and signing as the
        // sideload builds, so it updates the same app in place.
        create("operator") {
            initWith(getByName("release"))
            isDebuggable = false
            isMinifyEnabled = false
            buildConfigField("boolean", "ACCESSIBILITY_INCLUDED", "true")
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-operator"
            signingConfig = if (stableDebugKeystore != null && !stableDebugPassword.isNullOrBlank()) {
                signingConfigs.getByName("traderStableDebug")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

ksp { arg("room.schemaLocation", "${projectDir}/schemas") }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.18.0")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    // Supply a real JVM org.json implementation; Android's mockable android.jar stubs throw from JSONObject.keys() in local unit tests.
    testImplementation("org.json:json:20260814")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.room:room-testing:2.8.5")
    androidTestImplementation("androidx.test:runner:1.6.2")
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    // Robolectric's default repo1 endpoint intermittently returns 404 for checksum sidecars.
    // Use Maven Central's canonical host so Android SDK artifacts resolve consistently in CI.
    systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
    systemProperty("robolectric.dependency.repo.id", "central")
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
