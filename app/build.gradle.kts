import de.undercouch.gradle.tasks.download.Download
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("de.undercouch.download") version "5.7.0"
    id("io.gitlab.arturbosch.detekt")
    id("androidx.baselineprofile")
}

fun getAvailableLocales(): List<String> {
    val tree = fileTree("src/main/res") { include("**/strings.xml") }
    return tree.map { file ->
        var lang = file.parentFile.name.removePrefix("values-").removePrefix("values")
        // We want a name which would be understood by Locale::forLanguageTag, so we should do
        // a simple conversion for an edge case:
        //   "pt-rBR" -> "pt-BR"
        //   "zh-rCN" -> "zh-CN"
        //   and so on
        lang = lang.replace("-r", "-")
        lang.ifEmpty { "en" }
    }
}

fun gitHash(): String =
    try {
        val out = providers.exec {
            commandLine("git", "rev-parse", "--short", "HEAD")
        }.standardOutput.asText.get().trim()
        out.ifEmpty { "No commit hash" }
    } catch (_: Exception) {
        "No commit hash"
    }

fun buildDate(): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

val appVersionName = "1.0.13"

android {
    namespace = "io.github.antonldev.radiodroid3"
    flavorDimensions += "one"
    compileSdk = 37

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        viewBinding = true
        compose = true
        aidl = true
        buildConfig = true
        resValues = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    defaultConfig {
        applicationId = "io.github.antonldev.radiodroid3"
        minSdk = 23
        targetSdk = 37

        versionCode = 113
        versionName = appVersionName

        multiDexEnabled = true
        vectorDrawables.useSupportLibrary = true

        // Define your application name here.
        // It must neither be present in /res/values/strings.xml
        // nor in /res/values/string_no_translate.xml
        resValue("string", "app_name_untranslated", "RadioDroid3")

        // Build metadata shown on the About screen (FragmentAbout). These do not
        // vary per variant, so they are injected here rather than via the (removed
        // in AGP 9) applicationVariants API.
        resValue("string", "GIT_HASH", gitHash())
        resValue("string", "BUILD_DATE", buildDate())

        // There is no easy way to get available locales during runtime, and especially before
        // tests setup.
        val escapedLocales = getAvailableLocales().joinToString(",") { "\"$it\"" }
        buildConfigField("String[]", "AVAILABLE_LOCALES", "{ $escapedLocales }")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // The following argument makes the Android Test Orchestrator run its
        // "pm clear" command after each test invocation. This command ensures
        // that the app's state is completely cleared between tests.
        testInstrumentationRunnerArguments["clearPackageData"] = "true"

        buildConfigField("boolean", "IS_TESTING", "false")

        multiDexKeepProguard = file("multidex-config.pro")
    }

    testOptions {
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
        unitTests.all {
            // Tests use JUnit 5 (jupiter); the vintage engine on the classpath keeps
            // any JUnit 4 tests running. useJUnit() (JUnit 4 only) cannot discover
            // jupiter tests, which fails under Gradle 9's failOnNoDiscoveredTests.
            it.useJUnitPlatform()
        }
        animationsDisabled = true
        unitTests.isReturnDefaultValues = true
    }

    sourceSets {
        getByName("androidTest") {
            resources.directories.add("src/androidTest/resources")
        }
    }

    signingConfigs {
        create("release") {
            val localProps = Properties()
            val localPropsFile = rootProject.file("local.properties")
            if (localPropsFile.exists()) {
                localPropsFile.inputStream().use { localProps.load(it) }
            }
            val storePath = System.getenv("RELEASE_STORE_FILE") ?: localProps.getProperty("RELEASE_STORE_FILE")
            if (storePath != null) {
                storeFile = file(storePath)
                storePassword = System.getenv("RELEASE_STORE_PASSWORD") ?: localProps.getProperty("RELEASE_STORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: localProps.getProperty("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD") ?: localProps.getProperty("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile?.exists() == true) {
                signingConfig = releaseSigning
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.txt")
        }
    }

    productFlavors {
        create("play") {
            dimension = "one"
        }
        create("free") {
            dimension = "one"
        }
    }

    lint {
        abortOnError = true
        disable += listOf("UnsafeOptInUsageError", "MissingTranslation")
    }
}

tasks.register<Download>("renewFallbackStations") {
    group = "Build Setup"
    description = "Renews the list of some popular and recently checked fallback stations"
    src("https://de1.api.radio-browser.info/json/stations/search?limit=10&bitrateMax=128&hidebroken=true&has_extended_info=true&order=lastchecktime&reverse=true&bitrateMax=128")
    dest(File("app/src/main/res/raw", "fallback_stations.json"))
    overwrite(true)
    tempAndMove(true)
}

kotlin {
    jvmToolchain {
        languageVersion.set(JavaLanguageVersion.of("17"))
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

val media3Version = "1.11.0"
val iconicsVersion = "5.6.0"
val glideVersion = "5.0.10"

configurations.configureEach {
    // Keep the legacy hamcrest-core:1.3 (pulled in transitively by junit:junit and
    // the androidx.test artifacts) off the classpath. Its org.hamcrest.core.AllOf
    // lacks the allOf(Matcher, Matcher) overload Espresso 3.6 calls and, when
    // packaged into the test APK, shadows the modern org.hamcrest:hamcrest:2.2,
    // causing NoSuchMethodError in every Espresso test. See #243 upgrade work.
    exclude(group = "org.hamcrest", module = "hamcrest-core")
}

dependencies {
    implementation("androidx.legacy:legacy-support-v4:1.0.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("androidx.mediarouter:mediarouter:1.8.1")
    implementation("androidx.constraintlayout:constraintlayout:2.2.2")
    implementation("androidx.tvprovider:tvprovider:1.1.0")
    implementation("androidx.tracing:tracing:2.0.1")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    implementation("com.squareup.okhttp3:okhttp:5.5.1")

    implementation("com.google.code.gson:gson:2.15.0")
    implementation("com.github.bumptech.glide:glide:$glideVersion")
    implementation("com.github.bumptech.glide:okhttp3-integration:$glideVersion")
    annotationProcessor("com.github.bumptech.glide:compiler:$glideVersion")
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("com.mikepenz:iconics-core:$iconicsVersion")
    implementation("com.mikepenz:iconics-views:$iconicsVersion")
    implementation("com.mikepenz:google-material-typeface:3.0.1.6.original-kotlin@aar")
    //noinspection NewerVersionAvailable - this is the last version that contains some icons we use
    implementation("com.mikepenz:community-material-typeface:5.0.45.1-kotlin@aar")
    implementation("com.github.rustamg:file-dialogs:1.0")
    implementation("info.debatty:java-string-similarity:2.0.0")
    implementation("me.xdrop:fuzzywuzzy:1.4.0")
    implementation("com.github.zawadz88:MaterialPopupMenu:3.4.0")

    implementation("androidx.room:room-runtime:2.8.5")
    androidTestImplementation("androidx.test.espresso:espresso-contrib:3.7.0") {
        exclude(group = "org.checkerframework", module = "checker")
    }
    ksp("androidx.room:room-compiler:2.8.5")

    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("sh.calvin.reorderable:reorderable:3.1.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")

    implementation("androidx.lifecycle:lifecycle-extensions:2.2.0")
    implementation("androidx.lifecycle:lifecycle-common-java8:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.1")

    implementation("androidx.paging:paging-runtime-ktx:3.3.6")

    "playImplementation"("com.google.android.gms:play-services-cast:22.3.1")
    "playImplementation"("com.google.android.gms:play-services-cast-framework:22.3.1")
    "playImplementation"("com.google.android.gms:play-services-safetynet:18.1.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.junit.jupiter:junit-jupiter-api:6.1.3")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:6.1.3")
    testRuntimeOnly("org.junit.vintage:junit-vintage-engine:6.1.3")
    // Required on the test runtime classpath by Gradle 9's useJUnitPlatform().
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.3")

    // Espresso 3.6 calls org.hamcrest.core.AllOf.allOf(Matcher, Matcher), which only
    // exists in Hamcrest 2.x. androidx.test artifacts drag in the legacy
    // hamcrest-core:1.3, whose AllOf class shadows 2.2 in the packaged test APK and
    // causes NoSuchMethodError at runtime. Force the modern, unified Hamcrest.
    androidTestImplementation("org.hamcrest:hamcrest:3.0")

    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:rules:1.7.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.4.1")

    androidTestImplementation(platform("androidx.compose:compose-bom:2026.09.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    androidTestImplementation("com.squareup.okhttp3:mockwebserver:5.5.1")
    androidTestImplementation("com.github.YarikSOffice:lingver:1.3.0")
    androidTestUtil("androidx.test:orchestrator:1.5.1")
    baselineProfile(project(":baselineprofile"))
}

// Rename the output APKs to include the app name, flavor, build type, version
// and git hash. The legacy `android.applicationVariants` / `outputFileName` API
// was removed in AGP 9, so this uses the current AndroidComponents variant API.
androidComponents {
    onVariants(selector().all()) { variant ->
        var appName = "RadioDroid3"
        variant.productFlavors.forEach { flavor ->
            // productFlavors entries are (dimension, name) pairs
            appName += "-${flavor.second}"
        }
        appName += "-${variant.buildType}"
        if (variant.buildType == "debug") {
            appName += "-DEV"
        }
        if (appVersionName.isNotEmpty()) {
            appName += "-$appVersionName"
        }
        appName += "-${gitHash()}.apk"

        variant.outputs.forEach { output ->
            output.outputFileName.set(appName)
        }
    }
}

detekt {
    buildUponDefaultConfig = true
    allRules = false
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    baseline = file("$rootDir/config/detekt/baseline.xml")
}

baselineProfile {
    automaticGenerationDuringBuild = false
}
