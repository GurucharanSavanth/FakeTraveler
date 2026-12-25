package cl.coders.faketraveler.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.coders.faketraveler.R
import cl.coders.faketraveler.data.db.SavedRoute
import java.math.RoundingMode

private const val KMH_PER_MPS = 3.6
private val SPEED_KMH = 0.5..10_000.0

@Composable
fun RoutesScreen(vm: LibraryViewModel, onBack: () -> Unit, onSelect: (SavedRoute) -> Unit) {
    val routes by vm.routes.collectAsStateWithLifecycle()
    val importError by vm.importError.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(OpenDocument()) { it?.let(vm::import) }

    SubScreen(
        title = stringResource(R.string.routes),
        onBack = onBack,
        snackbar = rememberUndoSnackbar(vm),
        actions = {
            // Any type: file providers rarely know GPX and would grey the file out.
            TextButton(onClick = { picker.launch(arrayOf("*/*")) }, Modifier.testTag("import-gpx")) {
                Text(stringResource(R.string.import_gpx))
            }
        },
    ) { padding ->
        if (routes?.isEmpty() == true && importError == null) EmptyText(R.string.routes_empty, padding)
        LazyColumn(
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        ) {
            importError?.let { item { Text(it, Modifier.testTag("error"), color = MaterialTheme.colorScheme.error) } }
            items(routes.orEmpty(), key = { it.id }) { route ->
                RouteCard(route, vm::update, { onSelect(route) }, { vm.delete(route) }, Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun RouteCard(
    route: SavedRoute,
    onChange: (SavedRoute) -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
) = Card(modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(route.name, style = MaterialTheme.typography.titleMedium)
        SpeedField(route.speedMps) { if (it != null) onChange(route.copy(speedMps = it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Toggle(R.string.loop, route.loop) { onChange(route.copy(loop = it)) }
            Toggle(R.string.return_trip, route.reverse) { onChange(route.copy(reverse = it)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = onSelect, Modifier.testTag("use-route")) {
                Text(stringResource(R.string.show_on_map))
            }
            IconButton(onClick = onDelete) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete))
            }
        }
    }
}

@Composable
private fun Toggle(label: Int, on: Boolean, onChange: (Boolean) -> Unit) = FilterChip(
    selected = on,
    onClick = { onChange(!on) },
    label = { Text(stringResource(label)) },
    leadingIcon = if (on) {
        { Icon(painterResource(R.drawable.ic_check), contentDescription = null) }
    } else {
        null
    },
)

/** Stored in m/s, shown in km/h. */
@Composable
fun SpeedField(mps: Double?, onChange: (Double?) -> Unit) = NumberField(
    label = stringResource(R.string.speed_kmh),
    value = mps?.let { (it * KMH_PER_MPS).toBigDecimal().setScale(2, RoundingMode.HALF_UP).toDouble() },
    range = SPEED_KMH,
    modifier = Modifier.testTag("speed"),
) { onChange(it?.div(KMH_PER_MPS)) }
