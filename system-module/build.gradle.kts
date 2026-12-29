import javax.xml.parsers.DocumentBuilderFactory

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val releaseStorePath = providers.environmentVariable("HYPEREARS_KEYSTORE_PATH").orNull
val releaseStorePassword = providers.environmentVariable("HYPEREARS_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("HYPEREARS_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("HYPEREARS_KEY_PASSWORD").orNull
val releaseSigningConfigured = listOf(
    releaseStorePath,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
).all { !it.isNullOrBlank() }

// A hooked MiLink process has the host's R table. Package just the card labels for
// the module class loader, deriving every language from the same Android resources.
@CacheableTask
abstract class GenerateCardResources : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val resources: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun generate() {
        val folders = resources.files.associateBy { it.parentFile.name }
        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val locales = parser.parse(folders.getValue("xml")).getElementsByTagName("locale")
        val dir = output.get().dir("hyperears/cards").asFile.apply { mkdirs() }
        val tags = List(locales.length) { locales.item(it).attributes.getNamedItem("android:name").nodeValue }
        for (tag in tags) {
            val qualifier = when {
                tag == "en" -> ""
                '-' in tag -> "-b+" + tag.replace('-', '+')
                else -> "-$tag"
            }
            val file = folders.getValue("values$qualifier")
            val labels = parser.parse(file).getElementsByTagName("string")
            val lines = List(labels.length) {
                val label = labels.item(it)
                val value = label.textContent.removeSurrounding("\"")
                require('\n' !in value && '\r' !in value)
                label.attributes.getNamedItem("name").nodeValue + "=" + value
            }
            dir.resolve("$tag.properties").writeText(lines.joinToString("\n", postfix = "\n"))
        }
        dir.resolve("languages").writeText(tags.joinToString("\n"))
    }
}

android {
    namespace = "dev.hyperears"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "dev.hyperears"
        // The About screen shows the same pinned versions as this build.
        val catalog = versionCatalogs.named("libs")
        listOf(
            "activity", "browser", "core", "lifecycle", "compose-bom", "kotlin", "coroutines", "serialization",
            "dexkit", "miuix", "libxposed-api", "libxposed-service",
        ).forEach { key ->
            val field = key.uppercase().replace('-', '_') + "_VERSION"
            val version = catalog.findVersion(key).get().requiredVersion
            buildConfigField("String", field, "\"$version\"")
        }

        minSdk = 35
        targetSdk = 36
        versionCode = 51002
        versionName = "5.100.1"
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("release") {
                storeFile = file(requireNotNull(releaseStorePath))
                storePassword = requireNotNull(releaseStorePassword)
                keyAlias = requireNotNull(releaseKeyAlias)
                keyPassword = requireNotNull(releaseKeyPassword)
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = true
            }
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            isMinifyEnabled = false
        }
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    // Cross-language model search needs all supported language resources on each device.
    bundle.language.enableSplit = false

    buildFeatures {
        buildConfig = true
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    packaging.resources.excludes += "/DebugProbesKt.bin"

    lint {
        // Android 16 is the deliberate deployment target for the current HyperOS device.
        disable += setOf("OldTargetApi", "ObsoleteSdkInt")
        warningsAsErrors = true
    }
}

// DexKit 2.3.1's lint detector stores calls in a static set shared by both variants.
// Order only the two analysis tasks when requested together. Keep the duplicate check enabled.
tasks.configureEach {
    if (name == "lintAnalyzeRelease") mustRunAfter("lintAnalyzeDebug")
}

@CacheableTask
abstract class GenerateAboutAssets : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val documents: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun copyDocuments() {
        val folder = output.get().asFile.resolve("about")
        folder.mkdirs()
        documents.files.forEach { it.copyTo(folder.resolve(it.name), overwrite = true) }
    }
}

androidComponents.onVariants { variant ->
    val about = tasks.register<GenerateAboutAssets>(
        "generate" + variant.name.replaceFirstChar { it.uppercase() } + "AboutAssets",
    ) {
        documents.from(rootProject.file("LICENSE"), rootProject.file("THIRD_PARTY_NOTICES.md"),
            rootProject.file("docs/verification.tsv"))
    }
    variant.sources.assets?.addGeneratedSourceDirectory(about, GenerateAboutAssets::output)

    val files = layout.projectDirectory.dir("src/main/res").asFileTree.matching {
        include("values*/card_strings.xml", "xml/locales_config.xml")
    }
    val task = tasks.register<GenerateCardResources>("generate" + variant.name.replaceFirstChar { it.uppercase() } + "CardResources") {
        resources.from(files)
    }
    variant.sources.resources?.addGeneratedSourceDirectory(task, GenerateCardResources::output)
}

dependencies {
    implementation(project(":integration"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation(libs.miuix.ui)
    implementation(libs.miuix.symbols)
    implementation(libs.miuix.nav)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.blur)
    implementation(libs.miuix.glass)
    implementation(libs.miuix.material)
    implementation(libs.kotlinx.coroutines.android)
    compileOnly(libs.libxposed.api)
    implementation(libs.libxposed.service)
    implementation(libs.dexkit)

    testImplementation(libs.junit)
}
