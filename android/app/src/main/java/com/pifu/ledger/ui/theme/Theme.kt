package com.pifu.ledger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Pure White Minimalist Palette — restrained cool-alabaster canvas, crisp hairline cards,
// charcoal ink numerals, and muted sage accent strictly reserved for active controls & state.
val SagePrimary = Color(0xFF2F7D6D)
val SageTint = Color(0xFFEAF4F1)
val SageOnTint = Color(0xFF1F574C)

val InkPrimary = Color(0xFF111817)
val InkSecondary = Color(0xFF647470)
val CanvasLight = Color(0xFFF5F6F7)
val CardLight = Color(0xFFFFFFFF)
val HairlineLight = Color(0xFFE6EAEA)

val ExpenseRed = Color(0xFFC93B3B)
val IncomeGreen = Color(0xFF257A57)
val TransferSlate = Color(0xFF64748B)
val AmberWarn = Color(0xFFC97A16)

private val LightColors = lightColorScheme(
    primary = SagePrimary,
    onPrimary = Color.White,
    primaryContainer = SageTint,
    onPrimaryContainer = SageOnTint,
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1F4F5),
    onSecondaryContainer = InkPrimary,
    tertiary = AmberWarn,
    tertiaryContainer = Color(0xFFFEF6EB),
    onTertiaryContainer = Color(0xFF7C4A0B),
    background = CanvasLight,
    onBackground = InkPrimary,
    surface = CardLight,
    onSurface = InkPrimary,
    surfaceVariant = Color(0xFFF0F2F3),
    onSurfaceVariant = InkSecondary,
    outline = HairlineLight,
    outlineVariant = Color(0xFFEDF0F0)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF52B7A0),
    onPrimary = Color(0xFF062922),
    primaryContainer = Color(0xFF16352E),
    onPrimaryContainer = Color(0xFFBCE8DD),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF1B2222),
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFFEAB308),
    tertiaryContainer = Color(0xFF2E2412),
    onTertiaryContainer = Color(0xFFFDE68A),
    background = Color(0xFF0B0E0E),
    onBackground = Color(0xFFF1F5F4),
    surface = Color(0xFF131818),
    onSurface = Color(0xFFF1F5F4),
    surfaceVariant = Color(0xFF1C2323),
    onSurfaceVariant = Color(0xFF94A3A0),
    outline = Color(0xFF232C2B),
    outlineVariant = Color(0xFF1D2524)
)

@Composable
fun PifuLedgerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
