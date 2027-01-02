package com.galaxyrio.gracelauncher.platform.shizuku

/** The only actions Vista Launcher can ask Shizuku to run. */
enum class ShizukuAppAction {
    ForceStop, ClearCache, Freeze, Unfreeze, LaunchFreeform;

    /** Fixed argv for this action; never a shell string from the UI. */
    fun command(packageName: String): List<String>? {
        if (this == LaunchFreeform) {
            // packageName carries a flattened component "pkg/class".
            val parts = packageName.split("/")
            // Class part is ".Main" (short form) or a fully qualified name.
            if (parts.size != 2 || !isValidPackageName(parts[0]) ||
                !Regex("^\\.?[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)*$")
                    .matches(parts[1])) return null
            return listOf("am", "start", "--windowingMode", "5", "-n", packageName)
        }
        if (!isValidPackageName(packageName)) return null
        return when (this) {
            ForceStop -> listOf("am", "force-stop", packageName)
            ClearCache -> listOf("pm", "clear", "--cache-only", packageName)
            Freeze -> listOf("pm", "disable-user", "--user", "0", packageName)
            Unfreeze -> listOf("pm", "enable", "--user", "0", packageName)
            // Handled above; present so the when stays exhaustive.
            LaunchFreeform -> null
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
