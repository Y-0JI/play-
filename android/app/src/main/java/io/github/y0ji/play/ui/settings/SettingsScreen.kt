package io.github.y0ji.play.ui.settings

import android.os.Environment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.y0ji.play.BuildConfig
import io.github.y0ji.play.R
import io.github.y0ji.play.core.coreVersion
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onRootsChanged: () -> Unit,
    viewModel: SettingsViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var pickerVisible by rememberSaveable { mutableStateOf(false) }
    var subtitleSize by remember(settings.subtitleSize) {
        mutableFloatStateOf(settings.subtitleSize.toFloat())
    }
    val coreVersionText = remember { runCatching { coreVersion() }.getOrDefault("-") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = stringResource(R.string.back)
                )
            }
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                fontSize = 18.sp
            )
        }
        HorizontalDivider()

        SettingsCard {
            SectionTitle(R.string.settings_decoder)
            ChoiceRow(
                label = stringResource(R.string.settings_decoder_hw),
                selected = settings.decoderMode == "hw",
                onSelect = { viewModel.setDecoderMode("hw") }
            )
            ChoiceRow(
                label = stringResource(R.string.settings_decoder_hw_plus),
                selected = settings.decoderMode == "hw+",
                onSelect = { viewModel.setDecoderMode("hw+") }
            )
            ChoiceRow(
                label = stringResource(R.string.settings_decoder_sw),
                selected = settings.decoderMode == "sw",
                onSelect = { viewModel.setDecoderMode("sw") }
            )
            Hint(R.string.settings_decoder_hint)
        }

        SettingsCard {
            SectionTitle(R.string.settings_theme)
            ChoiceRow(
                label = stringResource(R.string.settings_theme_system),
                selected = settings.theme == "system",
                onSelect = { viewModel.setTheme("system") }
            )
            ChoiceRow(
                label = stringResource(R.string.settings_theme_dark),
                selected = settings.theme == "dark",
                onSelect = { viewModel.setTheme("dark") }
            )
            ChoiceRow(
                label = stringResource(R.string.settings_theme_light),
                selected = settings.theme == "light",
                onSelect = { viewModel.setTheme("light") }
            )
        }

        SettingsCard {
            SectionTitle(R.string.settings_subtitle_size)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_subtitle_value, subtitleSize.roundToInt()),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Slider(
                value = subtitleSize,
                onValueChange = { subtitleSize = it },
                onValueChangeFinished = { viewModel.setSubtitleSize(subtitleSize.roundToInt()) },
                valueRange = 12f..32f,
                steps = 19
            )
            Hint(R.string.settings_subtitle_hint)
        }

        SettingsCard {
            SectionTitle(R.string.settings_resume)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_resume))
                    Hint(R.string.settings_resume_hint)
                }
                Switch(
                    checked = settings.resumeEnabled,
                    onCheckedChange = viewModel::setResumeEnabled
                )
            }
        }

        SettingsCard {
            SectionTitle(R.string.settings_extra_roots)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_extra_roots_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { pickerVisible = true }) {
                    Text(stringResource(R.string.settings_add_folder))
                }
            }
            if (settings.extraRoots.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_extra_roots_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                settings.extraRoots.forEach { path ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = path,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                viewModel.removeRoot(path, onRootsChanged)
                            }
                        ) {
                            Text(stringResource(R.string.settings_remove_folder))
                        }
                    }
                }
            }
        }

        SettingsCard {
            SectionTitle(R.string.settings_about)
            Text(
                text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = stringResource(R.string.settings_core_version, coreVersionText),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = stringResource(R.string.settings_license),
                style = MaterialTheme.typography.bodySmall
            )
        }

        Spacer(Modifier.height(24.dp))
    }

    if (pickerVisible) {
        FolderPickerDialog(
            startPath = Environment.getExternalStorageDirectory().absolutePath,
            onPick = { path ->
                pickerVisible = false
                viewModel.addRoot(path, onRootsChanged)
            },
            onDismiss = { pickerVisible = false }
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            content = content
        )
    }
}

@Composable
private fun SectionTitle(title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun Hint(text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(text = label)
    }
}
