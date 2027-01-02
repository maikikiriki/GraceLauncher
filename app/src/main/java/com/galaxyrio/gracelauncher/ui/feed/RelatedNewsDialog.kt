package com.galaxyrio.gracelauncher.ui.feed

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.*

@Composable
internal fun RelatedNewsDialog(article: FeedArticle, candidates: List<FeedArticle>,
    onClose: () -> Unit, onOpen: (FeedArticle) -> Unit) {
    val related = remember(article, candidates) { relatedFeedArticles(article, candidates) }
    val sources = remember(article, related) { listOf(article) + related }
    var evidence by remember(sources) { mutableStateOf<List<FeedEvidence>?>(null) }
    var question by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onClose,
        title = { Text(stringResource(R.string.vista_feed_related)) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.vista_feed_related_hint), style = MaterialTheme.typography.bodySmall)
                Text(article.source, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(article.title, style = MaterialTheme.typography.titleMedium)
                Text(article.summary, style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider()
                Text(stringResource(R.string.vista_comparison_explanation), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { evidence = compareFeedSnippets(sources) }) {
                    Text(stringResource(R.string.vista_comparison_summary))
                }
                OutlinedTextField(question, { question = it.take(240); evidence = null },
                    modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.vista_comparison_question)) })
                TextButton(enabled = question.isNotBlank(),
                    onClick = { evidence = questionFeedSnippets(sources, question) }) {
                    Text(stringResource(R.string.vista_comparison_find))
                }
                evidence?.let { matches ->
                    if (matches.isEmpty()) Text(stringResource(R.string.vista_comparison_no_evidence))
                    matches.forEach { result ->
                        Text(result.article.source, style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary)
                        Text(result.excerpt, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { onOpen(result.article) }) {
                            Text(stringResource(R.string.vista_feed_open_related))
                        }
                    }
                    HorizontalDivider()
                }
                if (related.isEmpty()) Text(stringResource(R.string.vista_feed_related_empty))
                related.forEach { other ->
                    Text(other.source, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(other.title, style = MaterialTheme.typography.titleMedium)
                    Text(other.summary, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { onOpen(other) }) {
                        Text(stringResource(R.string.vista_feed_open_related))
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.settings_cancel)) } })
}
