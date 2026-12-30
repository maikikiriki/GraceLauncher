package com.galaxyrio.gracelauncher.ui.search

import android.text.format.DateFormat
import android.text.format.Formatter
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.ScheduleEvent
import com.galaxyrio.gracelauncher.data.SearchFile
import com.galaxyrio.gracelauncher.data.localBoundary
import com.galaxyrio.gracelauncher.platform.SearchLauncher
import com.galaxyrio.gracelauncher.ui.theme.LocalLauncherAppearance
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun SearchGlyph(modifier: Modifier, @DrawableRes icon: Int) {
    Surface(modifier.size(40.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        Box(contentAlignment = Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(24.dp)) }
    }
}

@Composable
internal fun ContactActions(number: String, tag: String, onLaunched: () -> Unit) {
    val context = LocalContext.current
    val tint = LocalLauncherAppearance.current.text
    fun launch(opened: Boolean) {
        if (opened) onLaunched() else Toast.makeText(context, R.string.app_unavailable, Toast.LENGTH_SHORT).show()
    }
    IconButton(onClick = { launch(SearchLauncher.dial(context, number)) }, modifier = Modifier.testTag("$tag:dial")) {
        Icon(painterResource(R.drawable.search_dial), stringResource(R.string.search_dial), tint = tint)
    }
    IconButton(onClick = { launch(SearchLauncher.sms(context, number)) }, modifier = Modifier.testTag("$tag:sms")) {
        Icon(painterResource(R.drawable.search_sms), stringResource(R.string.search_sms), tint = tint)
    }
}

@Composable
internal fun eventSubtitle(event: ScheduleEvent): String {
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val start = event.localBoundary(event.startsAt, zone).atZone(zone)
    val date = start.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale))
    val time = if (event.isAllDay) stringResource(R.string.all_day)
        else start.format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a", locale))
    return listOfNotNull("$date $time", event.location?.takeIf(String::isNotBlank), event.calendarName?.takeIf(String::isNotBlank))
        .joinToString(" · ")
}

@Composable
internal fun fileSubtitle(file: SearchFile): String {
    val size = when {
        file.directory -> stringResource(R.string.search_in_folder)
        file.size >= 0 -> Formatter.formatShortFileSize(LocalContext.current, file.size)
        else -> null
    }
    return listOfNotNull(file.folder.takeIf(String::isNotBlank), size).joinToString(" · ")
}
