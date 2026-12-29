package readme

import java.io.File

/**
 * Représente un fichier README_truth{_lang}.adoc — source de vérité unique.
 *
 * Conventions :
 *   README_truth.adoc      → lang = null  → générera README.adoc
 *   README_truth_fr.adoc   → lang = "fr"  → générera README_fr.adoc
 *   README_truth_de.adoc   → lang = "de"  → générera README_de.adoc
 */
public data class AdocSourceFile(
    public val file: File,
) {
    public companion object {
        private val SOURCE_PATTERN = Regex("""^(.+)_truth(?:_([a-z]{2}))?$""")

        public fun isSourceOfTruth(file: File): Boolean =
            file.extension == "adoc" &&
                SOURCE_PATTERN.containsMatchIn(file.nameWithoutExtension)

        /**
         * Scans [dir] for README_truth*.adoc source files and returns them
         * sorted alphabetically by file name for deterministic processing order.
         *
         * Sorting guarantees:
         *  - README_truth.adoc (no lang suffix) always comes before README_truth_fr.adoc
         *  - language variants are processed in alphabetical order: de, en, fr, ...
         *  - output is stable across filesystems (ext4, tmpfs, HFS+, NTFS)
         */
        public fun scanDir(dir: File): List<AdocSourceFile> =
            dir
                .listFiles()
                ?.filter { isSourceOfTruth(it) }
                ?.sortedBy { it.name }
                ?.map { AdocSourceFile(it) }
                ?: emptyList()
    }

    private val match =
        SOURCE_PATTERN
            .find(file.nameWithoutExtension)
            ?: error("${file.name} n'est pas un fichier _truth.adoc valide")

    public val baseName: String = match.groupValues[1]
    public val lang: String? = match.groupValues[2].ifEmpty { null }

    public fun effectiveLang(default: String): String = lang ?: default

    public fun generatedFileName(): String =
        if (lang != null) {
            "${baseName}_$lang.adoc"
        } else {
            "$baseName.adoc"
        }

    public fun generatedFile(): File = File(file.parentFile, generatedFileName())
}
