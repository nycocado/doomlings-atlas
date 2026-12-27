package dev.nycocado.atlas.about

import com.mikepenz.aboutlibraries.entity.Library

data class LicenseEntry(
    val id: String,
    val name: String,
    val license: String,
    val text: String?,
) {
    val paragraphs: List<String> get() = text?.trimEnd()?.split(BlankLine).orEmpty()
}

private val BlankLine = Regex("\n[ \t]*\n")

data class Licenses(
    val app: LicenseEntry,
    val fonts: List<LicenseEntry>,
    val libraries: List<LicenseEntry>,
)

/**
 * [fontTexts] maps each `-OFL.txt` file name to its text. [libraryTexts] has the license files of the libraries whose
 * build data brings only a template with its blanks, by file name: the library's id, with `_` for `:`.
 */
fun licenses(
    appName: String,
    appText: String,
    fontTexts: Map<String, String>,
    libraries: List<Library>,
    libraryTexts: Map<String, String> = emptyMap(),
): Licenses {
    // OFL texts start with "Copyright ... The <font> Project Authors".
    val fonts =
        fontTexts.map { (file, text) ->
            val name =
                Regex("The (.+?) Project Authors").find(text)?.groupValues?.get(1) ?: file.removeSuffix("-OFL.txt")
            LicenseEntry(file, name, "OFL-1.1", text)
        }
    val libraryEntries =
        libraries
            .map { library ->
                LicenseEntry(
                    library.uniqueId,
                    library.name,
                    library.licenses.joinToString { it.spdxId ?: it.name },
                    libraryTexts["${library.uniqueId.replace(':', '_')}.txt"]
                        ?: library.licenses
                            .mapNotNull { it.licenseContent }
                            .joinToString("\n\n")
                            .ifEmpty { null },
                )
            }.sortedBy { it.name.lowercase() }
    return Licenses(LicenseEntry("app", appName, "GPL-3.0", appText), fonts, libraryEntries)
}
