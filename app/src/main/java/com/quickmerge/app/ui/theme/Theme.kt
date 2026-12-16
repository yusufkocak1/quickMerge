package com.quickmerge.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class StatusColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val merged: Color,
    val diffAdded: Color,
    val diffRemoved: Color,
    val diffAddedGutter: Color,
    val diffRemovedGutter: Color,
)

private val LightStatus = StatusColors(
    success = Color(0xFF15803D), onSuccess = Color.White, successContainer = Color(0xFFDCFCE7),
    warning = Color(0xFFB45309), warningContainer = Color(0xFFFEF3C7),
    danger = Color(0xFFB91C1C), dangerContainer = Color(0xFFFEE2E2),
    merged = Color(0xFF7C3AED),
    diffAdded = Color(0xFFE6FFEC), diffRemoved = Color(0xFFFFEBE9),
    diffAddedGutter = Color(0xFFCCFFD8), diffRemovedGutter = Color(0xFFFFD7D5),
)

private val DarkStatus = StatusColors(
    success = Color(0xFF4ADE80), onSuccess = Color(0xFF052E16), successContainer = Color(0xFF14532D),
    warning = Color(0xFFFBBF24), warningContainer = Color(0xFF78350F),
    danger = Color(0xFFF87171), dangerContainer = Color(0xFF7F1D1D),
    merged = Color(0xFFA78BFA),
    diffAdded = Color(0xFF12261E), diffRemoved = Color(0xFF2D1517),
    diffAddedGutter = Color(0xFF1A3A2A), diffRemovedGutter = Color(0xFF4A1D20),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

private val LightScheme = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF475569),
    secondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFF0D9488),
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFF8FAFC),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F5F9),
    surfaceContainer = Color(0xFFEEF2F7),
    surfaceContainerHigh = Color(0xFFE8EDF3),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF93C5FD),
    onPrimary = Color(0xFF0B254F),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFFCBD5E1),
    secondaryContainer = Color(0xFF334155),
    tertiary = Color(0xFF5EEAD4),
    background = Color(0xFF0B1120),
    surface = Color(0xFF0B1120),
    surfaceContainerLowest = Color(0xFF060A14),
    surfaceContainerLow = Color(0xFF111827),
    surfaceContainer = Color(0xFF151E2E),
    surfaceContainerHigh = Color(0xFF1C2638),
)

val MonoStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)

private val AppTypography = Typography().run {
    copy(
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun QuickMergeTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkScheme
        else -> LightScheme
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalStatusColors provides if (darkTheme) DarkStatus else LightStatus
    ) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
