import java.nio.file.attribute.FileTime
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Signing material is NEVER committed. It comes from environment variables
// (CI secrets) or from a local, git-ignored signing/keystore.properties.
val localSigningFile = rootProject.file("signing/keystore.properties")
val localSigningProps = Properties().apply {
    if (localSigningFile.exists()) localSigningFile.inputStream().use { load(it) }
}

fun signingValue(envName: String, propertyName: String): String? =
    System.getenv(envName)?.takeIf { it.isNotBlank() }
        ?: localSigningProps.getProperty(propertyName)?.takeIf { it.isNotBlank() }

val signingStorePath = signingValue("CELLGUARD_KEYSTORE", "storeFile")
val signingStorePassword = signingValue("CELLGUARD_KEYSTORE_PASSWORD", "storePassword")
val signingKeyAlias = signingValue("CELLGUARD_KEY_ALIAS", "keyAlias")
val signingKeyPassword = signingValue("CELLGUARD_KEY_PASSWORD", "keyPassword")
val releaseKeystore = signingStorePath?.let { rootProject.file(it) }
val hasReleaseSigning = releaseKeystore?.isFile == true &&
    !signingStorePassword.isNullOrBlank() &&
    !signingKeyAlias.isNullOrBlank()

// Packages the Magisk module and exposes it as an APK asset so the app can
// install the engine itself.
abstract class PackageModuleTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceDir: DirectoryProperty

    @get:OutputDirectory
    abstract val assetsDir: DirectoryProperty

    @get:OutputFile
    abstract val archive: RegularFileProperty

    @TaskAction
    fun packageModule() {
        val root = sourceDir.get().asFile
        val files = root.walkTopDown()
            .filter { it.isFile }
            .sortedBy { it.relativeTo(root).invariantSeparatorsPath }
        listOf(assetsDir.get().asFile.resolve("cellguard-module.zip"), archive.get().asFile).forEach { target ->
            target.parentFile?.mkdirs()
            ZipOutputStream(target.outputStream().buffered()).use { zip ->
                files.forEach { file ->
                    val entry = ZipEntry(file.relativeTo(root).invariantSeparatorsPath)
                    entry.lastModifiedTime = FileTime.fromMillis(315532800000L)
                    zip.putNextEntry(entry)
                    file.inputStream().use { input -> input.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }
}

val packageMagiskModule = tasks.register<PackageModuleTask>("packageMagiskModule") {
    sourceDir.set(rootProject.file("magisk"))
    assetsDir.set(layout.buildDirectory.dir("generated/moduleAssets"))
    archive.set(layout.buildDirectory.file("outputs/module/cellguard-module.zip"))
}

android {
    namespace = "dev.cellguard.app"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "dev.cellguard.app"
        minSdk = 30
        targetSdk = 37
        versionCode = 12
        versionName = "1.0.11"
        resourceConfigurations += listOf("fr")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword ?: signingStorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Never fall back to the debug key: an unsigned release is preferable
            // to a release that could be replaced by anyone holding the AOSP key.
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "/META-INF/DEPENDENCIES",
            "DebugProbesKt.bin",
            "kotlin-tooling-metadata.json",
        )
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(packageMagiskModule, PackageModuleTask::assetsDir)
    }
}

// Copies the installable artifacts into ../dist for release.
// Plain string: the configuration cache cannot serialize a script-object provider.
val appVersionName: String = android.defaultConfig.versionName ?: "0.0.0"

val collectDist by tasks.registering(Copy::class) {
    dependsOn("assembleRelease", packageMagiskModule)
    from(layout.buildDirectory.file("outputs/apk/release/app-release.apk")) {
        rename("app-release.apk", "cellguard-$appVersionName.apk")
    }
    from(packageMagiskModule.flatMap { it.archive })
    into(rootProject.file("dist"))
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.foundation:foundation")

    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.datastore:datastore-preferences:1.3.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
}
