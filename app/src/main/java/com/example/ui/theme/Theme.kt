package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkFleetColorScheme = darkColorScheme(
    primary = CyanAi,
    onPrimary = FleetNavy950,
    primaryContainer = CyanAiDarkContainer,
    onPrimaryContainer = CyanAi,
    secondary = AmberCargo,
    onSecondary = FleetNavy950,
    secondaryContainer = AmberCargoDarkContainer,
    onSecondaryContainer = AmberCargo,
    tertiary = EmeraldRoute,
    onTertiary = FleetNavy950,
    tertiaryContainer = EmeraldRouteDarkContainer,
    onTertiaryContainer = EmeraldRoute,
    background = FleetNavy950,
    onBackground = Color(0xFFF8FAFC),
    surface = FleetNavy900,
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = FleetNavy800,
    onSurfaceVariant = SlateMutedDark,
    outline = SlateBorderDark,
    error = CoralAlert,
    onError = Color.White,
    errorContainer = CoralAlertDarkContainer,
    onErrorContainer = Color(0xFFFCA5A5)
)

private val LightFleetColorScheme = lightColorScheme(
    primary = CyanAiDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF075985),
    secondary = AmberCargo,
    onSecondary = FleetInk900,
    secondaryContainer = AmberCargoSoft,
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = EmeraldRoute,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1FAE5),
    onTertiaryContainer = Color(0xFF065F46),
    background = FleetCloud50,
    onBackground = FleetInk900,
    surface = FleetCloud100,
    onSurface = FleetInk900,
    surfaceVariant = FleetCloud200,
    onSurfaceVariant = FleetInk600,
    outline = SlateBorderLight,
    error = CoralAlert,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
)

val RotaCargaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RotaCargaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkFleetColorScheme else LightFleetColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = RotaCargaTypography,
        shapes = RotaCargaShapes,
        content = content
    )
}
