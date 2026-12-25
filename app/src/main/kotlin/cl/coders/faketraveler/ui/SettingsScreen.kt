package cl.coders.faketraveler.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import cl.coders.faketraveler.R
import cl.coders.faketraveler.data.Settings
import cl.coders.faketraveler.data.SettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Composable
fun SettingsScreen(vm: SettingsViewModel, onBack: () -> Unit, onOpen: (Screen) -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    SubScreen(stringResource(R.string.settings), onBack) { padding ->
        val current = settings ?: return@SubScreen // the fields take their initial text once
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NumberFields(current, vm)
            Row(
                Modifier.fillMaxWidth()
                    .toggleable(current.resumeOnBoot, role = Role.Switch) { on -> vm.edit { setResumeOnBoot(on) } }
                    .padding(vertical = 12.dp)
                    .testTag("resume-on-boot"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.resume_on_boot), Modifier.weight(1f))
                Switch(checked = current.resumeOnBoot, onCheckedChange = null)
            }
            TextButton(onClick = { onOpen(Screen.SETUP) }) { Text(stringResource(R.string.setup_status)) }
            TextButton(onClick = { onOpen(Screen.ABOUT) }) { Text(stringResource(R.string.about)) }
        }
    }
}

@Composable
private fun NumberFields(current: Settings, vm: SettingsViewModel) {
    NumberField(
        stringResource(R.string.tick_interval),
        current.tickIntervalMs.toDouble(),
        SettingsStore.TICK_MS_RANGE.run { first.toDouble()..last.toDouble() },
    ) { if (it != null) vm.edit { setTickIntervalMs(it.toLong()) } }
    NumberField(
        stringResource(R.string.jitter),
        current.jitterSigmaMeters,
        SettingsStore.SIGMA_M_RANGE,
    ) { if (it != null) vm.edit { setJitterSigmaMeters(it) } }
    NumberField(
        stringResource(R.string.accuracy),
        current.baseAccuracyMeters.toString().toDouble(), // toDouble() alone turns 4.7 into 4.6999998…
        SettingsStore.ACCURACY_M_RANGE.run { start.toDouble()..endInclusive.toDouble() },
    ) { if (it != null) vm.edit { setBaseAccuracyMeters(it.toFloat()) } }
    NumberField(
        stringResource(R.string.altitude),
        current.altitudeMeters,
        SettingsStore.ALTITUDE_M_RANGE,
    ) { if (it != null) vm.edit { setAltitudeMeters(it) } }
}

@HiltViewModel
class SettingsViewModel @Inject constructor(private val store: SettingsStore) : ViewModel() {
    val settings: StateFlow<Settings?> =
        store.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun edit(change: suspend SettingsStore.() -> Unit) {
        viewModelScope.launch { store.change() }
    }
}
