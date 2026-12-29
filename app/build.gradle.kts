import com.android.build.api.artifact.SingleArtifact
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.w3c.dom.Element
import java.io.File
import javax.inject.Inject
import javax.xml.parsers.DocumentBuilderFactory

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.screenshot)
    alias(libs.plugins.aboutlibraries)
}

android {
    namespace = "dev.nycocado.atlas"
    compileSdk {
        version =
            release(
                libs.versions.compileSdk
                    .get()
                    .toInt(),
            ) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "dev.nycocado.atlas"
        minSdk =
            libs.versions.minSdk
                .get()
                .toInt()
        targetSdk =
            libs.versions.compileSdk
                .get()
                .toInt()
        // The release workflow passes the tag's version (docs/development.md#releases).
        val version = providers.gradleProperty("atlas.versionName").orNull
        versionName = version ?: "0.0.0"
        versionCode = version?.let(::versionCodeOf) ?: 1
    }

    // The release key never enters the repo: the maintainer's ~/.gradle/gradle.properties (or the release workflow)
    // passes it as Gradle properties. Without them, the release APK is built unsigned.
    val releaseKey = providers.gradleProperty("atlas.release.storeFile").orNull
    signingConfigs {
        if (releaseKey != null) {
            create("release") {
                storeFile = file(releaseKey)
                storePassword = providers.gradleProperty("atlas.release.storePassword").get()
                keyAlias = providers.gradleProperty("atlas.release.keyAlias").get()
                // PKCS12 keystores use one password for the store and the key.
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    androidResources {
        generateLocaleConfig = true
        // The languages with a res/values folder, and the regions the libraries have of them. The libraries bring texts in
        // some 80 other languages, and Android would take the app to have those too: on a phone in Japanese with Portuguese
        // second, it would stop at the Japanese. Not the libraries' pt-rBR, which would win over close_sheet in values-pt: their
        // plain Portuguese is the Brazilian too.
        localeFilters += setOf("en", "en-rAU", "en-rCA", "en-rGB", "en-rIN", "es", "es-rUS", "pt", "pt-rPT")
    }
    testOptions {
        // Robolectric reads the merged resources and assets, which include the packaged cards.json.
        unitTests.isIncludeAndroidResources = true
        // Robolectric reaches into JDK internals that Java 17+ closes by default.
        unitTests.all { it.jvmArgs("--add-exports=java.base/jdk.internal.access=ALL-UNNAMED") }
    }
    experimentalProperties["android.experimental.enableScreenshotTest"] = true
    lint {
        warningsAsErrors = true
        // New library releases must not break the build; Dependabot handles updates.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

// Gradle's 512 MB run out halfway through the screenshot tests, which draw each of their hundreds of images in one process.
tasks.withType<Test>().configureEach { if (name.endsWith("ScreenshotTest")) maxHeapSize = "1536m" }

dependencies {
    implementation(project(":shared"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.adaptive)
    implementation(libs.androidx.adaptive.navigation3)
    implementation(libs.aboutlibraries.core)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.compiler)
    screenshotTestImplementation(libs.screenshot.validation.api)
}

// The app works offline (ADR 0002): fail if the merged manifest asks for a permission
// that is not in permissions-allowlist.txt, e.g. one added by a library.
abstract class CheckPermissions : DefaultTask() {
    @get:InputFile
    abstract val manifest: RegularFileProperty

    @get:InputFile
    abstract val allowlist: RegularFileProperty

    @TaskAction
    fun check() {
        val document =
            DocumentBuilderFactory
                .newInstance()
                .apply { isNamespaceAware = true }
                .newDocumentBuilder()
                .parse(manifest.get().asFile)
        val requested =
            listOf("uses-permission", "uses-permission-sdk-23")
                .flatMap { tag ->
                    val nodes = document.getElementsByTagName(tag)
                    (0 until nodes.length).map {
                        (nodes.item(it) as Element).getAttributeNS("http://schemas.android.com/apk/res/android", "name")
                    }
                }.toSet()
        val allowed =
            allowlist
                .get()
                .asFile
                .readLines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .toSet()
        val unexpected = requested - allowed
        check(unexpected.isEmpty()) {
            "Permissions not in app/permissions-allowlist.txt: ${unexpected.joinToString()}"
        }
    }
}

// Keeps each translation to one word per concept (CONTRIBUTING.md#translations): fail if a word that
// docs/glossary/<language>.json rules out shows up in that language's interface strings or in its card
// translations (assets/doomlings/<set>/<language>.json: card id to name, effects, flavor).
abstract class CheckGlossary : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val glossaries: DirectoryProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val resources: DirectoryProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val translations: DirectoryProperty

    @TaskAction
    fun check() {
        val problems =
            glossaries.get().asFile.listFiles { it: File -> it.extension == "json" }.orEmpty().flatMap { file ->
                val language = file.nameWithoutExtension
                val strings = resources.get().file("values-$language/strings.xml").asFile
                val cards =
                    translations.get().asFile.listFiles().orEmpty().map { it.resolve("$language.json") }.filter {
                        it.isFile
                    }
                if (!strings.isFile && cards.isEmpty()) return@flatMap emptyList()
                val interfaceText =
                    if (strings.isFile) {
                        DocumentBuilderFactory
                            .newInstance()
                            .newDocumentBuilder()
                            .parse(strings)
                            .documentElement.textContent
                    } else {
                        ""
                    }

                @Suppress("UNCHECKED_CAST")
                val cardText =
                    cards
                        .flatMap { (JsonSlurper().parse(it) as Map<String, Map<String, Any>>).values }
                        .flatMap { it.values }
                        .flatMap { it as? List<*> ?: listOf(it) }
                        .joinToString("\n")
                val text = interfaceText + "\n" + cardText

                @Suppress("UNCHECKED_CAST")
                val glossary = JsonSlurper().parse(file) as Map<String, List<Any>>
                (glossary.getValue("interface") + glossary.getValue("cards")).flatMap { entry ->
                    @Suppress("UNCHECKED_CAST")
                    val term = entry as Map<String, Any>

                    @Suppress("UNCHECKED_CAST")
                    val avoid = term.getValue("avoid") as List<String>
                    avoid
                        .filter { Regex("(?iu)(?<!\\p{L})${Regex.escape(it)}(?!\\p{L})").containsMatchIn(text) }
                        .map { "$language: \"$it\" found, the glossary uses \"${term["use"]}\" for \"${term["en"]}\"" }
                }
            }
        check(problems.isEmpty()) { problems.joinToString("\n") }
    }
}

val checkGlossary =
    tasks.register<CheckGlossary>("checkGlossary") {
        description = "Fails if a translation uses a word its glossary in docs/glossary rules out."
        glossaries.set(rootProject.layout.projectDirectory.dir("docs/glossary"))
        resources.set(layout.projectDirectory.dir("src/main/res"))
        translations.set(rootProject.layout.projectDirectory.dir("assets/doomlings"))
    }
tasks.named("check") { dependsOn(checkGlossary) }

// In gradle.properties, which shared's data tests read too.
val enabledSets = providers.gradleProperty("atlas.enabledSets").get().split(",")
val enabledTypes = providers.gradleProperty("atlas.enabledTypes").get().split(",")

abstract class PackageCards : DefaultTask() {
    @get:Input
    abstract val sets: ListProperty<String>

    @get:Input
    abstract val types: ListProperty<String>

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val source: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:Inject
    abstract val files: FileSystemOperations

    // Each set folder holds its cards.json and translations (pt.json, es.json, ...); the APK gets one file of each,
    // joined from the enabled sets.
    @TaskAction
    fun pack() {
        val folders = sets.get().map { source.dir(it).get().asFile }

        @Suppress("UNCHECKED_CAST")
        val all =
            folders
                .map { it.resolve("cards.json") }
                .filter { it.isFile }
                .flatMap { JsonSlurper().parse(it) as List<Map<String, Any?>> }
        val cards = all.filter { it["set"] in sets.get() && it["type"] in types.get() }
        val empty = sets.get() - cards.map { it["set"] }.toSet()
        check(empty.isEmpty()) { "Enabled sets with no cards: ${empty.joinToString()}" }

        // The type first: the decoder picks a card's class by it, and reads the card twice when it comes later.
        val typeFirst = cards.map { mapOf("type" to it["type"]) + it }
        val json = temporaryDir.resolve("cards.json").apply { writeText(JsonOutput.toJson(typeFirst)) }
        val images = cards.map { it["image"] as String }
        // A Gene Pool card's creature, cut out for the player token, where the set has one.
        val creatures =
            cards
                .filter { it["type"] == "gene-pool" }
                .map { (it["image"] as String).replace("gene-pools/", "gene-pools/creatures/") }
        val setData =
            temporaryDir.resolve("sets.json").apply {
                writeText(JsonOutput.toJson(folders.map { JsonSlurper().parse(it.resolve("set.json")) }))
            }
        // Translations keep only the entries of the cards packaged.
        val ids = cards.map { it["id"] }.toSet()
        val translations =
            folders
                .flatMap { folder ->
                    folder
                        .listFiles { it: File ->
                            it.extension == "json" && it.name !in setOf("cards.json", "set.json")
                        }.orEmpty()
                        .toList()
                }.groupBy { it.name }
                .map { (name, files) ->
                    @Suppress("UNCHECKED_CAST")
                    val all = files.map { JsonSlurper().parse(it) as Map<String, Any?> }.reduce { a, b -> a + b }
                    temporaryDir.resolve(name).apply { writeText(JsonOutput.toJson(all.filterKeys { it in ids })) }
                }
        // Sync also deletes what a previous run left, e.g. images of a set no longer enabled.
        files.sync {
            from(json)
            from(setData)
            from(translations)
            // One include for both: an empty one, as in a build with no Gene Pool, would copy the whole folder.
            from(source) { include(images + creatures) }
            into(output.dir("cards"))
        }
    }
}

// 1.2.3 → 10203: the minor and patch take two digits each, so every version gets a higher code. A version code must
// be positive, which rules out 0.0.0.
fun versionCodeOf(version: String): Int {
    val parts =
        Regex("""(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)""")
            .matchEntire(version)
            ?.groupValues
            ?.drop(1)
            ?.map(String::toInt)
    require(parts != null && parts[1] < 100 && parts[2] < 100 && parts.any { it > 0 }) {
        "atlas.versionName must be X.Y.Z without leading zeros, above 0.0.0, with the minor and patch below 100: $version"
    }
    return parts[0] * 10000 + parts[1] * 100 + parts[2]
}

// Lint reads the code KSP and Hilt generate for the unit tests but doesn't wait for it, and crashes on a file half written.
// By their names' start, for the tasks a new version of theirs adds.
val writesUnitTestCode = Regex("(ksp|hilt).*DebugUnitTest.*")
tasks.configureEach {
    if (name == "lintAnalyzeDebugUnitTest") mustRunAfter(tasks.matching { it.name.matches(writesUnitTestCode) })
}

// The Classic cards.json as Kotlin code, for the previews: they can read neither the APK assets nor Java resources, and the
// data is Doomlings material, which stays in its own folder. Empty in the release build, which would keep it.
abstract class PreviewCards : DefaultTask() {
    @get:InputFile
    @get:Optional
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val cards: RegularFileProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun generate() {
        // In parts, as a constant holds 64 KB.
        val parts =
            cards.orNull?.asFile?.readText().orEmpty().chunked(16_000).map { part ->
                val escaped =
                    part
                        .replace("\\", "\\\\")
                        .replace("\"", "\\\"")
                        .replace("$", "\\$")
                        .replace("\n", "\\n")
                "    \"$escaped\","
            }
        output.file("dev/nycocado/atlas/scoring/PreviewCards.kt").get().asFile.apply { parentFile.mkdirs() }.writeText(
            "package dev.nycocado.atlas.scoring\n\n" +
                "internal val PreviewCards get() = listOf<String>(\n${parts.joinToString(
                    "\n",
                )}\n).joinToString(\"\")\n",
        )
    }
}

androidComponents.onVariants { variant ->
    val cards =
        tasks.register<PackageCards>("package${variant.name.replaceFirstChar { it.uppercase() }}Cards") {
            description = "Copies the enabled sets' and types' cards.json and images into the APK assets."
            sets.set(enabledSets)
            types.set(enabledTypes)
            source.set(rootProject.layout.projectDirectory.dir("assets/doomlings"))
        }
    variant.sources.assets?.addGeneratedSourceDirectory(cards, PackageCards::output)
    val previewCards =
        tasks.register<PreviewCards>("generate${variant.name.replaceFirstChar { it.uppercase() }}PreviewCards") {
            description = "Writes the Classic cards.json as Kotlin code, for the previews."
            if (variant.buildType == "debug") {
                this.cards.set(rootProject.layout.projectDirectory.file("assets/doomlings/classic/cards.json"))
            }
        }
    variant.sources.kotlin?.addGeneratedSourceDirectory(previewCards, PreviewCards::output)

    val task =
        tasks.register<CheckPermissions>("check${variant.name.replaceFirstChar { it.uppercase() }}Permissions") {
            description = "Fails if the merged manifest has a permission missing from permissions-allowlist.txt."
            manifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            allowlist.set(layout.projectDirectory.file("permissions-allowlist.txt"))
        }
    tasks.named("check") { dependsOn(task) }
}
