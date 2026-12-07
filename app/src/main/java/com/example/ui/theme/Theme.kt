package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = IndigoDarkPrimary,
    onPrimary = OnIndigoDarkPrimary,
    primaryContainer = IndigoDarkContainer,
    onPrimaryContainer = OnIndigoDarkContainer,
    secondary = TealDarkSecondary,
    onSecondary = OnTealDarkSecondary,
    secondaryContainer = TealDarkContainer,
    onSecondaryContainer = OnTealDarkContainer,
    tertiary = AmberDarkTertiary,
    onTertiary = OnAmberDarkTertiary,
    tertiaryContainer = AmberDarkContainer,
    onTertiaryContainer = OnAmberDarkContainer,
    background = MidnightBackground,
    onBackground = IvoryInk,
    surface = MidnightSurface,
    onSurface = IvoryInk,
    surfaceVariant = MidnightSurfaceVariant,
    onSurfaceVariant = SoftSlateInk,
    outline = DarkOutline,
    error = ErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

private val LightColorScheme = lightColorScheme(
    primary = IndigoPrimary,
    onPrimary = OnIndigoPrimary,
    primaryContainer = IndigoContainer,
    onPrimaryContainer = OnIndigoContainer,
    secondary = ScholarTeal,
    onSecondary = OnScholarTeal,
    secondaryContainer = ScholarTealContainer,
    onSecondaryContainer = OnScholarTealContainer,
    tertiary = AmberAccent,
    onTertiary = OnAmberAccent,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    background = WarmPaperBackground,
    onBackground = CharcoalInk,
    surface = WarmPaperSurface,
    onSurface = CharcoalInk,
    surfaceVariant = WarmPaperSurfaceVariant,
    onSurfaceVariant = MutedSlateInk,
    outline = SubtleBorder,
    error = ErrorCrimson,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

val StudyBuddyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StudyBuddyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = StudyBuddyTypography,
        shapes = StudyBuddyShapes,
        content = content
    )
}
