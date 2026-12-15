package io.github.y0ji.play.ui.about

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.y0ji.play.BuildConfig
import io.github.y0ji.play.R
import io.github.y0ji.play.core.coreVersion

private data class LicenseEntry(
    val name: Int,
    val url: Int
)

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val coreVersionText = remember { runCatching { coreVersion() }.getOrDefault("-") }
    val licenses = listOf(
        LicenseEntry(R.string.about_license_mpv, R.string.about_url_mpv),
        LicenseEntry(R.string.about_license_ffmpeg, R.string.about_url_ffmpeg),
        LicenseEntry(R.string.about_license_ass, R.string.about_url_ass),
        LicenseEntry(R.string.about_license_uniffi, R.string.about_url_uniffi),
        LicenseEntry(R.string.about_license_coil, R.string.about_url_coil)
    )

    fun openSource(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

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
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.back))
            }
            Text(
                text = stringResource(R.string.about_title),
                style = MaterialTheme.typography.headlineSmall
            )
        }
        HorizontalDivider()

        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = stringResource(R.string.settings_core_version, coreVersionText),
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.about_tagline),
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.settings_license),
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.about_licenses),
            style = MaterialTheme.typography.titleMedium
        )
        licenses.forEach { entry ->
            val url = stringResource(entry.url)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { openSource(url) }
                    .padding(vertical = 10.dp)
            ) {
                Text(
                    text = stringResource(entry.name),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
