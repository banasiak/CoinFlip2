package com.banasiak.coinflip.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.banasiak.coinflip.common.Coin
import com.banasiak.coinflip.common.CustomCoin

val md_theme_light_primary = Color(0xFF5455A9)
val md_theme_light_onPrimary = Color(0xFFFFFFFF)
val md_theme_light_primaryContainer = Color(0xFFE1DFFF)
val md_theme_light_onPrimaryContainer = Color(0xFF0C0664)
val md_theme_light_secondary = Color(0xFFB0294B)
val md_theme_light_onSecondary = Color(0xFFFFFFFF)
val md_theme_light_secondaryContainer = Color(0xFFFFD9DD)
val md_theme_light_onSecondaryContainer = Color(0xFF400012)
val md_theme_light_tertiary = Color(0xFF96490C)
val md_theme_light_onTertiary = Color(0xFFFFFFFF)
val md_theme_light_tertiaryContainer = Color(0xFFFFDBC8)
val md_theme_light_onTertiaryContainer = Color(0xFF321300)
val md_theme_light_error = Color(0xFFBA1A1A)
val md_theme_light_errorContainer = Color(0xFFFFDAD6)
val md_theme_light_onError = Color(0xFFFFFFFF)
val md_theme_light_onErrorContainer = Color(0xFF410002)
val md_theme_light_background = Color(0xFFFFFBFF)
val md_theme_light_onBackground = Color(0xFF1C1B1F)
val md_theme_light_surface = Color(0xFFFFFBFF)
val md_theme_light_onSurface = Color(0xFF1C1B1F)
val md_theme_light_surfaceVariant = Color(0xFFE4E1EC)
val md_theme_light_onSurfaceVariant = Color(0xFF47464F)
val md_theme_light_outline = Color(0xFF777680)
val md_theme_light_inverseOnSurface = Color(0xFFF3EFF4)
val md_theme_light_inverseSurface = Color(0xFF313034)
val md_theme_light_inversePrimary = Color(0xFFC1C1FF)
val md_theme_light_shadow = Color(0xFF000000)
val md_theme_light_surfaceTint = Color(0xFF5455A9)
val md_theme_light_outlineVariant = Color(0xFFC8C5D0)
val md_theme_light_scrim = Color(0xFF000000)

val md_theme_dark_primary = Color(0xFFC1C1FF)
val md_theme_dark_onPrimary = Color(0xFF242478)
val md_theme_dark_primaryContainer = Color(0xFF3C3D8F)
val md_theme_dark_onPrimaryContainer = Color(0xFFE1DFFF)
val md_theme_dark_secondary = Color(0xFFFFB2BC)
val md_theme_dark_onSecondary = Color(0xFF670023)
val md_theme_dark_secondaryContainer = Color(0xFF8E0935)
val md_theme_dark_onSecondaryContainer = Color(0xFFFFD9DD)
val md_theme_dark_tertiary = Color(0xFFFFB68B)
val md_theme_dark_onTertiary = Color(0xFF522300)
val md_theme_dark_tertiaryContainer = Color(0xFF753400)
val md_theme_dark_onTertiaryContainer = Color(0xFFFFDBC8)
val md_theme_dark_error = Color(0xFFFFB4AB)
val md_theme_dark_errorContainer = Color(0xFF93000A)
val md_theme_dark_onError = Color(0xFF690005)
val md_theme_dark_onErrorContainer = Color(0xFFFFDAD6)
val md_theme_dark_background = Color(0xFF1C1B1F)
val md_theme_dark_onBackground = Color(0xFFE5E1E6)
val md_theme_dark_surface = Color(0xFF1C1B1F)
val md_theme_dark_onSurface = Color(0xFFE5E1E6)
val md_theme_dark_surfaceVariant = Color(0xFF47464F)
val md_theme_dark_onSurfaceVariant = Color(0xFFC8C5D0)
val md_theme_dark_outline = Color(0xFF918F9A)
val md_theme_dark_inverseOnSurface = Color(0xFF1C1B1F)
val md_theme_dark_inverseSurface = Color(0xFFE5E1E6)
val md_theme_dark_inversePrimary = Color(0xFF5455A9)
val md_theme_dark_shadow = Color(0xFF000000)
val md_theme_dark_surfaceTint = Color(0xFFC1C1FF)
val md_theme_dark_outlineVariant = Color(0xFF47464F)
val md_theme_dark_scrim = Color(0xFF000000)

val seed = Color(0xFF6667AB)

/**
 * The color the app gives heads wherever it names that face: the main screen's result, count and
 * Current Streak section, the custom coin's rim and its dialogs, and the Diagnostics cards. Every
 * one of those reads it from here, so a face is never drawn in two colors.
 */
val ColorScheme.headsColor: Color get() = secondary

/** The color the app gives tails wherever it names that face; see [headsColor]. */
val ColorScheme.tailsColor: Color get() = tertiary

/**
 * The fill of the app's cards: the Diagnostics cards, that sheet's empty progress track, and
 * About's card of links. The palette defines no `surfaceContainer` roles, so `surfaceVariant` is
 * the only container color the app sets for itself, and the cards match only because each one reads
 * it from here.
 */
val ColorScheme.cardColor: Color get() = surfaceVariant

/** This face's color, [headsColor] or [tailsColor], from the current theme; `primary` for no face. */
@Composable
fun Coin.Value.faceColor(): Color =
  when (this) {
    Coin.Value.HEADS -> MaterialTheme.colorScheme.headsColor
    Coin.Value.TAILS -> MaterialTheme.colorScheme.tailsColor
    Coin.Value.UNKNOWN -> MaterialTheme.colorScheme.primary
  }

/** This face's color, [headsColor] or [tailsColor], from the current theme. */
@Composable
fun CustomCoin.Face.faceColor(): Color =
  when (this) {
    CustomCoin.Face.HEADS -> MaterialTheme.colorScheme.headsColor
    CustomCoin.Face.TAILS -> MaterialTheme.colorScheme.tailsColor
  }