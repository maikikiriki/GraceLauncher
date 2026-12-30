package com.galaxyrio.gracelauncher.data

import org.json.JSONObject

enum class GraceButtonAction {
    App, Shortcut, Folder, Settings, Search, Website, LockScreen, AppList, WidgetScreen, FeedScreen,
    Notifications, QuickSettings, Assistant, Agenda, Disabled;

    val requiresAccessibility: Boolean get() = this == LockScreen || this == Notifications || this == QuickSettings

    fun usesStatusBarApi(preferNonAccessibility: Boolean): Boolean =
        preferNonAccessibility && (this == Notifications || this == QuickSettings)

    fun requiresAccessibility(preferNonAccessibility: Boolean): Boolean =
        requiresAccessibility && !usesStatusBarApi(preferNonAccessibility)
}

enum class GraceButtonGesture(val storageKey: String) {
    Tap("tap"), LongPress("longPress"), DoubleTap("doubleTap"),
    SwipeUp("swipeUp"), SwipeDown("swipeDown"), SwipeLeft("swipeLeft"), SwipeRight("swipeRight"),
    AlphabetDoubleTap("alphabetDoubleTap");

    companion object {
        val buttonGestures = entries.filterNot { it == AlphabetDoubleTap }
    }
}

/** Opening style for folder/popup windows (SwipeRevealPanel). */
enum class PopupAnimationStyle { Elastic, Smooth, Zoom, Slide }

data class GraceButtonTarget(
    val action: GraceButtonAction,
    val itemKey: String? = null,
    val enabled: Boolean = action != GraceButtonAction.Disabled,
    val url: String? = null,
) {
    val active: Boolean get() = enabled && action != GraceButtonAction.Disabled
}

