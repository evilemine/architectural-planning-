package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkDraftingColorScheme = darkColorScheme(
    primary = DraftingCyan,
    onPrimary = OnDraftingCyan,
    primaryContainer = DraftingCyanContainer,
    onPrimaryContainer = OnDraftingCyanContainer,
    secondary = ArchitecturalBrass,
    onSecondary = OnArchitecturalBrass,
    secondaryContainer = ArchitecturalBrassContainer,
    onSecondaryContainer = OnArchitecturalBrassContainer,
    tertiary = BlueprintMint,
    onTertiary = OnBlueprintMint,
    tertiaryContainer = BlueprintMintContainer,
    onTertiaryContainer = DraftingIvory,
    background = BlueprintDeepNavy,
    onBackground = DraftingIvory,
    surface = BlueprintSurface,
    onSurface = DraftingIvory,
    surfaceVariant = BlueprintSurfaceElevated,
    onSurfaceVariant = DraftingSlateText,
    surfaceContainerLowest = BlueprintDeepNavy,
    surfaceContainerLow = BlueprintSurface,
    surfaceContainer = BlueprintSurfaceElevated,
    surfaceContainerHigh = BlueprintSurfaceHigh,
    outline = BlueprintOutline,
    outlineVariant = BlueprintOutlineVariant,
    error = ErrorCoral,
    errorContainer = ErrorCoralContainer
)

private val LightVellumColorScheme = lightColorScheme(
    primary = StudioNavyPrimary,
    onPrimary = OnStudioNavy,
    primaryContainer = StudioNavyContainer,
    onPrimaryContainer = OnStudioNavyContainer,
    secondary = StudioTerracotta,
    onSecondary = OnStudioTerracotta,
    secondaryContainer = StudioTerracottaContainer,
    onSecondaryContainer = OnStudioTerracottaContainer,
    tertiary = StudioTeal,
    onTertiary = OnStudioTeal,
    tertiaryContainer = StudioTealContainer,
    onTertiaryContainer = DraftingInk,
    background = VellumPaper,
    onBackground = DraftingInk,
    surface = VellumCard,
    onSurface = DraftingInk,
    surfaceVariant = VellumSurfaceLow,
    onSurfaceVariant = DraftingInkSecondary,
    surfaceContainerLowest = VellumCard,
    surfaceContainerLow = VellumPaper,
    surfaceContainer = VellumSurfaceLow,
    surfaceContainerHigh = VellumSurfaceHigh,
    outline = VellumOutline,
    outlineVariant = VellumOutlineVariant
)

private val PlanCraftShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PlanCraftTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkDraftingColorScheme else LightVellumColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PlanCraftTypography,
        shapes = PlanCraftShapes,
        content = content
    )
}
