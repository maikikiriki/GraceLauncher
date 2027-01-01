package com.galaxyrio.gracelauncher.platform.voice

import com.galaxyrio.gracelauncher.data.ThemeMode
import com.galaxyrio.gracelauncher.platform.shizuku.ShizukuAppAction
import java.text.Normalizer

/**
 * Closed list of actions voice commands may perform. The cloud AI and the
 * local rules both produce these; nothing executes free text from either.
 */
sealed interface VoiceAction {
    data class SetWallpaperColor(val hex: String) : VoiceAction
    data class SetWallpaperGradient(val fromHex: String, val toHex: String) : VoiceAction
    data object WallpaperLighter : VoiceAction
    data object WallpaperDarker : VoiceAction
    data class WallpaperTint(val hex: String) : VoiceAction
    data class OpenApp(val appName: String) : VoiceAction
    data class OpenAppFreeform(val appName: String) : VoiceAction
    data class Search(val query: String) : VoiceAction
    data object OpenLauncherSettings : VoiceAction
    data class SetTheme(val mode: ThemeMode) : VoiceAction
    data class SetFeed(val enabled: Boolean?, val intervalMinutes: Int?) : VoiceAction
    data class SetAnimations(val enabled: Boolean) : VoiceAction
    data class Shizuku(val action: ShizukuAppAction, val appName: String) : VoiceAction
    data class Uninstall(val appName: String) : VoiceAction
    /** "Muse, …": hand the request to the Muse app via share intent. */
    data class SendToMuse(val text: String) : VoiceAction
    data object Unknown : VoiceAction

    /** Destructive or hard to undo: always confirm on screen first. */
    val needsConfirmation: Boolean
        get() = this is Uninstall || (this is Shizuku &&
            (action == ShizukuAppAction.Freeze || action == ShizukuAppAction.ClearCache))
}

private val HexPattern = Regex("^#[0-9a-fA-F]{6}$")
private val FeedIntervals = listOf(0, 1, 5, 15, 30, 60, 120, 240, 360, 720, 1440)

fun validHex(value: String?): String? = value?.trim()?.takeIf { HexPattern.matches(it) }?.uppercase()

private fun validName(value: String?): String? =
    value?.trim()?.takeIf { it.length in 1..80 && it.none { c -> c.isISOControl() } }

/**
 * Parses the AI reply: one flat JSON object like
 * {"action":"open_app","app":"WhatsApp"}. Anything outside the closed list,
 * malformed, or with invalid values becomes [VoiceAction.Unknown].
 * Hand-rolled (no org.json) so it is unit-testable on the JVM.
 */
fun parseVoiceActionJson(text: String): VoiceAction {
    val fields = parseFlatJsonObject(text) ?: return VoiceAction.Unknown
    return when (fields["action"]?.lowercase()) {
        "set_wallpaper_color" -> validHex(fields["color"])?.let { VoiceAction.SetWallpaperColor(it) }
        "set_wallpaper_gradient" -> {
            val from = validHex(fields["from"]); val to = validHex(fields["to"])
            if (from != null && to != null) VoiceAction.SetWallpaperGradient(from, to) else null
        }
        "wallpaper_lighter" -> VoiceAction.WallpaperLighter
        "wallpaper_darker" -> VoiceAction.WallpaperDarker
        "wallpaper_tint" -> validHex(fields["color"])?.let { VoiceAction.WallpaperTint(it) }
        "open_app" -> validName(fields["app"])?.let { VoiceAction.OpenApp(it) }
        "open_app_freeform" -> validName(fields["app"])?.let { VoiceAction.OpenAppFreeform(it) }
        "search" -> validName(fields["query"])?.let { VoiceAction.Search(it) }
        "open_settings" -> VoiceAction.OpenLauncherSettings
        "set_theme" -> when (fields["mode"]?.lowercase()) {
            "dark" -> VoiceAction.SetTheme(ThemeMode.Dark)
            "light" -> VoiceAction.SetTheme(ThemeMode.Light)
            "system" -> VoiceAction.SetTheme(ThemeMode.System)
            else -> null
        }
        "set_feed" -> {
            val enabled = fields["enabled"]?.toBooleanStrictOrNull()
            val interval = fields["interval_minutes"]?.toIntOrNull()
                ?.takeIf { it in FeedIntervals }
            if (enabled == null && interval == null) null else VoiceAction.SetFeed(enabled, interval)
        }
        "set_animations" -> fields["enabled"]?.toBooleanStrictOrNull()
            ?.let { VoiceAction.SetAnimations(it) }
        "shizuku" -> {
            val action = when (fields["operation"]?.lowercase()) {
                "force_stop" -> ShizukuAppAction.ForceStop
                "clear_cache" -> ShizukuAppAction.ClearCache
                "freeze" -> ShizukuAppAction.Freeze
                "unfreeze" -> ShizukuAppAction.Unfreeze
                else -> null
            }
            val app = validName(fields["app"])
            if (action != null && app != null) VoiceAction.Shizuku(action, app) else null
        }
        "uninstall" -> validName(fields["app"])?.let { VoiceAction.Uninstall(it) }
        "send_to_muse" -> validName(fields["text"])?.let { VoiceAction.SendToMuse(it) }
        else -> null
    } ?: VoiceAction.Unknown
}

