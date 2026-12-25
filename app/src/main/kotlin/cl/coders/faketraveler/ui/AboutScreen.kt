package cl.coders.faketraveler.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cl.coders.faketraveler.R

private const val SOURCE_URL = "https://github.com/mcastillof/FakeTraveler"
private const val OSM_URL = "https://www.openstreetmap.org/copyright"

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    SubScreen(stringResource(R.string.about), onBack) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.about_version, version))
            Text(stringResource(R.string.about_what))
            Text(stringResource(R.string.about_privacy))
            Text(stringResource(R.string.about_license))
            Text(stringResource(R.string.about_map))
            for ((label, url) in listOf(R.string.about_source to SOURCE_URL, R.string.about_osm to OSM_URL)) {
                // openUri throws when no browser is installed, which is a normal state on some devices.
                TextButton(onClick = { runCatching { links.openUri(url) } }) { Text(stringResource(label)) }
            }
        }
    }
}
