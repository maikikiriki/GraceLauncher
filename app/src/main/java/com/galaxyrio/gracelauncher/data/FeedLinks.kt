package com.galaxyrio.gracelauncher.data

import java.net.URI
import java.util.Locale

/** Web targets only; reject credentials, malformed URLs and non-web intents. */
internal fun safeFeedWebLink(value: String): String? {
    val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return null
    if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https") ||
        uri.host.isNullOrBlank() || uri.rawUserInfo != null ||
        uri.port !in -1..65535 || uri.port == 0) return null
    return uri.toString()
}

/** Strip only known tracking fields and leave raw path/query escaping intact. */
internal fun feedShareLink(value: String): String {
    val safe = safeFeedWebLink(value) ?: return ""
    val uri = URI(safe)
    val raw = uri.rawQuery ?: return safe
    val kept = raw.split('&').filter { field ->
        val key = field.substringBefore('=').lowercase(Locale.ROOT)
        key != "utm" && !key.startsWith("utm_") &&
            key !in setOf("fbclid", "gclid", "mc_cid", "mc_eid", "igshid", "ref_src")
    }
    if (kept.size == raw.split('&').size) return safe
    return buildString {
        append(uri.scheme).append("://").append(uri.rawAuthority)
        append(uri.rawPath.orEmpty())
        if (kept.isNotEmpty()) append('?').append(kept.joinToString("&"))
        uri.rawFragment?.let { append('#').append(it) }
    }
}