/** Extracts string/number/boolean values of the first flat JSON object. */
internal fun parseFlatJsonObject(text: String): Map<String, String>? {
    val start = text.indexOf('{'); val end = text.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    val body = text.substring(start + 1, end)
    val result = mutableMapOf<String, String>()
    var i = 0
    fun skipWs() { while (i < body.length && body[i].isWhitespace()) i++ }
    fun readString(): String? {
        if (i >= body.length || body[i] != '"') return null
        i++; val sb = StringBuilder()
        while (i < body.length) {
            val c = body[i++]
            when {
                c == '"' -> return sb.toString()
                c == '\\' && i < body.length -> {
                    when (val e = body[i++]) {
                        'n' -> sb.append('\n'); 't' -> sb.append('\t')
                        'u' -> {
                            if (i + 4 > body.length) return null
                            val code = body.substring(i, i + 4).toIntOrNull(16) ?: return null
                            sb.append(code.toChar()); i += 4
                        }
                        else -> sb.append(e)
                    }
                }
                else -> sb.append(c)
            }
        }
        return null
    }
    skipWs()
    if (i >= body.length) return result
    while (true) {
        skipWs()
        val key = readString() ?: return null
        skipWs()
        if (i >= body.length || body[i] != ':') return null
        i++; skipWs()
        val value = if (i < body.length && body[i] == '"') readString() ?: return null
        else {
            val from = i
            while (i < body.length && body[i] != ',') i++
            body.substring(from, i).trim().takeIf { it.isNotEmpty() } ?: return null
        }
        result[key] = value
        skipWs()
        if (i >= body.length) break
        if (body[i] != ',') return null
        i++
    }
    return result
}

private val ColorNames = mapOf(
    "azul" to "#1565C0", "blue" to "#1565C0", "verde" to "#2E7D32", "green" to "#2E7D32",
    "rojo" to "#C62828", "red" to "#C62828", "negro" to "#000000", "black" to "#000000",
    "blanco" to "#FFFFFF", "white" to "#FFFFFF", "morado" to "#6A1B9A", "purple" to "#6A1B9A",
    "naranja" to "#EF6C00", "orange" to "#EF6C00", "rosa" to "#EC407A", "pink" to "#EC407A",
    "gris" to "#616161", "gray" to "#616161", "grey" to "#616161",
    "amarillo" to "#F9A825", "yellow" to "#F9A825", "turquesa" to "#00838F", "teal" to "#00838F",
)

