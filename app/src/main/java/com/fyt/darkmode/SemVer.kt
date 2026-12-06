package com.fyt.darkmode

/**
 * Semantic Versioning (SemVer) parser and comparator supporting optional 'v' prefix
 * and pre-release tags such as `1.2.1-beta.1`.
 */
data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null,
    val raw: String = ""
) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)

        // Stable release has higher precedence than pre-release
        if (preRelease == null && other.preRelease == null) return 0
        if (preRelease == null) return 1
        if (other.preRelease == null) return -1

        val aParts = preRelease.split(".")
        val bParts = other.preRelease.split(".")
        val maxLen = maxOf(aParts.size, bParts.size)
        for (i in 0 until maxLen) {
            if (i >= aParts.size) return -1
            if (i >= bParts.size) return 1
            val aPart = aParts[i]
            val bPart = bParts[i]
            val aInt = aPart.toIntOrNull()
            val bInt = bPart.toIntOrNull()
            val cmp = when {
                aInt != null && bInt != null -> aInt.compareTo(bInt)
                aInt != null -> -1 // numeric identifiers have lower precedence than non-numeric
                bInt != null -> 1
                else -> aPart.compareTo(bPart)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    override fun toString(): String {
        val base = "$major.$minor.$patch"
        return if (preRelease.isNullOrEmpty()) base else "$base-$preRelease"
    }

    companion object {
        private val SEMVER_REGEX =
            Regex("""^[vV]?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?(?:\+.*)?$""")

        fun parse(versionString: String): SemVer? {
            val match = SEMVER_REGEX.matchEntire(versionString.trim()) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: return null
            val pre = match.groupValues[4].takeIf { it.isNotEmpty() }
            return SemVer(major, minor, patch, pre, versionString.trim())
        }
    }
}
