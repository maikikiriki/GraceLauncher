package com.galaxyrio.gracelauncher.platform.shizuku

/** The only actions Vista Launcher can ask Shizuku to run. */
enum class ShizukuAppAction {
    ForceStop, ClearCache, Freeze, Unfreeze;

    /** Fixed argv for this action; never a shell string from the UI. */
    fun command(packageName: String): List<String>? {
        if (!isValidPackageName(packageName)) return null
        return when (this) {
            ForceStop -> listOf("am", "force-stop", packageName)
            ClearCache -> listOf("pm", "clear", "--cache-only", packageName)
            Freeze -> listOf("pm", "disable-user", "--user", "0", packageName)
            Unfreeze -> listOf("pm", "enable", "--user", "0", packageName)
        }
    }

    companion object {
        fun fromOrdinal(ordinal: Int): ShizukuAppAction? = entries.getOrNull(ordinal)
    }
}

private val PackageNamePattern = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")

/** Strict Android package name: dotted segments, no shell metacharacters. */
fun isValidPackageName(packageName: String): Boolean =
    packageName.length in 3..255 && PackageNamePattern.matches(packageName)