fun normalizeVoiceText(text: String): String {
    // Strip accents for matching, but ñ is its own letter, not n with a
    // tilde: "cumpleaños" must not become "cumpleanos" in a search query.
    val protected = text.lowercase().trim().replace('ñ', '\uE000')
    return Normalizer.normalize(protected, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").replace(Regex("[¿?¡!.,]"), "")
        .replace('\uE000', 'ñ').trim()
}

/** On/off intent; "desactiva" must win over the "activa" inside it. */
private fun voiceEnabledState(text: String): Boolean? = when {
    Regex("\\b(desactiva|desactivar|apaga|apagar|quita|quitar|disable|turn off)\\b").containsMatchIn(text) -> false
    Regex("\\b(activa|activar|enciende|encender|pon|poner|enable|turn on)\\b").containsMatchIn(text) -> true
    else -> null
}

/** Offline rules (Spanish and English) used when no AI key is configured. */
fun parseLocalVoiceCommand(raw: String): VoiceAction {
    // People phrase the same intent many ways ("ir a ajustes", "llévame a
    // ajustes", "quiero abrir WhatsApp"…): strip polite filler first, then
    // match a wide set of natural verbs for each action.
    var text = normalizeVoiceText(raw)
    val fillers = listOf(
        "por favor ", "oye vista ", "vista ", "me puedes ", "puedes ",
        "quiero que ", "quiero ", "necesito ", "a ver ", "venga ",
    )
    var stripped = true
    while (stripped) {
        stripped = false
        for (filler in fillers) if (text.startsWith(filler)) {
            text = text.removePrefix(filler).trim(); stripped = true
        }
        if (text.endsWith(" por favor")) {
            text = text.removeSuffix(" por favor").trim(); stripped = true
        }
    }
    if (text.isEmpty()) return VoiceAction.Unknown
    fun after(vararg prefixes: String): String? =
        prefixes.firstOrNull { text.startsWith("$it ") }?.let {
            text.removePrefix(it).trim()
                .removePrefix("la app ").removePrefix("la aplicacion ").trim()
        }?.takeIf { it.isNotEmpty() }

    // "Muse, añádeme esto": everything after the wake name goes to Muse.
    for (wake in listOf("muse", "mini maiki", "maiki")) {
        if (text == wake || text.startsWith("$wake ") || text.startsWith("$wake,")) {
            val rest = text.removePrefix(wake).trim().trimStart(',', ' ').trim()
            if (rest.isNotEmpty()) return VoiceAction.SendToMuse(rest)
        }
    }
    after("desinstala", "desinstalar", "elimina", "eliminar", "quita", "quitar",
        "borra la aplicacion", "borra la app", "uninstall", "remove")
        ?.takeIf { it.removePrefix("el ").removePrefix("la ").removePrefix("las ")
            .let { target -> target !in listOf("feed", "animaciones", "tema oscuro", "tema claro") } }
        ?.let { return VoiceAction.Uninstall(it) }
    after("congela", "congelar", "freeze")?.let { return VoiceAction.Shizuku(ShizukuAppAction.Freeze, it) }
    after("descongela", "descongelar", "unfreeze")?.let { return VoiceAction.Shizuku(ShizukuAppAction.Unfreeze, it) }
    after("fuerza la detencion de", "forzar detencion de", "deten", "para la aplicacion",
        "para la app", "cierra", "force stop")
        ?.let { return VoiceAction.Shizuku(ShizukuAppAction.ForceStop, it) }
    after("borra la cache de", "borrar cache de", "limpia la cache de", "clear cache of")
        ?.let { return VoiceAction.Shizuku(ShizukuAppAction.ClearCache, it) }
    // Settings by any natural phrasing, before generic open-app matching.
    if (Regex("^(ir a|ve a|vete a|vamos a|llevame a|lleva me a|entra en|entrar en|abre|abrir|pon|ponme|muestra|ense[ñn][ae]me|go to|open|show)( los| las| el| la)? (ajustes|configuracion|settings)( del launcher| de vista launcher| de vista)?$")
            .matches(text) || text in listOf("ajustes", "configuracion", "settings")) {
        return VoiceAction.OpenLauncherSettings
    }
    when {
        "tema oscuro" in text || "modo oscuro" in text || "dark theme" in text ->
            return VoiceAction.SetTheme(ThemeMode.Dark)
        "tema claro" in text || "modo claro" in text || "light theme" in text ->
            return VoiceAction.SetTheme(ThemeMode.Light)
        "tema del sistema" in text || "system theme" in text ->
            return VoiceAction.SetTheme(ThemeMode.System)
    }
    after("abre", "abrir", "ir a", "ve a", "vete a", "vamos a", "llevame a",
        "entra en", "entrar en", "pon", "ponme", "muestra", "inicia", "lanza",
        "ejecuta", "go to", "open", "show", "launch", "start")?.let { rest ->
        val freeformSuffixes = listOf(
            " en ventana emergente", " en ventana flotante", " en una ventana emergente",
            " en una ventana flotante", " en pequeño", " en pequeno", " en ventana libre",
            " in a floating window", " in floating window", " in a popup window",
            " in popup", " in a small window", " in freeform",
        )
        val suffix = freeformSuffixes.firstOrNull { rest.endsWith(it) }
        if (suffix != null) {
            val app = rest.removeSuffix(suffix).trim()
            if (app.isNotEmpty()) return VoiceAction.OpenAppFreeform(app)
        }
        val app = rest.removePrefix("los ").removePrefix("las ")
            .removePrefix("el ").removePrefix("la ").trim()
        return if (app in listOf("ajustes", "configuracion", "settings",
                "ajustes del launcher", "launcher settings"))
            VoiceAction.OpenLauncherSettings else VoiceAction.OpenApp(app)
    }
    after("busca", "buscar", "buscame", "encuentra", "encontrar", "search", "find")
        ?.let { return VoiceAction.Search(it) }
    when {
        "tema oscuro" in text || "dark theme" in text || "modo oscuro" in text ->
            return VoiceAction.SetTheme(ThemeMode.Dark)
        "tema claro" in text || "light theme" in text || "modo claro" in text ->
            return VoiceAction.SetTheme(ThemeMode.Light)
        "tema del sistema" in text || "system theme" in text ->
            return VoiceAction.SetTheme(ThemeMode.System)
    }
    if ("feed" in text) {
        val minutes = Regex("(\\d+)\\s*(minutos|min|minutes)").find(text)?.groupValues?.get(1)?.toIntOrNull()
        val hours = Regex("(\\d+)\\s*(horas|hora|hours|hour)").find(text)?.groupValues?.get(1)?.toIntOrNull()
        val interval = when {
            "manual" in text -> 0
            minutes != null -> minutes
            hours != null -> hours * 60
            else -> null
        }
        val enabled = voiceEnabledState(text)
        if (interval != null && interval !in FeedIntervals) return VoiceAction.Unknown
        if (enabled != null || interval != null) return VoiceAction.SetFeed(enabled, interval)
    }
    if ("animaciones" in text || "animations" in text) {
        return when (voiceEnabledState(text)) {
            true -> VoiceAction.SetAnimations(true)
            false -> VoiceAction.SetAnimations(false)
            null -> VoiceAction.Unknown
        }
    }
    if ("fondo" in text || "wallpaper" in text || "background" in text) {
        when {
            "mas claro" in text || "lighter" in text -> return VoiceAction.WallpaperLighter
            "mas oscuro" in text || "darker" in text -> return VoiceAction.WallpaperDarker
        }
        val colors = ColorNames.entries.filter { (name, _) ->
            Regex("\\b$name\\b").containsMatchIn(text)
        }.map { it.value }.distinct()
        if ("degradado" in text || "gradient" in text) {
            if (colors.size >= 2) return VoiceAction.SetWallpaperGradient(colors[0], colors[1])
            if (colors.size == 1) return VoiceAction.SetWallpaperGradient(colors[0], "#000000")
        }
        if (colors.isNotEmpty()) {
            return if ("tine" in text || "tint" in text) VoiceAction.WallpaperTint(colors[0])
            else VoiceAction.SetWallpaperColor(colors[0])
        }
    }
    return VoiceAction.Unknown
}

/**
 * Picks the recognizer alternative that best fits a known intent instead of
 * blindly taking the first: dictation often puts the right words second.
 * Falls back to the first alternative for the AI to interpret as-is.
 */
fun bestVoiceAlternative(alternatives: List<String>): String {
    val clean = alternatives.map { it.trim() }.filter { it.isNotEmpty() }
    if (clean.isEmpty()) return ""
    return clean.firstOrNull { parseLocalVoiceCommand(it) != VoiceAction.Unknown }
        ?: clean.first()
}
