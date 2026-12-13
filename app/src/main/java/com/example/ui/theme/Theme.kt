package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val AmberCourtyardScheme = lightColorScheme(
    primary = WarmAmber,
    onPrimary = DeepForest,
    primaryContainer = CreamCard,
    onPrimaryContainer = DeepForest,
    secondary = PersianTileTeal,
    onSecondary = CreamSoft,
    secondaryContainer = Color(0xFFD5E9E6),
    onSecondaryContainer = DeepForest,
    tertiary = TerracottaClay,
    onTertiary = CreamSoft,
    tertiaryContainer = Color(0xFFF5DDD6),
    onTertiaryContainer = Color(0xFF4A2117),
    background = CreamSurface,
    onBackground = DeepForest,
    surface = CreamSoft,
    onSurface = DeepForest,
    surfaceVariant = CreamCard,
    onSurfaceVariant = InkMuted,
    outline = Color(0xFFC5AE8C),
    error = ErrorTerracotta,
    onError = Color.White
)

private val ForestCourtyardScheme = lightColorScheme(
    primary = PersianTileTeal,
    onPrimary = CreamSoft,
    primaryContainer = Color(0xFFD5ECE6),
    onPrimaryContainer = DeepForest,
    secondary = WarmAmber,
    onSecondary = DeepForest,
    secondaryContainer = CreamCard,
    onSecondaryContainer = DeepForest,
    tertiary = TerracottaClay,
    onTertiary = CreamSoft,
    background = Color(0xFFF3F6EC),
    onBackground = DeepForest,
    surface = Color(0xFFFBFDF7),
    onSurface = DeepForest,
    surfaceVariant = Color(0xFFE4EDDD),
    onSurfaceVariant = InkMuted,
    outline = Color(0xFF9EB5A5),
    error = ErrorTerracotta,
    onError = Color.White
)

private val RainCourtyardScheme = lightColorScheme(
    primary = RainSlate,
    onPrimary = CreamSoft,
    primaryContainer = Color(0xFFD6E4EA),
    onPrimaryContainer = Color(0xFF1A2B33),
    secondary = WarmAmber,
    onSecondary = DeepForest,
    secondaryContainer = CreamCard,
    onSecondaryContainer = DeepForest,
    tertiary = PersianTileTeal,
    onTertiary = CreamSoft,
    background = Color(0xFFECF2F4),
    onBackground = Color(0xFF1E2D33),
    surface = Color(0xFFF6F9FA),
    onSurface = Color(0xFF1E2D33),
    surfaceVariant = Color(0xFFDDE7EB),
    onSurfaceVariant = Color(0xFF445963),
    outline = Color(0xFF98AEB8),
    error = ErrorTerracotta,
    onError = Color.White
)

val ShahrKandooShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ShahrKandooTheme(
    worldTheme: String = "amber",
    content: @Composable () -> Unit
) {
    val scheme = when (worldTheme) {
        "forest" -> ForestCourtyardScheme
        "rain" -> RainCourtyardScheme
        else -> AmberCourtyardScheme
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography,
            shapes = ShahrKandooShapes,
            content = content
        )
    }
}
