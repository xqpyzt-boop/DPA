import java.net.URI
import java.security.MessageDigest
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "iq.pharmacy.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "iq.pharmacy.app"
        minSdk = 26
        targetSdk = 36
        // يمرّره GitHub Actions حتى يقبل الهاتف كل نسخة جديدة فوق القديمة
        versionCode = providers.gradleProperty("buildNumber").orNull?.toIntOrNull() ?: 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // النسخة التجريبية: صغيرة وسريعة مثل النسخة النهائية، لكنها موقّعة بمفتاح تجريبي
        create("trial") {
            initWith(getByName("release"))
            applicationIdSuffix = ".trial"
            versionNameSuffix = "-trial"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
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

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        optIn.addAll(
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "androidx.compose.material3.ExperimentalMaterial3Api",
        )
    }
}

/** ينزّل خط IBM Plex Sans Arabic من مستودع Google Fonts ويتحقق من بصمة كل ملف. */
abstract class FetchFontsTask : DefaultTask() {
    @get:Input
    abstract val baseUrl: Property<String>

    /** اسم المورد في التطبيق ← «اسم الملف@بصمته في git» */
    @get:Input
    abstract val fonts: MapProperty<String, String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun fetch() {
        val target = outputDir.get().dir("font").asFile
        target.deleteRecursively()
        target.mkdirs()
        fonts.get().forEach { (resource, source) ->
            val file = source.substringBefore("@")
            val expected = source.substringAfter("@")
            val bytes = URI("${baseUrl.get()}/$file").toURL().openStream().use { it.readBytes() }
            val sha1 = MessageDigest.getInstance("SHA-1")
            sha1.update("blob ${bytes.size}\u0000".toByteArray())
            val actual = sha1.digest(bytes).joinToString("") { "%02x".format(it) }
            check(actual == expected) { "The font $file does not match its pinned checksum" }
            target.resolve("$resource.ttf").writeBytes(bytes)
        }
    }
}

androidComponents {
    onVariants { variant ->
        val taskName = "fetch${variant.name.replaceFirstChar { it.uppercase() }}Fonts"
        val fetchFonts = tasks.register<FetchFontsTask>(taskName) {
            baseUrl.set(
                "https://raw.githubusercontent.com/google/fonts/" +
                    "702964cf46bd1bf33d0745d24bbaac33edf8b8af/ofl/ibmplexsansarabic",
            )
            fonts.set(
                mapOf(
                    "plex_arabic_regular" to "IBMPlexSansArabic-Regular.ttf@e779068718b9801b809605b2bf3067121cce524c",
                    "plex_arabic_medium" to "IBMPlexSansArabic-Medium.ttf@e82313893b5b5b6af3e7429f5b798666f1e0b097",
                    "plex_arabic_semibold" to "IBMPlexSansArabic-SemiBold.ttf@f7a7fc87747a9ddabb3557d4a3f4140a7a1460b0",
                    "plex_arabic_bold" to "IBMPlexSansArabic-Bold.ttf@211ff62d8d1778bff69a1b3a906b2ad1686564bc",
                ),
            )
        }
        variant.sources.res?.addGeneratedSourceDirectory(fetchFonts, FetchFontsTask::outputDir)
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
}
