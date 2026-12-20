package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val PuzzleDarkColorScheme =
  darkColorScheme(
    primary = CyanAccent,
    secondary = AmberAccent,
    tertiary = PinkAccent,
    error = CoralAccent,
    background = NavyDeep,
    surface = NavySurface,
    surfaceVariant = NavyPanel,
    onPrimary = NavyDeep,
    onSecondary = NavyDeep,
    onTertiary = Color.White,
    onError = Color.White,
    onBackground = TextLight,
    onSurface = TextLight,
    onSurfaceVariant = TextMuted,
  )

private val PuzzleLightColorScheme =
  lightColorScheme(
    primary = Color(0xFF009CD4),
    secondary = Color(0xFFF09D00),
    tertiary = Color(0xFFE03E8C),
    error = Color(0xFFD92B45),
    background = Color(0xFFE8F1FF),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFD6E2F7),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onError = Color.White,
    onBackground = Color(0xFF182452),
    onSurface = Color(0xFF182452),
    onSurfaceVariant = Color(0xFF4D5F91),
  )

@Composable
fun BlockPuzzleTheme(
  darkTheme: Boolean = true,
  highContrast: Boolean = false,
  skin: BlockSkin = BlockSkin.CLASSIC,
  gameTheme: GameTheme = GameTheme.BLUE,
  tokens: BlockPuzzleTokens =
    resolveVisualTokens(
      darkTheme = darkTheme,
      highContrast = highContrast,
      skin = skin,
      gameTheme = gameTheme,
    ),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (tokens.isDark) PuzzleDarkColorScheme else PuzzleLightColorScheme
  CompositionLocalProvider(LocalBlockPuzzleTokens provides tokens) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      content = content,
    )
  }
}
