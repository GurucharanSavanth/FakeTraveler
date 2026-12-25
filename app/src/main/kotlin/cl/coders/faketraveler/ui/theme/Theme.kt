package cl.coders.faketraveler.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Color(0xFF0D1117)
private val Sheet = Color(0xFF171D24)
private val Field = Color(0xFF1F262E)
private val Divider = Color(0xFF30363D)

/** Field and switch borders. [Divider] is only 1.5:1 against the sheet; a control needs 3:1. */
private val Outline = Color(0xFF6E7681)
private val Accent = Color(0xFF00E58F)
private val OnAccent = Color(0xFF04140C)
private val AccentTint = Color(0xFF14372D)
private val TextPrimary = Color(0xFFC9D1D9)
private val TextSecondary = Color(0xFF8B949E)
private val Danger = Color(0xFFF85149)

/** "Dark tactical" is the product's identity, so there is no light or wallpaper-derived scheme. */
private val TacticalColors = darkColorScheme(
    primary = Accent,
    onPrimary = OnAccent,
    primaryContainer = AccentTint,
    onPrimaryContainer = Accent,
    secondary = Accent,
    onSecondary = OnAccent,
    secondaryContainer = AccentTint,
    onSecondaryContainer = Accent,
    background = Background,
    onBackground = TextPrimary,
    surface = Background,
    onSurface = TextPrimary,
    surfaceVariant = Field,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Background,
    surfaceContainerLow = Sheet,
    surfaceContainer = Sheet,
    surfaceContainerHigh = Field,
    surfaceContainerHighest = Field,
    outline = Outline,
    outlineVariant = Divider,
    error = Danger,
    onError = Background,
)

private val TacticalShapes = Shapes(
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

/** Monospace, so digits do not jump while live; left to right, or Arabic phones swap lat and lon. */
val CoordinateStyle =
    TextStyle(fontFamily = FontFamily.Monospace, fontSize = 15.sp, textDirection = TextDirection.Ltr)

@Composable
fun FakeTravelerTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = TacticalColors, shapes = TacticalShapes, content = content)
