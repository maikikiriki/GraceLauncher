package com.galaxyrio.gracelauncher.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.FeedScreenSettings
import com.galaxyrio.gracelauncher.ui.HeightTarget
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.overlays.AdjustHeightItem

internal fun LauncherActions.updateFeed(change: FeedScreenSettings.() -> FeedScreenSettings) =
    updateSettings { it.copy(feedScreen = it.feedScreen.change()) }

@Composable
internal fun FeedSettings(uiState: LauncherUiState, actions: LauncherActions, back: () -> Unit, navigate: (SettingsPage) -> Unit) {
    val feed = uiState.settings.feedScreen
    var choosingInterval by rememberSaveable { mutableStateOf(false) }
    var choosingIconsHorizontal by rememberSaveable { mutableStateOf(false) }
    if (choosingIconsHorizontal) SettingsSelectionDialog(
        title = stringResource(R.string.feed_icons_horizontal),
        items = listOf("start", "center", "end"),
        selectedItem = feed.iconsHorizontal, tag = "feed_icons_horizontal",
        itemKey = { it }, itemLabel = { feedIconsHorizontalLabel(it) },
        onSelect = { value ->
            actions.updateFeed { copy(iconsHorizontal = value) }
            choosingIconsHorizontal = false
        },
        onDismiss = { choosingIconsHorizontal = false },
    )
    if (choosingInterval) SettingsSelectionDialog(
        title = stringResource(R.string.feed_sync_frequency), items = FeedScreenSettings.SyncIntervalOptions,
        selectedItem = feed.syncIntervalMinutes, tag = "feed_sync_interval",
        itemKey = { it.toString() }, itemLabel = { feedSyncLabel(it) },
        onSelect = { minutes ->
            actions.updateFeed { copy(syncIntervalMinutes = minutes) }
            choosingInterval = false
        },
        onDismiss = { choosingInterval = false },
    )
    SettingsScaffold(stringResource(R.string.settings_feed_screen), "feed_screen_settings", back) { padding ->
        SettingsList(padding) {
            val count = 6
            item {
                SettingsFeatureBanner(stringResource(R.string.feed_enable), feed.enabled, "feed_screen_enabled") { value ->
                    actions.updateFeed { copy(enabled = value) }
                }
            }
            item {
                SettingsActionItem(stringResource(R.string.feed_edit), null, 0, count, "feed_screen_edit",
                    leading = { SettingsIcon(R.drawable.ms_edit) }) { navigate(SettingsPage.FeedEditor) }
            }
            item {
                SettingsActionItem(stringResource(R.string.feed_appearance), null, 1, count, "feed_appearance",
                    leading = { SettingsIcon(R.drawable.ms_palette) }) { navigate(SettingsPage.FeedAppearance) }
            }
            item {
                SettingsToggleItem(stringResource(R.string.feed_swipe),
                    if (feed.swipeToOpen) null else stringResource(R.string.feed_swipe_hint),
                    feed.swipeToOpen, 2, count, "feed_screen_swipe",
                    leading = { SettingsIcon(R.drawable.ms_gesture) }) { value ->
                    actions.updateFeed { copy(swipeToOpen = value) }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.feed_direct_original), stringResource(R.string.feed_direct_original_hint),
                    feed.directOpenOriginal, 3, count, "feed_direct_original",
                    leading = { SettingsIcon(R.drawable.ms_open_in_new) }) { value ->
                    actions.updateFeed { copy(directOpenOriginal = value) }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.feed_translate_spanish),
                    stringResource(R.string.feed_translate_spanish_hint),
                    feed.translateToSpanish, 4, count, "feed_translate_spanish",
                    leading = { SettingsIcon(R.drawable.ms_language) }) { value ->
                    actions.updateFeed { copy(translateToSpanish = value) }
                }
            }
            animatedSettingsItem("feed_sync_frequency") {
                SettingsActionItem(stringResource(R.string.feed_sync_frequency),
                    stringResource(R.string.feed_sync_summary, feedSyncLabel(feed.syncIntervalMinutes)),
                    count - 1, count, "feed_sync_frequency", leading = { SettingsIcon(R.drawable.ms_schedule) }) {
                    choosingInterval = true
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.feed_adaptive_reader),
                    stringResource(R.string.feed_adaptive_reader_hint), feed.adaptiveReader,
                    0, 1, "feed_adaptive_reader") { value ->
                    actions.updateFeed { copy(adaptiveReader = value) }
                }
            }
            item { FeedModelSettings() }
            item { SettingsHeading(stringResource(R.string.feed_icons_position)) }
            item { FeedIconsPreview(feed) }
            item {
                SettingsToggleItem(stringResource(R.string.feed_icons_bottom),
                    stringResource(R.string.feed_icons_bottom_hint),
                    feed.iconsAtBottom, 0, 5, "feed_icons_bottom",
                    leading = { SettingsIcon(R.drawable.ms_settings) }) { value ->
                    actions.updateFeed { copy(iconsAtBottom = value) }
                }
            }
            item {
                SettingsActionItem(stringResource(R.string.feed_icons_horizontal),
                    feedIconsHorizontalLabel(feed.iconsHorizontal), 1, 5, "feed_icons_horizontal",
                    leading = { SettingsIcon(R.drawable.ms_category) }) {
                    choosingIconsHorizontal = true
                }
            }
            item {
                ListSpacingSlider(stringResource(R.string.feed_icons_offset_x), feed.iconsOffsetXDp, 0,
                    -160..160, 2, 5, "feed_icons_offset_x", suffix = "dp", centered = true,
                    onPreview = { value -> actions.updateFeed { copy(iconsOffsetXDp = value) } }) { value ->
                    actions.updateFeed { copy(iconsOffsetXDp = value) } }
            }
            item {
                ListSpacingSlider(stringResource(R.string.feed_icons_offset_y), feed.iconsOffsetYDp, 0,
                    -240..240, 3, 5, "feed_icons_offset_y", suffix = "dp", centered = true,
                    onPreview = { value -> actions.updateFeed { copy(iconsOffsetYDp = value) } }) { value ->
                    actions.updateFeed { copy(iconsOffsetYDp = value) } }
            }
            item {
                SettingsActionItem(stringResource(R.string.feed_icons_reset), null, 4, 5,
                    "feed_icons_reset", leading = { SettingsIcon(R.drawable.ms_settings) }) {
                    actions.updateFeed { copy(iconsAtBottom = false, iconsHorizontal = "end",
                        iconsOffsetXDp = 0, iconsOffsetYDp = 0) }
                }
            }
            item { FeedSourcesSection(uiState, actions) }
        }
    }
}