data class GraceButtonSettings(
    val enabled: Boolean = true,
    val tap: GraceButtonTarget = GraceButtonTarget(GraceButtonAction.Search),
    val longPress: GraceButtonTarget = GraceButtonTarget(GraceButtonAction.Settings),
    val doubleTap: GraceButtonTarget = GraceButtonTarget(GraceButtonAction.Search, enabled = false),
    val swipeUp: GraceButtonTarget = GraceButtonTarget(GraceButtonAction.Search, enabled = false),
    val swipeDown: GraceButtonTarget = GraceButtonTarget(GraceButtonAction.Search, enabled = false),
    val swipeLeft: GraceButtonTarget = GraceButtonTarget(GraceButtonAction.Search, enabled = false),
    val swipeRight: GraceButtonTarget = GraceButtonTarget(GraceButtonAction.Search, enabled = false),
    val alphabetDoubleTap: GraceButtonTarget = GraceButtonTarget(GraceButtonAction.LockScreen, enabled = false),
    val animationsEnabled: Boolean = true,
    val searchAnimationDurationMs: Int = 500,
    val appListAnimationDurationMs: Int = 500,
    /** Home<->app-list return animation; 260 was the previous fixed tween. */
    val homeAnimationDurationMs: Int = 260,
    /** Folder/popup opening; previously a Material expressive spring with no fixed duration. */
    val popupAnimationDurationMs: Int = 200,
    val popupAnimationStyle: PopupAnimationStyle = PopupAnimationStyle.Elastic,
    /** 100 keeps the normal distance and velocity thresholds. Higher is easier. */
    val swipeSensitivity: Int = 100,
    /** Home boundary pulls can require deliberate distance rather than fling velocity. */
    val protectSwipeUp: Boolean = false,
    val protectSwipeDown: Boolean = false,
    /** Opts the A–Z list out of the system back swipe so scrubs at the screen edge don't go back. */
    val blockAlphabetBackSwipe: Boolean = false,
    /** null follows the system double-tap timeout. */
    val doubleTapIntervalMs: Int? = null,
    val layout: GraceButtonLayout = GraceButtonLayout(),
) {
    fun isVisible(page: GraceButtonPage): Boolean = enabled && layout.showsOn(page)

    fun target(gesture: GraceButtonGesture): GraceButtonTarget = when (gesture) {
        GraceButtonGesture.Tap -> tap
        GraceButtonGesture.LongPress -> longPress
        GraceButtonGesture.DoubleTap -> doubleTap
        GraceButtonGesture.SwipeUp -> swipeUp
        GraceButtonGesture.SwipeDown -> swipeDown
        GraceButtonGesture.SwipeLeft -> swipeLeft
        GraceButtonGesture.SwipeRight -> swipeRight
        GraceButtonGesture.AlphabetDoubleTap -> alphabetDoubleTap
    }

    fun withTarget(gesture: GraceButtonGesture, target: GraceButtonTarget): GraceButtonSettings = when (gesture) {
        GraceButtonGesture.Tap -> copy(tap = target)
        GraceButtonGesture.LongPress -> copy(longPress = target)
        GraceButtonGesture.DoubleTap -> copy(doubleTap = target)
        GraceButtonGesture.SwipeUp -> copy(swipeUp = target)
        GraceButtonGesture.SwipeDown -> copy(swipeDown = target)
        GraceButtonGesture.SwipeLeft -> copy(swipeLeft = target)
        GraceButtonGesture.SwipeRight -> copy(swipeRight = target)
        GraceButtonGesture.AlphabetDoubleTap -> copy(alphabetDoubleTap = target)
    }

    fun withEnabled(gesture: GraceButtonGesture, enabled: Boolean): GraceButtonSettings {
        val current = target(gesture)
        val action = if (current.action != GraceButtonAction.Disabled) current.action
            else when (gesture) {
                GraceButtonGesture.LongPress -> GraceButtonAction.Settings
                GraceButtonGesture.AlphabetDoubleTap -> GraceButtonAction.LockScreen
                else -> GraceButtonAction.Search
            }
        return withTarget(gesture, current.copy(action = action, enabled = enabled))
    }

    fun encode(): String = JSONObject().apply {
        put("enabled", enabled)
        put("animationsEnabled", animationsEnabled)
        put("searchAnimationDurationMs", searchAnimationDurationMs.coerceIn(100, 1500))
        put("appListAnimationDurationMs", appListAnimationDurationMs.coerceIn(100, 1500))
        put("homeAnimationDurationMs", homeAnimationDurationMs.coerceIn(100, 1500))
        put("popupAnimationDurationMs", popupAnimationDurationMs.coerceIn(100, 1500))
        put("popupAnimationStyle", popupAnimationStyle.name)
        put("swipeSensitivity", swipeSensitivity.coerceIn(50, 200))
        put("protectSwipeUp", protectSwipeUp)
        put("protectSwipeDown", protectSwipeDown)
        put("blockAlphabetBackSwipe", blockAlphabetBackSwipe)
        put("doubleTapIntervalMs", doubleTapIntervalMs?.coerceIn(150, 700))
        val placement = layout.normalized()
        put("layout", JSONObject().put("alignment", placement.alignment.name)
            .put("sideMargin", placement.sideMargin).put("bottomMargin", placement.bottomMargin).put("size", placement.size)
            .put("showOnHome", placement.showOnHome).put("showOnAppList", placement.showOnAppList)
            .put("showOnFeed", placement.showOnFeed).put("showOnWidgets", placement.showOnWidgets))
        GraceButtonGesture.entries.forEach { gesture ->
            val target = target(gesture)
            put(gesture.storageKey, JSONObject().put("action", target.action.name).put("key", target.itemKey)
                .put("enabled", target.active).put("url", target.url))
        }
    }.toString()

    companion object {
        fun homeDefaults() = GraceButtonSettings(
            tap = GraceButtonTarget(GraceButtonAction.Disabled),
            longPress = GraceButtonTarget(GraceButtonAction.Disabled),
            swipeUp = GraceButtonTarget(GraceButtonAction.Search),
            swipeDown = GraceButtonTarget(GraceButtonAction.Notifications),
        )

        fun decode(json: String?, defaults: GraceButtonSettings = GraceButtonSettings()): GraceButtonSettings = runCatching {
            val data = JSONObject(json ?: "{}")
            val layout = data.optJSONObject("layout")
            var settings = defaults.copy(
                enabled = data.optBoolean("enabled", defaults.enabled),
                animationsEnabled = data.optBoolean("animationsEnabled", defaults.animationsEnabled),
                searchAnimationDurationMs = data.optInt("searchAnimationDurationMs", defaults.searchAnimationDurationMs).coerceIn(100, 1500),
                appListAnimationDurationMs = data.optInt("appListAnimationDurationMs", defaults.appListAnimationDurationMs).coerceIn(100, 1500),
                homeAnimationDurationMs = data.optInt("homeAnimationDurationMs", defaults.homeAnimationDurationMs).coerceIn(100, 1500),
                popupAnimationDurationMs = data.optInt("popupAnimationDurationMs", defaults.popupAnimationDurationMs).coerceIn(100, 1500),
                popupAnimationStyle = PopupAnimationStyle.entries.firstOrNull { it.name == data.optString("popupAnimationStyle") }
                    ?: defaults.popupAnimationStyle,
                swipeSensitivity = data.optInt("swipeSensitivity", defaults.swipeSensitivity).coerceIn(50, 200),
                protectSwipeUp = data.optBoolean("protectSwipeUp", defaults.protectSwipeUp),
                protectSwipeDown = data.optBoolean("protectSwipeDown", defaults.protectSwipeDown),
                blockAlphabetBackSwipe = data.optBoolean("blockAlphabetBackSwipe", defaults.blockAlphabetBackSwipe),
                doubleTapIntervalMs = if (data.has("doubleTapIntervalMs") && !data.isNull("doubleTapIntervalMs"))
                    data.optInt("doubleTapIntervalMs", 300).coerceIn(150, 700) else defaults.doubleTapIntervalMs,
                layout = if (layout == null) defaults.layout else GraceButtonLayout(
                    alignment = GraceButtonAlignment.entries.firstOrNull { it.name == layout.optString("alignment") } ?: defaults.layout.alignment,
                    sideMargin = layout.optDouble("sideMargin", defaults.layout.sideMargin.toDouble()).toFloat(),
                    bottomMargin = layout.optDouble("bottomMargin", defaults.layout.bottomMargin.toDouble()).toFloat(),
                    size = layout.optDouble("size", defaults.layout.size.toDouble()).toFloat(),
                    // Old saves only had showOn (Favorites/AppList/Both): they land on
                    // home-only, the new default, until the user opts pages in.
                    showOnHome = layout.optBoolean("showOnHome", defaults.layout.showOnHome),
                    showOnAppList = layout.optBoolean("showOnAppList", defaults.layout.showOnAppList),
                    showOnFeed = layout.optBoolean("showOnFeed", defaults.layout.showOnFeed),
                    showOnWidgets = layout.optBoolean("showOnWidgets", defaults.layout.showOnWidgets),
                ).normalized(),
            )
            GraceButtonGesture.entries.forEach { gesture ->
                val saved = data.optJSONObject(gesture.storageKey) ?: return@forEach
                val fallback = settings.target(gesture)
                val action = GraceButtonAction.entries.firstOrNull { it.name == saved.optString("action") } ?: fallback.action
                settings = settings.withTarget(gesture, GraceButtonTarget(action,
                    saved.optString("key").takeIf { it.isNotBlank() && it != "null" },
                    // Old tap/long-press targets had no enabled field.
                    saved.optBoolean("enabled", action != GraceButtonAction.Disabled),
                    saved.optString("url").takeIf { it.isNotBlank() && it != "null" }))
            }
            settings
        }.getOrDefault(defaults)
    }
}
