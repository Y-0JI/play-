package io.github.y0ji.play.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.y0ji.play.R
import io.github.y0ji.play.ui.components.MxBottomPanel
import java.io.File

@Composable
fun FolderPickerDialog(
    startPath: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val start = remember(startPath) { File(startPath) }
    var current by remember(startPath) { mutableStateOf(start) }
    val entries = remember(current) {
        current.listFiles()
            ?.filter { it.isDirectory && it.canRead() }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
    }

    MxBottomPanel(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.folder_picker_title),
        actions = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.folder_picker_cancel))
            }
            TextButton(onClick = { onPick(current.absolutePath) }) {
                Text(stringResource(R.string.folder_picker_choose))
            }
        }
    ) {
        Text(
            text = current.absolutePath,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        TextButton(
            onClick = { current = current.parentFile ?: current },
            enabled = current != start
        ) {
            Text(stringResource(R.string.folder_picker_up))
        }
        if (entries.isEmpty()) {
            Text(
                text = stringResource(R.string.folder_picker_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
            ) {
                items(entries, key = { it.absolutePath }) { directory ->
                    Text(
                        text = directory.name,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { current = directory }
                            .padding(vertical = 10.dp)
                    )
                }
            }
        }
    }
}
