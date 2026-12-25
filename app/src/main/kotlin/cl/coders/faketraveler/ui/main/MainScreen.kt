package cl.coders.faketraveler.ui.main

import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.coders.faketraveler.R
import cl.coders.faketraveler.engine.EngineState
import cl.coders.faketraveler.engine.geo.format
import cl.coders.faketraveler.ui.EmptyText
import cl.coders.faketraveler.ui.Screen
import cl.coders.faketraveler.ui.theme.CoordinateStyle
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel, onOpen: (Screen) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val engine by vm.engineState.collectAsStateWithLifecycle()
    val running = engine as? EngineState.Running
    val live = running?.fix?.point
    var offline by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var sheetHeight by remember { mutableIntStateOf(0) }
    val scaffold = rememberBottomSheetScaffoldState(
        rememberStandardBottomSheetState(initialValue = SheetValue.Expanded),
    )
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val error = engine is EngineState.Failed || state.badLink
    LaunchedEffect(error) { if (error) scaffold.bottomSheetState.expand() } // it is shown in there

    BottomSheetScaffold(
        scaffoldState = scaffold,
        sheetPeekHeight = 112.dp + navigationBar, // handle and mode picker
        sheetContent = { MockSheet(vm, onOpen, Modifier.onSizeChanged { sheetHeight = it.height }) },
    ) {
        Box(Modifier.fillMaxSize()) { // full-bleed: the map runs under the sheet and the bars
            MapLayer(vm, state, running, mapInsets(sheetHeight), attempt) { offline = it }
            TopChips(
                running = running,
                onRetry = if (offline) { { attempt++ } } else { null },
                onLive = { live?.let { vm.focusOn(listOf(it)) } },
                onOpen = onOpen,
            )
            LocateButton(scaffold.bottomSheetState, Modifier.align(Alignment.TopEnd)) {
                vm.focusOn(listOfNotNull(live).ifEmpty { state.track }.ifEmpty { listOfNotNull(state.point) })
            }
        }
    }
}

@Composable
private fun MapLayer(
    vm: MainViewModel,
    state: MainUiState,
    running: EngineState.Running?,
    insets: MapInsets,
    attempt: Int,
    onOffline: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    if (!remember { canDrawMap(context) }) {
        EmptyText(R.string.map_unsupported, PaddingValues(top = 96.dp))
        return
    }
    val description = stringResource(R.string.map_description)
    MockMap(
        content = MapContent(
            target = state.point.takeIf { state.mode == MockMode.FIXED },
            live = running?.fix?.point,
            track = running?.track?.ifEmpty { null } ?: state.track,
            dots = if (state.mode == MockMode.ROUTE) state.waypoints else emptyList(),
            focus = state.focus,
        ),
        callbacks = MapCallbacks(vm::onMapTap, vm::onMapLongPress, vm::onFocused, onOffline),
        insets = insets,
        attempt = attempt,
        modifier = Modifier.fillMaxSize().semantics { contentDescription = description },
    )
}

/** Some budget Android 8 phones stop at OpenGL ES 2, where MapLibre crashes the whole process. */
private fun canDrawMap(context: Context): Boolean =
    context.getSystemService(ActivityManager::class.java).deviceConfigurationInfo.reqGlEsVersion >= 0x30000

@Composable
private fun mapInsets(sheetHeight: Int): MapInsets = with(LocalDensity.current) {
    MapInsets(
        top = WindowInsets.statusBars.getTop(this) + 108.dp.roundToPx(), // both rows of chips
        bottom = sheetHeight + 48.dp.roundToPx(), // plus the drag handle
        side = 32.dp.roundToPx(),
    )
}

@Composable
private fun TopChips(
    running: EngineState.Running?,
    onRetry: (() -> Unit)?,
    onLive: () -> Unit,
    onOpen: (Screen) -> Unit,
) {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current
    Column(
        Modifier.fillMaxWidth().padding(
            top = insets.calculateTopPadding(),
            start = insets.calculateStartPadding(direction) + 10.dp,
            end = insets.calculateEndPadding(direction) + 10.dp,
        ),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            MapChip(stringResource(R.string.bookmarks), "open-bookmarks") { onOpen(Screen.BOOKMARKS) }
            MapChip(stringResource(R.string.routes), "open-routes") { onOpen(Screen.ROUTES) }
            Spacer(Modifier.weight(1f))
            FilledTonalIconButton(onClick = { onOpen(Screen.SETTINGS) }, Modifier.testTag("open-settings")) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
            }
        }
        running?.let { LiveChip(it, onLive) }
        onRetry?.let { MapChip(stringResource(R.string.map_offline), "retry-map", it) }
    }
}

@Composable
private fun MapChip(label: String, tag: String, onClick: () -> Unit) = AssistChip(
    onClick = onClick,
    label = { Text(label) },
    colors = AssistChipDefaults.assistChipColors(MaterialTheme.colorScheme.surfaceContainerHigh),
    modifier = Modifier.testTag(tag),
)

@Composable
private fun LiveChip(running: EngineState.Running, onClick: () -> Unit) {
    val at = running.fix?.point?.format()
    val description = at?.let {
        stringResource(if (running.paused) R.string.notification_paused else R.string.live_description, it)
    }
    AssistChip(
        onClick = onClick,
        label = {
            val text = when {
                at == null -> stringResource(R.string.live_starting)
                running.paused -> stringResource(R.string.live_paused, at)
                else -> stringResource(R.string.live, at)
            }
            Text(text, style = CoordinateStyle)
        },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            labelColor = MaterialTheme.colorScheme.primary,
        ),
        modifier = Modifier.testTag("live").semantics { description?.let { contentDescription = it } },
    )
}

/** Rides on top of the sheet, but in landscape stops short of the buttons at the top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LocateButton(sheet: SheetState, modifier: Modifier, onClick: () -> Unit) {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    FloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .offset {
                val highest = (insets.calculateTopPadding() + 56.dp).roundToPx()
                IntOffset(0, maxOf(sheet.topOrZero() - 72.dp.roundToPx(), highest))
            }
            .padding(end = insets.calculateEndPadding(LocalLayoutDirection.current) + 16.dp)
            .testTag("locate"),
    ) { Icon(painterResource(R.drawable.ic_locate), stringResource(R.string.locate)) }
}

/** requireOffset throws until the sheet has been laid out once. */
@OptIn(ExperimentalMaterial3Api::class)
private fun SheetState.topOrZero(): Int = runCatching { requireOffset().roundToInt() }.getOrDefault(0)
