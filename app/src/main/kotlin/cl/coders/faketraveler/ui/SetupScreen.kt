package cl.coders.faketraveler.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import cl.coders.faketraveler.R

@Composable
fun SetupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(SetupStatus.read(context)) }
    LifecycleResumeEffect(Unit) { // the user is coming back from system settings
        status = SetupStatus.read(context)
        onPauseOrDispose { }
    }
    SubScreen(stringResource(R.string.setup), onBack) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.setup_intro))
            SetupSteps(status, onChange = { status = SetupStatus.read(context) })
            Button(
                onClick = onBack,
                enabled = status.ready,
                modifier = Modifier.fillMaxWidth().testTag("setup-finish"),
            ) { Text(stringResource(R.string.setup_finish)) }
        }
    }
}

@Composable
private fun SetupSteps(status: SetupStatus, onChange: () -> Unit) {
    val context = LocalContext.current
    val askNotifications = rememberNotificationRequest(onChange)
    if (!status.mockApp) { // selecting the app implies this one
        Step(status.developerOptions, R.string.setup_dev_title, R.string.setup_dev_text, R.string.setup_dev_action) {
            context.open(Settings.ACTION_DEVICE_INFO_SETTINGS)
        }
    }
    Step(status.mockApp, R.string.setup_mock_title, R.string.setup_mock_text, R.string.setup_mock_action) {
        context.open(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
    }
    Step(
        status.locationOn,
        R.string.setup_location_title,
        R.string.setup_location_text,
        R.string.setup_location_action
    ) {
        context.open(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
    }
    Step(
        status.notifications,
        R.string.setup_notify_title,
        R.string.setup_notify_text,
        R.string.setup_notify_action,
        pending = R.string.setup_optional,
    ) {
        askNotifications()
    }
}

/** Asks with the system dialog where there is one, and otherwise opens the setting. */
@Composable
private fun rememberNotificationRequest(onChange: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val openSetting = { context.open(Settings.ACTION_APP_NOTIFICATION_SETTINGS) }
    if (Build.VERSION.SDK_INT < 33) return openSetting
    val dialog = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        onChange()
        // Denied for good: the dialog no longer appears, so go to the setting itself.
        val canAskAgain = activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        if (!granted && canAskAgain == false) openSetting()
    }
    return { dialog.launch(Manifest.permission.POST_NOTIFICATIONS) }
}

@Composable
private fun Step(
    done: Boolean,
    title: Int,
    text: Int,
    action: Int,
    pending: Int = R.string.setup_todo,
    onAction: () -> Unit
) =
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            if (done) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.setup_done), color = MaterialTheme.colorScheme.primary)
                }
            } else {
                Text(stringResource(pending), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(text))
                FilledTonalButton(onClick = onAction) { Text(stringResource(action)) }
            }
        }
    }

/** Settings screens are optional for manufacturers, so fall back to the main one. */
private fun Context.open(action: String) {
    try {
        startActivity(Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
