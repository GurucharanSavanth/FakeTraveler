package cl.coders.faketraveler.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import cl.coders.faketraveler.R
import cl.coders.faketraveler.ui.theme.CoordinateStyle

/** Every screen other than the map: title, back arrow, snackbar slot. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreen(
    title: String,
    onBack: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    actions: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) = Scaffold(
    modifier = Modifier.imePadding(), // the keyboard must never cover the field being edited
    topBar = {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                }
            },
            actions = { actions() },
        )
    },
    snackbarHost = { SnackbarHost(snackbar) },
    content = content,
)

/**
 * Keeps its own text, so half-typed input ("-", "1.") is never rewritten under the cursor.
 * [onChange] receives null while the text is not a number within [range].
 */
@Composable
fun NumberField(
    label: String,
    value: Double?,
    range: ClosedFloatingPointRange<Double>,
    modifier: Modifier = Modifier,
    onChange: (Double?) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(value?.plain().orEmpty()) }
    fun parsed() = text.toDoubleOrNull()?.takeIf { it in range }
    val invalid = parsed() == null
    OutlinedTextField(
        value = text,
        onValueChange = { typed ->
            text = typed.replace(',', '.')
            onChange(parsed())
        },
        label = { Text(label) },
        textStyle = CoordinateStyle,
        isError = invalid,
        supportingText = if (invalid) {
            { Text(stringResource(R.string.range_hint, range.start.plain(), range.endInclusive.plain())) }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = SignedDecimalKeyboard,
        modifier = modifier.fillMaxWidth(),
    )
}

/** Not KeyboardType.Decimal: several keyboards show no minus key for it. */
val SignedDecimalKeyboard = KeyboardOptions(
    autoCorrectEnabled = false,
    keyboardType = KeyboardType.Text,
    imeAction = ImeAction.Done,
)

/** 1000.0 becomes "1000" and 1.0E-5 becomes "0.00001". */
fun Double.plain(): String = toBigDecimal().stripTrailingZeros().toPlainString()
