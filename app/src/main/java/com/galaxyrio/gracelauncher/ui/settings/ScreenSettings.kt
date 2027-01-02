package com.galaxyrio.gracelauncher.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.RightScreen
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState

@Composable
internal fun ScreenSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit) {
    SettingsScaffold(stringResource(R.string.desktop_page_behavior), "settings_screens", onBack) { padding ->
        SettingsList(padding) {
            item { Spacer(Modifier.height(24.dp)) }
            item {
                SettingsToggleItem(stringResource(R.string.settings_allow_screen_rotation),
                    stringResource(R.string.settings_allow_screen_rotation_summary), uiState.settings.allowScreenRotation,
                    0, 4, "allow_screen_rotation") { enabled ->
                    actions.updateSettings { it.copy(allowScreenRotation = enabled) }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.settings_remember_screen_position),
                    stringResource(R.string.settings_remember_screen_position_summary), uiState.settings.rememberScreenPosition,
                    1, 4, "remember_screen_position") { enabled ->
                    actions.updateSettings { it.copy(rememberScreenPosition = enabled) }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.vista_page_indicator),
                    stringResource(R.string.vista_page_indicator_hint), uiState.settings.listAppearance.showPageIndicator,
                    2, 4, "vista_page_indicator") { enabled ->
                    actions.updateSettings { it.copy(listAppearance = it.listAppearance.copy(showPageIndicator = enabled)) }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.vista_page_indicator_haptics),
                    stringResource(R.string.vista_page_indicator_haptics_hint), uiState.settings.listAppearance.pageIndicatorHaptics,
                    3, 4, "vista_page_indicator_haptics") { enabled ->
                    actions.updateSettings { it.copy(listAppearance = it.listAppearance.copy(pageIndicatorHaptics = enabled)) }
                }
            }
        }
    }
}

private enum class RightScreenChoice(val title: Int, val screen: RightScreen? = null) {
    None(R.string.settings_none, RightScreen.None),
    Widget(R.string.widget_screen_title, RightScreen.Widget),
    Feed(R.string.settings_feed_screen),
    Status(R.string.settings_status_screen),
    AppList(R.string.settings_folder_app_list, RightScreen.AppList),
}

@Composable
internal fun TabletsFoldablesSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit, navigate: (SettingsPage) -> Unit) {
    val list = uiState.settings.listAppearance
    val selected = RightScreenChoice.entries.first { it.screen == list.rightScreen }
    var showChoices by rememberSaveable { mutableStateOf(false) }
    if (showChoices && !list.fullWidthLandscape && !list.dualColumnHome) {
        SettingsSelectionDialog(
            title = stringResource(R.string.settings_right_screen), items = RightScreenChoice.entries,
            selectedItem = selected, tag = "right_screen", itemKey = { it.name },
            itemLabel = { stringResource(it.title) }, itemEnabled = { it.screen != null },
            onSelect = { choice ->
                choice.screen?.let { screen ->
                    actions.updateSettings { it.copy(listAppearance = it.listAppearance.copy(rightScreen = screen)) }
                    showChoices = false
                }
            },
            onDismiss = { showChoices = false },
        )
    }
    SettingsScaffold(stringResource(R.string.settings_tablets_foldables), "tablets_foldables_settings", onBack) { padding ->
        SettingsList(padding) {
            item { SettingsHeading(stringResource(R.string.home_layout_heading)) }
            val layoutCount = if (list.fullWidthLandscape) 1 else if (list.dualColumnHome) 2 else 3
            item {
                SettingsToggleItem(stringResource(R.string.settings_full_width_landscape),
                    stringResource(R.string.settings_full_width_landscape_summary), list.fullWidthLandscape,
                    0, layoutCount, "full_width_landscape",
                    leading = { SettingsIcon(R.drawable.ms_splitscreen_landscape) }) { enabled ->
                    actions.updateSettings { it.copy(listAppearance = it.listAppearance.copy(fullWidthLandscape = enabled)) }
                }
            }
            if (!list.fullWidthLandscape) item {
                SettingsToggleItem(stringResource(R.string.settings_dual_column_home), null, list.dualColumnHome,
                    1, layoutCount, "dual_column_home",
                    leading = { SettingsIcon(R.drawable.ms_splitscreen_landscape) }) { enabled ->
                    actions.updateSettings { it.copy(listAppearance = it.listAppearance.copy(dualColumnHome = enabled)) }
                }
            }
            if (!list.fullWidthLandscape && !list.dualColumnHome) animatedSettingsItem("right_screen") {
                SettingsActionItem(stringResource(R.string.settings_right_screen), stringResource(selected.title),
                    2, layoutCount, "right_screen", leading = { SettingsIcon(R.drawable.ms_horizontal_align_right) }) { showChoices = true }
            }
            item { SettingsHeading(stringResource(R.string.desktop_screen_rotation)) }
            item {
                SettingsActionItem(stringResource(R.string.desktop_page_behavior), stringResource(R.string.desktop_page_behavior_summary),
                    0, 1, "lab_open_screens", leading = { SettingsIcon(R.drawable.ms_history_2) }) { navigate(SettingsPage.Screens) }
            }
            relatedSettings(navigate,
                SettingsPage.HomeScreen to R.string.settings_home_screen,
                SettingsPage.AppListSettings to R.string.settings_folder_app_list,
                SettingsPage.WidgetScreen to R.string.widget_screen_title,
            )
        }
    }
}
