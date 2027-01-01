package com.galaxyrio.gracelauncher.ui.settings

import android.appwidget.AppWidgetManager
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.WidgetUpdatePolicy
import com.galaxyrio.gracelauncher.data.ownWidgetIds
import com.galaxyrio.gracelauncher.platform.requestWidgetUpdate
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import java.util.Date

@Composable
internal fun WidgetScreenSettingsPage(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit, navigate: (SettingsPage) -> Unit) {
    val settings = uiState.settings.widgetScreen
    var columns by remember(settings.columns) { mutableFloatStateOf(settings.columns.toFloat()) }
    val context = LocalContext.current
    var choosingGeneral by rememberSaveable { mutableStateOf(false) }
    var choosingWidget by rememberSaveable { mutableStateOf<Int?>(null) }
    val placedWidgets = remember(uiState.popups, uiState.settings.homeLayout.widgetId) {
        ownWidgetIds(uiState.popups, uiState.settings.homeLayout.widgetId).mapNotNull { id ->
            val info = runCatching { AppWidgetManager.getInstance(context).getAppWidgetInfo(id) }
                .getOrNull() ?: return@mapNotNull null
            id to runCatching { info.loadLabel(context.packageManager) }.getOrDefault(info.provider.className)
        }
    }
    if (choosingGeneral) SettingsSelectionDialog(
        title = stringResource(R.string.widget_update_general),
        items = WidgetUpdatePolicy.Options, selectedItem = settings.defaultUpdatePolicy,
        tag = "widget_update_general", itemKey = { it },
        itemLabel = { widgetUpdatePolicyLabel(it) },
        onSelect = { policy ->
            actions.updateSettings { it.copy(widgetScreen = it.widgetScreen.copy(defaultUpdatePolicy = policy)) }
            choosingGeneral = false
        },
        onDismiss = { choosingGeneral = false },
    )
    choosingWidget?.let { widgetId ->
        SettingsSelectionDialog(
            title = stringResource(R.string.widget_update_policy),
            items = listOf("") + WidgetUpdatePolicy.Options,
            selectedItem = settings.widgetUpdatePolicies[widgetId] ?: "",
            tag = "widget_update_policy:$widgetId", itemKey = { it.ifEmpty { "general" } },
            itemLabel = { policy ->
                if (policy.isEmpty()) stringResource(R.string.widget_update_use_general)
                else widgetUpdatePolicyLabel(policy)
            },
            onSelect = { policy ->
                actions.updateSettings { state ->
                    val next = if (policy.isEmpty())
                        state.widgetScreen.widgetUpdatePolicies - widgetId
                    else state.widgetScreen.widgetUpdatePolicies + (widgetId to policy)
                    state.copy(widgetScreen = state.widgetScreen.copy(widgetUpdatePolicies = next))
                }
                choosingWidget = null
            },
            onDismiss = { choosingWidget = null },
        )
    }
    SettingsScaffold(stringResource(R.string.widget_screen_title), "widget_screen_settings", onBack) { padding ->
        SettingsList(padding) {
            item {
                SettingsFeatureBanner(stringResource(R.string.widget_screen_enable), settings.enabled, "widget_screen_enabled") { enabled ->
                    actions.updateSettings { it.copy(widgetScreen = it.widgetScreen.copy(enabled = enabled)) }
                }
            }
            item {
                SettingsActionItem(stringResource(R.string.widget_screen_edit), stringResource(R.string.desktop_edit_widgets_summary),
                    0, 1, "widget_screen_edit", leading = { SettingsIcon(R.drawable.ms_edit) }) {
                    navigate(SettingsPage.WidgetScreenEditor)
                }
            }
            item { SettingsHeading(stringResource(R.string.desktop_widget_layout)) }
            item {
                SettingsToggleItem(stringResource(R.string.widget_screen_swipe),
                    if (settings.swipeToOpen) null else stringResource(R.string.widget_screen_swipe_disabled),
                    settings.swipeToOpen, 0, 5, "widget_screen_swipe",
                    leading = { SettingsIcon(R.drawable.ms_gesture) }) { enabled ->
                    actions.updateSettings { it.copy(widgetScreen = it.widgetScreen.copy(swipeToOpen = enabled)) }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.home_disable_scrolling), stringResource(R.string.widget_screen_disable_scrolling_summary),
                    settings.disableScrolling, 1, 5, "widget_screen_disable_scrolling",
                    leading = { SettingsIcon(R.drawable.ms_unfold_more) }) { disabled ->
                    actions.updateSettings { it.copy(widgetScreen = it.widgetScreen.copy(disableScrolling = disabled)) }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.favorites_lock_editing), null,
                    settings.editingLocked, 2, 5, "widget_screen_lock_editing",
                    leading = { SettingsIcon(R.drawable.ms_lock) }) { locked ->
                    actions.updateSettings { it.copy(widgetScreen = it.widgetScreen.copy(editingLocked = locked)) }
                }
            }
            item {
                DesignerSegment(3, 5, "widget_screen_columns_item") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        SettingsIcon(R.drawable.ms_view_week)
                        DesignerSlider(stringResource(R.string.widget_screen_columns), columns, 4f, 2f..8f,
                            LocalSettingsStorageState.current.canEdit, "widget_screen_columns", suffix = "",
                            onFinished = { value ->
                                actions.updateSettings { it.copy(widgetScreen = it.widgetScreen.copy(columns = value.toInt().coerceIn(2, 8))) }
                            }) { columns = it }
                    }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.widget_screen_buttons_bottom),
                    stringResource(R.string.widget_screen_buttons_bottom_summary),
                    settings.buttonsAtBottom, 4, 5, "widget_screen_buttons_bottom",
                    leading = { SettingsIcon(R.drawable.ms_expand_more) }) { atBottom ->
                    actions.updateSettings { it.copy(widgetScreen = it.widgetScreen.copy(buttonsAtBottom = atBottom)) }
                }
            }
            item { SettingsHeading(stringResource(R.string.widget_update_heading)) }
            item {
                Text(stringResource(R.string.widget_update_honesty),
                    Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                SettingsActionItem(stringResource(R.string.widget_update_general),
                    widgetUpdatePolicyLabel(settings.defaultUpdatePolicy), 0, 1,
                    "widget_update_general", leading = { SettingsIcon(R.drawable.ms_schedule) }) {
                    choosingGeneral = true
                }
            }
            placedWidgets.forEachIndexed { index, (widgetId, label) ->
                item(key = "widget_update:$widgetId") {
                    val last = settings.widgetLastUpdated[widgetId] ?: 0L
                    val summary = widgetUpdatePolicyLabel(settings.updatePolicyFor(widgetId)) +
                        if (last > 0) " · " + stringResource(R.string.widget_update_last,
                            DateFormat.getTimeFormat(context).format(Date(last))) else ""
                    SettingsActionItem(label, summary, index, placedWidgets.size,
                        "widget_update:$widgetId", leading = { SettingsIcon(R.drawable.ms_update) },
                        trailing = {
                            IconButton(onClick = {
                                if (requestWidgetUpdate(context, widgetId)) {
                                    val now = System.currentTimeMillis()
                                    actions.updateSettings { state ->
                                        state.copy(widgetScreen = state.widgetScreen.copy(
                                            widgetLastUpdated = state.widgetScreen.widgetLastUpdated +
                                                (widgetId to now)))
                                    }
                                }
                            }, modifier = Modifier.testTag("widget_update_now:$widgetId")) {
                                Icon(painterResource(R.drawable.ms_update),
                                    stringResource(R.string.widget_update_now))
                            }
                        }) { choosingWidget = widgetId }
                }
            }
            relatedSettings(navigate,
                SettingsPage.WidgetStacks to R.string.widget_stacks_title,
                SettingsPage.Homepage to R.string.edit_homepage,
                SettingsPage.AgendaAppearance to R.string.settings_agenda_panel,
                SettingsPage.Glance to R.string.settings_glance,
                SettingsPage.TabletsFoldables to R.string.settings_tablets_foldables,
                SettingsPage.GraceButton to R.string.settings_grace_button,
            )
        }
    }
}


@Composable
private fun widgetUpdatePolicyLabel(policy: String): String = when (policy) {
    WidgetUpdatePolicy.Auto -> stringResource(R.string.widget_update_auto)
    WidgetUpdatePolicy.Manual -> stringResource(R.string.widget_update_manual)
    else -> {
        val minutes = policy.toIntOrNull() ?: 0
        if (minutes < 60) pluralStringResource(R.plurals.widget_update_minutes, minutes, minutes)
        else pluralStringResource(R.plurals.widget_update_hours, minutes / 60, minutes / 60)
    }
}
