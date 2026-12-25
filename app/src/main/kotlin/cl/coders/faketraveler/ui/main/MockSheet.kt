package cl.coders.faketraveler.ui.main

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.coders.faketraveler.R
import cl.coders.faketraveler.engine.EngineState
import cl.coders.faketraveler.engine.MockFailure
import cl.coders.faketraveler.engine.geo.GeoPoint
import cl.coders.faketraveler.ui.Screen
import cl.coders.faketraveler.ui.SetupStatus
import cl.coders.faketraveler.ui.SignedDecimalKeyboard
import cl.coders.faketraveler.ui.SpeedField
import cl.coders.faketraveler.ui.plain
import cl.coders.faketraveler.ui.theme.CoordinateStyle

@Composable
fun MockSheet(vm: MainViewModel, onOpen: (Screen) -> Unit, modifier: Modifier = Modifier) {
    val state by vm.state.collectAsStateWithLifecycle()
    val engine by vm.engineState.collectAsStateWithLifecycle()
    Column(
        modifier
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState()) // landscape, or large text
            .padding(bottom = 16.dp)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ModePicker(state.mode, vm::setMode)
        when (state.mode) {
            MockMode.FIXED -> FixedForm(state, vm)
            MockMode.ROUTE -> RouteForm(state, vm)
            MockMode.GPX -> GpxForm(state.selected) { onOpen(Screen.ROUTES) }
        }
        if (state.badLink) ErrorText(stringResource(R.string.error_link))
        (engine as? EngineState.Failed)?.let { FailureRow(it.failure) { onOpen(Screen.SETUP) } }
        ActionRow(state, engine as? EngineState.Running, vm) { onOpen(Screen.SETUP) }
    }
}

@Composable
private fun ModePicker(selected: MockMode, onSelect: (MockMode) -> Unit) =
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        MockMode.entries.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                shape = SegmentedButtonDefaults.itemShape(index, MockMode.entries.size),
                modifier = Modifier.testTag("mode-$mode"),
            ) {
                Text(
                    stringResource(
                        when (mode) {
                            MockMode.FIXED -> R.string.mode_fixed
                            MockMode.ROUTE -> R.string.mode_route
                            MockMode.GPX -> R.string.mode_gpx
                        },
                    ),
                )
            }
        }
    }

@Composable
private fun FixedForm(state: MainUiState, vm: MainViewModel) {
    var naming by rememberSaveable { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val field = Modifier.weight(1f)
        CoordinateField(true, state.latText, state.latInvalid, field.testTag("lat"), vm::onLatChange)
        CoordinateField(false, state.lonText, state.lonInvalid, field.testTag("lon"), vm::onLonChange)
        IconButton(
            onClick = { naming = true },
            enabled = state.point != null,
            modifier = Modifier.padding(top = 12.dp).testTag("save-bookmark"),
        ) { Icon(painterResource(R.drawable.ic_bookmark_add), stringResource(R.string.save_bookmark)) }
    }
    if (naming) {
        BookmarkDialog(onDismiss = { naming = false }) {
            vm.saveBookmark(it)
            naming = false
        }
    }
}

@Composable
private fun CoordinateField(
    latitude: Boolean,
    text: String,
    invalid: Boolean,
    modifier: Modifier,
    onChange: (String) -> Unit,
) {
    val range = if (latitude) GeoPoint.LAT_RANGE else GeoPoint.LON_RANGE
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        label = { Text(stringResource(if (latitude) R.string.latitude else R.string.longitude)) },
        textStyle = CoordinateStyle,
        isError = invalid,
        supportingText = if (invalid) {
            { Text(stringResource(R.string.range_hint, range.start.plain(), range.endInclusive.plain())) }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = SignedDecimalKeyboard,
        modifier = modifier,
    )
}

@Composable
private fun BookmarkDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_bookmark)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.bookmark_name)) },
                singleLine = true,
                modifier = Modifier.testTag("bookmark-name"),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(name) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun RouteForm(state: MainUiState, vm: MainViewModel) {
    val count = state.waypoints.size
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (count < 2) {
                stringResource(
                    R.string.route_hint
                )
            } else {
                pluralStringResource(R.plurals.route_points, count, count)
            },
            modifier = Modifier.weight(1f).testTag("route-status"),
        )
        IconButton(onClick = vm::undoWaypoint, enabled = count > 0) {
            Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.route_undo))
        }
        IconButton(onClick = vm::clearWaypoints, enabled = count > 0) {
            Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.route_clear))
        }
    }
    SpeedField(state.speedMps, vm::setSpeed)
}

@Composable
private fun GpxForm(selected: SelectedRoute?, onChoose: () -> Unit) = Row(
    verticalAlignment = Alignment.CenterVertically
) {
    Text(selected?.route?.name ?: stringResource(R.string.no_route_selected), Modifier.weight(1f), maxLines = 2)
    FilledTonalButton(
        onClick = onChoose,
        Modifier.testTag("choose-route")
    ) { Text(stringResource(R.string.choose_route)) }
}

@Composable
private fun ErrorText(message: String, modifier: Modifier = Modifier) =
    Text(
        message,
        modifier.testTag("error").semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error,
    )

@Composable
private fun FailureRow(failure: MockFailure, onFix: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    val message = when (failure) {
        MockFailure.MOCK_APP_NOT_SELECTED -> R.string.error_mock_app
        MockFailure.PROVIDER_REJECTED -> R.string.error_provider
        MockFailure.ROUTE_UNAVAILABLE -> R.string.error_route
    }
    ErrorText(stringResource(message), Modifier.weight(1f))
    if (failure != MockFailure.ROUTE_UNAVAILABLE) TextButton(onClick = onFix) { Text(stringResource(R.string.fix)) }
}

@Composable
private fun ActionRow(state: MainUiState, running: EngineState.Running?, vm: MainViewModel, onSetup: () -> Unit) {
    val context = LocalContext.current
    val start = { if (SetupStatus.read(context).ready) vm.start() else onSetup() }
    // The primary button squares off from a pill while live.
    val corner by animateDpAsState(
        if (running == null) 28.dp else 16.dp,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow),
        label = "corner",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val tall = Modifier.heightIn(min = 56.dp)
        Button(
            onClick = if (running == null) start else vm::stop,
            enabled = running != null || state.request != null,
            shape = RoundedCornerShape(corner),
            modifier = tall.weight(1f).testTag("start-stop"),
        ) { Text(stringResource(if (running == null) R.string.start else R.string.stop)) }
        if (running != null && running.track.isNotEmpty()) {
            FilledTonalButton(onClick = vm::togglePause, modifier = tall.testTag("pause")) {
                val (icon, label) = if (running.paused) {
                    R.drawable.ic_play to R.string.resume
                } else {
                    R.drawable.ic_pause to R.string.pause
                }
                Icon(painterResource(icon), stringResource(label))
            }
        }
        if (running != null && state.request != null && state.request != state.started) {
            FilledTonalButton(
                onClick = start,
                modifier = tall.testTag("apply")
            ) { Text(stringResource(R.string.apply)) }
        }
    }
}