@Composable
private fun feedSyncLabel(minutes: Int): String = when {
    minutes == 0 -> stringResource(R.string.feed_sync_manual)
    minutes < 60 -> pluralStringResource(R.plurals.feed_sync_minutes, minutes, minutes)
    else -> pluralStringResource(R.plurals.feed_sync_hours, minutes / 60, minutes / 60)
}

@Composable
internal fun FeedEditor(uiState: LauncherUiState, actions: LauncherActions, back: () -> Unit) {
    val feed = uiState.settings.feedScreen
    SettingsScaffold(stringResource(R.string.feed_edit), "feed_editor", back) { padding ->
        SettingsList(padding) {
            item {
                SettingsFeatureBanner(stringResource(R.string.app_list_align_with_home), feed.alignWithHome, "feed_align") { value ->
                    actions.updateFeed { copy(alignWithHome = value) }
                }
            }
            if (!feed.alignWithHome) item { AdjustHeightItem(uiState, actions, HeightTarget.FeedScreen) }
        }
    }
}


@Composable
private fun feedIconsHorizontalLabel(value: String): String = stringResource(when (value) {
    "start" -> R.string.feed_icons_start
    "center" -> R.string.feed_icons_center
    else -> R.string.feed_icons_end
})

/** Live mini preview of where the three feed icons group will sit. */
@Composable
private fun FeedIconsPreview(feed: FeedScreenSettings) {
    val alignment = when (feed.iconsHorizontal) {
        "start" -> if (feed.iconsAtBottom) Alignment.BottomStart else Alignment.TopStart
        "center" -> if (feed.iconsAtBottom) Alignment.BottomCenter else Alignment.TopCenter
        else -> if (feed.iconsAtBottom) Alignment.BottomEnd else Alignment.TopEnd
    }
    Surface(shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().height(140.dp).testTag("feed_icons_preview")) {
        Box(Modifier.padding(16.dp)) {
            Row(modifier = Modifier.align(alignment)
                    .offset(x = (feed.iconsOffsetXDp / 2).dp, y = (feed.iconsOffsetYDp / 2).dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = {}, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ms_category), contentDescription = null)
                }
                FilledTonalIconButton(onClick = {}, modifier = Modifier.size(48.dp)) {
                    Text("+/-", style = MaterialTheme.typography.titleMedium)
                }
                FilledTonalIconButton(onClick = {}, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ms_settings), contentDescription = null)
                }
            }
        }
    }
}
