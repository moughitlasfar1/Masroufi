package com.example.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Centralized Material 3 Expressive & Floating Glass Design System for Masroufi.
 * Provides spring-physics modifiers, ambient atmospheric backgrounds, translucent glass panels,
 * floating navigation docks, expressive chips, and animated progress indicators.
 */
object ExpressiveMotion {
    fun <T> bouncySpring() = spring<T>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> fluidSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessLow
    )

    /** Calm <250ms adaptive spring used for Home reordering and card entrances. */
    fun <T> adaptiveSpring() = spring<T>(
        dampingRatio = 0.8f,
        stiffness = 400f
    )
}

/**
 * Adds Material 3 Expressive spring scale feedback and optional haptic pulse on press.
 */
fun Modifier.expressivePressable(
    pressedScale: Float = 0.96f,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = ExpressiveMotion.bouncySpring(),
        label = "expressive_press_scale"
    )
    val base = this.scale(scale)
    if (onClick != null) {
        base.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
        )
    } else {
        base
    }
}

/**
 * Full-bleed atmospheric background with soft radial light pools that give depth
 * to floating translucent glass surfaces in both Dark and Light themes.
 */
@Composable
fun ExpressiveAmbientBackground(
    accentPalette: String,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        BackgroundWallpaperManager.ensureLoaded(context)
    }
    val wallpaperState by BackgroundWallpaperManager.stateFlow.collectAsState()
    val pal = paletteForKey(accentPalette)
    val bgColor = MaterialTheme.colorScheme.background
    val accentColor = if (isDarkTheme) pal.primaryDark else pal.primaryLight
    val primaryGlow = accentColor.copy(alpha = 0.015f)
    val secondaryGlow = accentColor.copy(alpha = 0.01f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        if (wallpaperState.isActive) {
            BackgroundWallpaperLayer(
                wallpaperState = wallpaperState,
                accentColor = accentColor,
                isDarkTheme = isDarkTheme,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("active_background_wallpaper_layer")
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor.copy(alpha = wallpaperState.resolveDimAlpha(isDarkTheme)))
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryGlow, Color.Transparent),
                        center = Offset(w * 0.85f, h * 0.05f),
                        radius = w * 0.55f
                    ),
                    radius = w * 0.55f,
                    center = Offset(w * 0.85f, h * 0.05f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(secondaryGlow, Color.Transparent),
                        center = Offset(w * 0.18f, h * 0.92f),
                        radius = w * 0.50f
                    ),
                    radius = w * 0.50f,
                    center = Offset(w * 0.18f, h * 0.92f)
                )
            }
        }
        CompositionLocalProvider(LocalHasBackgroundWallpaper provides wallpaperState.isActive) {
            content()
        }
    }
}

/**
 * Exact Compose translation of the `.glass3d` CSS specification (Light & Dark):
 * - `--filter-glass3d: blur(32px) brightness(0.85) saturate(2.5)`
 * - `--color-glass3d: hsl(189 80% 10% / 0.2)` -> `Color(0x3305292E)`
 * - `--noise-glass3d: egg-shell` 100px repeating tile shader
 * - 7-stage directional outer `box-shadow` using `hsl(205 20% 10% / 0.1..0.2)` (`#141A1F`)
 * - 5-stage 3D inset specular highlight `box-shadow` using `hsl(205 20% 90% / 0.8, 0.3, 0.15, 0.03)` (`#E0E6EB`)
 */
object Glass3dTokens {
    // Toned-down .glass3d tokens (Phase 6: Calm the look)
    val ColorGlass3d = Color(0xFF05292E).copy(alpha = 0.10f)
    val ColorGlass3dLightOverlay = Color(0xFF05292E).copy(alpha = 0.04f)

    // hsl(205 20% 10%) -> #141A1F
    val ShadowBase = Color(0xFF141A1F)
    val ShadowAlpha20 = ShadowBase.copy(alpha = 0.12f)
    val ShadowAlpha10 = ShadowBase.copy(alpha = 0.06f)

    // hsl(205 20% 90%) -> #E0E6EB
    val InsetHighlightBase = Color(0xFFE0E6EB)
    val InsetHighlight80 = InsetHighlightBase.copy(alpha = 0.32f)
    val InsetHighlight30 = InsetHighlightBase.copy(alpha = 0.14f)
    val InsetHighlight15 = InsetHighlightBase.copy(alpha = 0.08f)
    val InsetHighlight03 = InsetHighlightBase.copy(alpha = 0.02f)

    // Cached 100x100 procedural egg-shell micro-texture tile matching background-size: 100px; background-repeat: repeat
    val eggShellNoiseBrush: androidx.compose.ui.graphics.ShaderBrush by lazy {
        val tileSize = 100
        val bmp = android.graphics.Bitmap.createBitmap(tileSize, tileSize, android.graphics.Bitmap.Config.ARGB_8888)
        val pixels = IntArray(tileSize * tileSize)
        var seed = 0x6D2B79F5L
        for (y in 0 until tileSize) {
            for (x in 0 until tileSize) {
                seed = (seed * 6364136223846793005L) + 1442695040888963407L
                val v = ((seed ushr 32) and 0xFF).toInt()
                // Subtle egg-shell dimple & specular grain
                val isSpeck = (v and 0x07) == 0
                val alpha = if (isSpeck) 9 else 3
                val channel = if ((v and 0x08) == 0) 232 else 18
                pixels[y * tileSize + x] = android.graphics.Color.argb(alpha, channel, channel, channel)
            }
        }
        bmp.setPixels(pixels, 0, tileSize, 0, 0, tileSize, tileSize)
        val imageBitmap = bmp.asImageBitmap()
        androidx.compose.ui.graphics.ShaderBrush(
            androidx.compose.ui.graphics.ImageShader(
                image = imageBitmap,
                tileModeX = androidx.compose.ui.graphics.TileMode.Repeated,
                tileModeY = androidx.compose.ui.graphics.TileMode.Repeated
            )
        )
    }
}

/**
 * Applies the `.glass3d` 7-layer directional outer drop shadow (`::before` backdrop tint + noise,
 * and `::after` 5-layer top-left 3D specular inset bevel) on any rounded component in Light & Dark modes.
 */
fun Modifier.glass3d(
    cornerRadius: Dp = 26.dp,
    isDark: Boolean = false,
    accentRimColor: Color? = null,
    drawOuterShadows: Boolean = true
): Modifier = drawWithCache {
    val rPx = cornerRadius.toPx()
    val corner = androidx.compose.ui.geometry.CornerRadius(rPx, rPx)

    // 7-stage outer box-shadow offsets from .glass3d CSS:
    // (0, 0), (0.7, 0.8), (1.3, 1.5), (2.3, 2.6), (3.9, 4.4), (6.5, 7.2), (8.0, 9.0)
    val shadowLayers = listOf(
        Triple(0f, 0f, Glass3dTokens.ShadowAlpha20),
        Triple(0.7.dp.toPx(), 0.8.dp.toPx(), Glass3dTokens.ShadowAlpha10),
        Triple(1.3.dp.toPx(), 1.5.dp.toPx(), Glass3dTokens.ShadowAlpha10),
        Triple(2.3.dp.toPx(), 2.6.dp.toPx(), Glass3dTokens.ShadowAlpha10),
        Triple(3.9.dp.toPx(), 4.4.dp.toPx(), Glass3dTokens.ShadowAlpha10),
        Triple(6.5.dp.toPx(), 7.2.dp.toPx(), Glass3dTokens.ShadowAlpha10),
        Triple(8.0.dp.toPx(), 9.0.dp.toPx(), Glass3dTokens.ShadowAlpha20)
    )

    val inset15 = 1.5.dp.toPx()
    val inset20 = 2.0.dp.toPx()
    val inset40 = 4.0.dp.toPx()
    val stroke05 = 0.5.dp.toPx()
    val stroke10 = 1.0.dp.toPx()
    val stroke15 = 1.5.dp.toPx()

    // Top-left 3D inset specular gradient (::after inset 2px 2px, 4px 4px, 1.5px 1.5px hsl(205 20% 90%))
    val specularTopLeftBrush = Brush.linearGradient(
        colors = listOf(
            Glass3dTokens.InsetHighlight80,
            Glass3dTokens.InsetHighlight30,
            Glass3dTokens.InsetHighlight15,
            Glass3dTokens.InsetHighlight03,
            Color.Transparent
        ),
        start = Offset.Zero,
        end = Offset(size.width * 0.65f, size.height * 0.65f)
    )

    // Subtle glass3d cyan-slate glaze (--color-glass3d: hsl(189 80% 10% / 0.2))
    val glass3dBackdropTint = if (isDark) {
        Glass3dTokens.ColorGlass3d
    } else {
        Glass3dTokens.ColorGlass3dLightOverlay
    }

    val accentGlow = accentRimColor?.copy(alpha = if (isDark) 0.20f else 0.16f)

    onDrawWithContent {
        // 1. Multi-stage directional outer shadows (.glass3d box-shadow)
        if (drawOuterShadows) {
            shadowLayers.forEachIndexed { idx, (dx, dy, sColor) ->
                val spread = (idx * 0.35f).dp.toPx()
                drawRoundRect(
                    color = sColor,
                    topLeft = Offset(dx + spread * 0.5f, dy + spread * 0.5f),
                    size = androidx.compose.ui.geometry.Size(
                        (size.width - spread).coerceAtLeast(0f),
                        (size.height - spread).coerceAtLeast(0f)
                    ),
                    cornerRadius = corner
                )
            }
        }

        // 2. Main card surface & child content (z-index: 6)
        drawContent()

        // 3. ::before — --color-glass3d tint + 100px repeating egg-shell noise texture
        drawRoundRect(
            color = glass3dBackdropTint,
            cornerRadius = corner
        )
        drawRoundRect(
            brush = Glass3dTokens.eggShellNoiseBrush,
            cornerRadius = corner
        )

        // 4. ::after — 5-layer inset 3D specular bevels (hsl(205 20% 90% / 0.8, 0.3, 0.15, 0.03, 0.03))
        // Layer A: inset 0 0 0.25px 0.5px hsl(205 20% 90% / 0.03)
        drawRoundRect(
            color = Glass3dTokens.InsetHighlight03,
            cornerRadius = corner,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke05)
        )
        // Layer B: inset 1.5px 1.5px 1.5px -0.75px hsl(205 20% 90% / 0.15) & inset 2px 2px 1px -3px hsl(205 20% 90% / 0.8)
        drawRoundRect(
            brush = specularTopLeftBrush,
            topLeft = Offset(inset15 * 0.5f, inset15 * 0.5f),
            size = androidx.compose.ui.geometry.Size(
                (size.width - inset15).coerceAtLeast(0f),
                (size.height - inset15).coerceAtLeast(0f)
            ),
            cornerRadius = corner,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke15)
        )
        // Layer C: inset 4px 4px 2px -6px hsl(205 20% 90% / 0.3) inner rim
        drawRoundRect(
            color = Glass3dTokens.InsetHighlight30.copy(alpha = if (isDark) 0.22f else 0.38f),
            topLeft = Offset(inset20, inset20),
            size = androidx.compose.ui.geometry.Size(
                (size.width - inset40).coerceAtLeast(0f),
                (size.height - inset40).coerceAtLeast(0f)
            ),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                (rPx - inset20).coerceAtLeast(0f),
                (rPx - inset20).coerceAtLeast(0f)
            ),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke10)
        )
        // Optional semantic accent rim highlight
        if (accentGlow != null) {
            drawRoundRect(
                color = accentGlow,
                cornerRadius = corner,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke10)
            )
        }
    }
}

/**
 * Crisp Material 3 card container for Light and Dark modes.
 * Defaults to [CardTier.STANDARD] (solid surfaceContainer); [CardTier.GLASS] is reserved for floating accents.
 */
@Composable
fun ExpressiveGlassCard(
    modifier: Modifier = Modifier,
    tier: CardTier = CardTier.STANDARD,
    cornerRadius: Dp = MasroufiTokens.CornerRadius.card,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = contentColorFor(containerColor).takeOrElse { MaterialTheme.colorScheme.onSurface },
    accentRimColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(MasroufiTokens.Spacing.lg),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current

    val animatedRadius by animateDpAsState(
        targetValue = if (isPressed && onClick != null) (cornerRadius - 4.dp).coerceAtLeast(MasroufiTokens.CornerRadius.chip) else cornerRadius,
        animationSpec = ExpressiveMotion.bouncySpring(),
        label = "glass_card_radius"
    )
    val animatedScale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.98f else 1f,
        animationSpec = ExpressiveMotion.bouncySpring(),
        label = "glass_card_scale"
    )

    // Strict 3-level tonal hierarchy: eliminate bright colored outlines, use subtle 1.dp White@6% (dark) / Black@6% (light)
    val borderColor = subtleBorderColor(isDark)

    val hasWallpaper = LocalHasBackgroundWallpaper.current
    val resolvedContainerColor = when {
        tier == CardTier.GLASS -> containerColor.copy(alpha = if (isDark) 0.90f else 0.94f)
        hasWallpaper && containerColor.alpha == 1f -> containerColor.copy(alpha = if (isDark) 0.86f else 0.90f)
        else -> containerColor
    }
    val shape = RoundedCornerShape(animatedRadius)

    Surface(
        shape = shape,
        color = resolvedContainerColor,
        contentColor = contentColor,
        tonalElevation = 0.dp,
        shadowElevation = when (tier) {
            CardTier.GLASS -> 6.dp
            CardTier.HERO -> 4.dp
            CardTier.STANDARD -> if (isDark) 0.dp else 1.dp
        },
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .scale(animatedScale)
            .clip(shape)
            .then(
                if (tier == CardTier.GLASS) {
                    Modifier.glass3d(
                        cornerRadius = animatedRadius,
                        isDark = isDark,
                        accentRimColor = null,
                        drawOuterShadows = false
                    )
                } else Modifier
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        }
                    )
                } else Modifier
            )
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/**
 * Crisp inner surface tile for nested items inside cards, headers, or sheets.
 */
@Composable
fun ExpressiveGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = MasroufiTokens.Shapes.innerTile,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = contentColorFor(containerColor).takeOrElse { MaterialTheme.colorScheme.onSurface },
    accentBorderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val borderColor = subtleBorderColor(isDark)
    val haptics = LocalHapticFeedback.current

    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                } else Modifier
            )
    ) {
        Box(content = content)
    }
}

/**
 * Expressive Section Header with glowing icon badge, title, subtitle, and optional trailing content.
 */
@Composable
fun ExpressiveSectionHeader(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = trailingContent
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    accentColor.copy(alpha = 0.24f),
                                    accentColor.copy(alpha = 0.10f)
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            color = accentColor.copy(alpha = 0.32f),
                            shape = RoundedCornerShape(13.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(MasroufiTokens.Spacing.sm))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                content = trailing
            )
        }
    }
}

/**
 * Spring-animated expressive progress bar with rounded capsule fill and soft track.
 */
@Composable
fun ExpressiveAnimatedProgressBar(
    progress: Float,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val safeTarget = if (progress.isNaN() || progress.isInfinite()) 0f else progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = safeTarget,
        animationSpec = ExpressiveMotion.fluidSpring(),
        label = "expressive_progress"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        if (animatedProgress > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress.coerceIn(0.03f, 1f))
                    .height(height)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                color.copy(alpha = 0.85f),
                                color
                            )
                        )
                    )
            )
        }
    }
}

/**
 * Expressive morphing filter chip with spring corner radius & color transitions.
 */
@Composable
fun ExpressivePillChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    icon: ImageVector? = leadingIcon,
    testTag: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val haptics = LocalHapticFeedback.current
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) MasroufiTokens.CornerRadius.chipSelected else MasroufiTokens.CornerRadius.chip,
        animationSpec = ExpressiveMotion.bouncySpring(),
        label = "chip_corner"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = if (isDark) 0.26f else 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
        animationSpec = ExpressiveMotion.snappySpring(),
        label = "chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.65f else 0.45f),
        animationSpec = ExpressiveMotion.snappySpring(),
        label = "chip_border"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) accentColor else if (isDark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = ExpressiveMotion.snappySpring(),
        label = "chip_content"
    )

    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        shape = shape,
        color = bgColor,
        contentColor = contentColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(shape)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Optical Liquid Glass surface renderer activated when a background wallpaper is in use.
 * Layers ultra-translucent refractive body tint, curved top meniscus gloss, subtle caustic
 * bottom bounce, micro-frosted dispersion grain, and a prismatic Fresnel specular rim.
 */
fun Modifier.liquidGlassDock(
    cornerRadius: Dp = MasroufiTokens.CornerRadius.dock,
    isDark: Boolean = false,
    accentColor: Color = Color(0xFF4F7CFF)
): Modifier = drawWithCache {
    val rPx = cornerRadius.toPx()
    val corner = androidx.compose.ui.geometry.CornerRadius(rPx, rPx)
    val strokeOuter = 1.4.dp.toPx()
    val strokeInner = 0.75.dp.toPx()
    val insetRim = 1.6.dp.toPx()
    val insetMeniscusX = 3.dp.toPx()
    val insetMeniscusTop = 1.5.dp.toPx()

    val bodyGradient = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF1C2436).copy(alpha = 0.44f),
                Color(0xFF0E131D).copy(alpha = 0.30f),
                Color(0xFF151C2C).copy(alpha = 0.42f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.58f),
                Color.White.copy(alpha = 0.34f),
                Color.White.copy(alpha = 0.48f)
            )
        )
    }

    val meniscusGloss = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isDark) 0.26f else 0.62f),
            Color.White.copy(alpha = if (isDark) 0.08f else 0.20f),
            Color.Transparent
        ),
        startY = 0f,
        endY = size.height * 0.52f
    )

    val bottomCaustic = Brush.verticalGradient(
        colors = listOf(
            Color.Transparent,
            accentColor.copy(alpha = if (isDark) 0.14f else 0.10f),
            Color.White.copy(alpha = if (isDark) 0.12f else 0.26f)
        ),
        startY = size.height * 0.62f,
        endY = size.height
    )

    val prismaticRim = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isDark) 0.72f else 0.96f),
            Color(0xFF9BE7FF).copy(alpha = if (isDark) 0.36f else 0.42f),
            accentColor.copy(alpha = if (isDark) 0.44f else 0.34f),
            Color.White.copy(alpha = if (isDark) 0.42f else 0.78f)
        ),
        start = Offset.Zero,
        end = Offset(size.width, size.height)
    )

    val innerBevelColor = Color.White.copy(alpha = if (isDark) 0.18f else 0.48f)

    onDrawWithContent {
        // 1. Translucent refractive glass body
        drawRoundRect(
            brush = bodyGradient,
            cornerRadius = corner
        )

        // 2. Curved top meniscus specular reflection
        drawRoundRect(
            brush = meniscusGloss,
            topLeft = Offset(insetMeniscusX, insetMeniscusTop),
            size = androidx.compose.ui.geometry.Size(
                (size.width - insetMeniscusX * 2f).coerceAtLeast(0f),
                (size.height * 0.50f).coerceAtLeast(0f)
            ),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                (rPx - insetMeniscusTop).coerceAtLeast(0f),
                (rPx - insetMeniscusTop).coerceAtLeast(0f)
            )
        )

        // 3. Lower edge caustic light bounce
        drawRoundRect(
            brush = bottomCaustic,
            cornerRadius = corner
        )

        // 4. Micro-frosted dispersion grain
        drawRoundRect(
            brush = Glass3dTokens.eggShellNoiseBrush,
            cornerRadius = corner
        )

        // 5. Child content (gliding liquid droplet + icons + labels)
        drawContent()

        // 6. Inner crystal bevel rim
        drawRoundRect(
            color = innerBevelColor,
            topLeft = Offset(insetRim, insetRim),
            size = androidx.compose.ui.geometry.Size(
                (size.width - insetRim * 2f).coerceAtLeast(0f),
                (size.height - insetRim * 2f).coerceAtLeast(0f)
            ),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                (rPx - insetRim).coerceAtLeast(0f),
                (rPx - insetRim).coerceAtLeast(0f)
            ),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeInner)
        )

        // 7. Outer prismatic Fresnel glass rim
        drawRoundRect(
            brush = prismaticRim,
            topLeft = Offset(strokeOuter * 0.5f, strokeOuter * 0.5f),
            size = androidx.compose.ui.geometry.Size(
                (size.width - strokeOuter).coerceAtLeast(0f),
                (size.height - strokeOuter).coerceAtLeast(0f)
            ),
            cornerRadius = corner,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeOuter)
        )
    }
}

/**
 * Floating Translucent Glass Navigation Dock (CardTier.GLASS accent):
 * - Automatically upgrades to optical **Liquid Glass** with prismatic Fresnel rim, meniscus gloss,
 *   and a spring-gliding liquid droplet lens whenever a background wallpaper is active.
 * - Keeps crisp high-contrast standard M3 Expressive floating dock when no wallpaper is active.
 * - Generous breathing room above the system navigation bar (`WindowInsets.navigationBars`).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExpressiveGlassBottomDock(
    tabs: List<Triple<String, String, ImageVector>>,
    activeTabKey: String,
    onSelectTab: (Int, String) -> Unit,
    onLongPressTab: (String) -> Unit = {},
    onQuickAddTap: (() -> Unit)? = null,
    onQuickAddLongPress: (() -> Unit)? = null,
    isVoiceListening: Boolean = false,
    quickAddContentDescription: String = "Ajouter",
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val hasWallpaper = LocalHasBackgroundWallpaper.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val dockFill = if (isDark) MasroufiSurfaceContainerDark.copy(alpha = 0.96f) else MasroufiSurfaceContainerLight.copy(alpha = 0.97f)
    val rimColor = subtleBorderColor(isDark)
    val haptics = LocalHapticFeedback.current
    val hasCenterAction = onQuickAddTap != null
    val splitIndex = tabs.size / 2
    val selectedTabIndex = tabs.indexOfFirst { it.first == activeTabKey }.coerceAtLeast(0)
    val selectedSlotIndex = if (hasCenterAction && selectedTabIndex >= splitIndex) selectedTabIndex + 1 else selectedTabIndex

    @Composable
    fun CenterQuickAddButton(modifier: Modifier = Modifier) {
        val ctaBg by animateColorAsState(
            targetValue = if (isVoiceListening) AccentCoral else AccentEmerald,
            animationSpec = ExpressiveMotion.adaptiveSpring(),
            label = "dock_center_cta_bg"
        )
        val ctaFg = if (isVoiceListening) Color.White else Color(0xFF04261A)
        val ctaScale by animateFloatAsState(
            targetValue = if (isVoiceListening) 1.08f else 1f,
            animationSpec = ExpressiveMotion.adaptiveSpring(),
            label = "dock_center_cta_scale"
        )
        Box(
            modifier = modifier
                .size(52.dp)
                .scale(ctaScale)
                .shadow(elevation = if (isDark) 6.dp else 4.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(ctaBg)
                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                .combinedClickable(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (isVoiceListening) {
                            onQuickAddLongPress?.invoke()
                        } else {
                            onQuickAddTap?.invoke()
                        }
                    },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onQuickAddLongPress?.invoke()
                    }
                )
                .testTag("dock_quick_add_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isVoiceListening) Icons.Default.Mic else Icons.Default.Add,
                contentDescription = quickAddContentDescription,
                tint = ctaFg,
                modifier = Modifier.size(26.dp)
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        if (hasWallpaper) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .clip(MasroufiTokens.Shapes.dock)
                    .liquidGlassDock(
                        cornerRadius = MasroufiTokens.CornerRadius.dock,
                        isDark = isDark,
                        accentColor = primaryColor
                    )
                    .testTag("liquid_glass_bottom_dock")
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    val slotCount = (tabs.size + if (hasCenterAction) 1 else 0).coerceAtLeast(1)
                    val slotWidth = maxWidth / slotCount
                    val indicatorOffset by animateDpAsState(
                        targetValue = slotWidth * selectedSlotIndex,
                        animationSpec = ExpressiveMotion.adaptiveSpring(),
                        label = "liquid_droplet_offset"
                    )

                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffset)
                            .width(slotWidth)
                            .height(58.dp)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .then(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    Modifier.blur(16.dp)
                                } else {
                                    Modifier
                                }
                            )
                            .clip(CircleShape)
                            .background(primaryColor.copy(alpha = if (isDark) 0.30f else 0.20f))
                    )

                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffset)
                            .width(slotWidth)
                            .height(58.dp)
                            .padding(horizontal = 3.dp)
                            .clip(RoundedCornerShape(30.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = if (isDark) {
                                        listOf(
                                            Color.White.copy(alpha = 0.24f),
                                            primaryColor.copy(alpha = 0.28f),
                                            Color.White.copy(alpha = 0.10f)
                                        )
                                    } else {
                                        listOf(
                                            Color.White.copy(alpha = 0.86f),
                                            Color.White.copy(alpha = 0.62f),
                                            primaryColor.copy(alpha = 0.14f)
                                        )
                                    }
                                )
                            )
                            .border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = if (isDark) 0.32f else 0.72f),
                                shape = RoundedCornerShape(30.dp)
                            )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tabs.forEachIndexed { pageIdx, (key, label, icon) ->
                            if (hasCenterAction && pageIdx == splitIndex) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 58.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CenterQuickAddButton()
                                }
                            }
                            val isSelected = activeTabKey == key
                            val iconScale by animateFloatAsState(
                                targetValue = if (isSelected) 1.08f else 1.0f,
                                animationSpec = ExpressiveMotion.adaptiveSpring(),
                                label = "liquid_icon_scale_$key"
                            )
                            val activeContentColor = if (isDark) Color.White else primaryColor
                            val inactiveContentColor = if (isDark) {
                                Color.White.copy(alpha = 0.74f)
                            } else {
                                Color(0xFF141822).copy(alpha = 0.76f)
                            }
                            val itemTint by animateColorAsState(
                                targetValue = if (isSelected) activeContentColor else inactiveContentColor,
                                animationSpec = ExpressiveMotion.adaptiveSpring(),
                                label = "liquid_tint_$key"
                            )

                            val triggerSelect = {
                                if (!isSelected) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSelectTab(pageIdx, key)
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 58.dp)
                                    .clip(RoundedCornerShape(30.dp))
                                    .combinedClickable(
                                        onClick = triggerSelect,
                                        onLongClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onLongPressTab(key)
                                        }
                                    )
                                    .padding(vertical = 7.dp)
                                    .testTag("nav_tab_$key"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .testTag("nav_icon_$key"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = itemTint,
                                        modifier = Modifier
                                            .size(21.dp)
                                            .scale(iconScale)
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = itemTint
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Surface(
                shape = MasroufiTokens.Shapes.dock,
                color = dockFill,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 0.dp,
                shadowElevation = if (isDark) 10.dp else 8.dp,
                border = BorderStroke(1.dp, rimColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEachIndexed { pageIdx, (key, label, icon) ->
                        if (hasCenterAction && pageIdx == splitIndex) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 54.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CenterQuickAddButton()
                            }
                        }
                        val isSelected = activeTabKey == key
                        val pillWidth by animateDpAsState(
                            targetValue = if (isSelected) 50.dp else 38.dp,
                            animationSpec = ExpressiveMotion.adaptiveSpring(),
                            label = "dock_pill_w_$key"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.06f else 1.0f,
                            animationSpec = ExpressiveMotion.adaptiveSpring(),
                            label = "dock_icon_scale_$key"
                        )
                        val labelColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                primaryColor
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = ExpressiveMotion.adaptiveSpring(),
                            label = "dock_label_$key"
                        )

                        val triggerSelect = {
                            if (!isSelected) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectTab(pageIdx, key)
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .combinedClickable(
                                    onClick = triggerSelect,
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onLongPressTab(key)
                                    }
                                )
                                .testTag("nav_tab_$key"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(pillWidth)
                                    .height(32.dp)
                                    .then(
                                        if (isSelected) {
                                            Modifier
                                                .clip(CircleShape)
                                                .background(primaryColor.copy(alpha = if (isDark) 0.20f else 0.14f))
                                        } else {
                                            Modifier.clip(CircleShape)
                                        }
                                    )
                                    .combinedClickable(
                                        onClick = triggerSelect,
                                        onLongClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onLongPressTab(key)
                                        }
                                    )
                                    .testTag("nav_icon_$key"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(21.dp)
                                        .scale(iconScale)
                                )
                            }
                            Text(
                                text = label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = labelColor
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Phase 4 (2027 API 37 / Large-Screen Readiness):
 * Vertical glass navigation rail rendered automatically on screens >= 600dp wide
 * (tablets, unfolded foldables, and wide multi-window panes), matching Masroufi's
 * 3-level tonal dock aesthetic, integrated Quick-Add + Voice CTA, RTL layout direction,
 * and 48dp+ touch target guarantees.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExpressiveGlassNavigationRail(
    tabs: List<Triple<String, String, ImageVector>>,
    activeTabKey: String,
    onSelectTab: (Int, String) -> Unit,
    onLongPressTab: (String) -> Unit = {},
    onQuickAddTap: (() -> Unit)? = null,
    onQuickAddLongPress: (() -> Unit)? = null,
    isVoiceListening: Boolean = false,
    quickAddContentDescription: String = "Ajouter",
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val hasWallpaper = LocalHasBackgroundWallpaper.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val railFill = if (isDark) MasroufiSurfaceContainerDark.copy(alpha = 0.96f) else MasroufiSurfaceContainerLight.copy(alpha = 0.97f)
    val rimColor = subtleBorderColor(isDark)
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .fillMaxHeight()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 12.dp, top = 10.dp, bottom = 14.dp, end = 6.dp)
            .testTag("expressive_glass_navigation_rail"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(88.dp)
                .clip(RoundedCornerShape(28.dp))
                .then(
                    if (hasWallpaper) {
                        Modifier.liquidGlassDock(
                            cornerRadius = 28.dp,
                            isDark = isDark,
                            accentColor = primaryColor
                        )
                    } else {
                        Modifier
                            .background(railFill)
                            .border(
                                width = 1.dp,
                                color = rimColor,
                                shape = RoundedCornerShape(28.dp)
                            )
                    }
                )
                .padding(horizontal = 8.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (onQuickAddTap != null) {
                val ctaBg by animateColorAsState(
                    targetValue = if (isVoiceListening) AccentCoral else AccentEmerald,
                    animationSpec = ExpressiveMotion.adaptiveSpring(),
                    label = "rail_cta_bg"
                )
                val ctaFg = if (isVoiceListening) Color.White else Color(0xFF04261A)
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(ctaBg)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .combinedClickable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (isVoiceListening) onQuickAddLongPress?.invoke() else onQuickAddTap()
                            },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onQuickAddLongPress?.invoke()
                            }
                        )
                        .testTag("dock_quick_add_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isVoiceListening) Icons.Default.Mic else Icons.Default.Add,
                        contentDescription = quickAddContentDescription,
                        tint = ctaFg,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            tabs.forEachIndexed { idx, (key, label, icon) ->
                val isSelected = activeTabKey == key
                val labelColor by animateColorAsState(
                    targetValue = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "rail_label_color_$key"
                )
                val triggerSelect: () -> Unit = {
                    if (!isSelected) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelectTab(idx, key)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .combinedClickable(
                            onClick = triggerSelect,
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPressTab(key)
                            }
                        )
                        .padding(vertical = 4.dp)
                        .testTag("nav_tab_$key"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(34.dp)
                            .then(
                                if (isSelected) {
                                    Modifier
                                        .clip(CircleShape)
                                        .background(primaryColor.copy(alpha = if (isDark) 0.20f else 0.14f))
                                } else {
                                    Modifier.clip(CircleShape)
                                }
                            )
                            .testTag("nav_icon_$key"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                        color = labelColor
                    )
                }
            }
        }
    }
}

/**
 * Tesler's Law Single-Open Accordion Glass Card.
 * Keeps screens calm and breathable by collapsing secondary complexity behind a scannable
 * header with an icon badge, concise subtitle, live summary pill, and smooth spring reveal.
 */
@Composable
fun ExpressiveAccordionCard(
    title: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    summaryBadge: String? = null,
    summaryBadgeColor: Color = MaterialTheme.colorScheme.primary,
    icon: ImageVector? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    headerTestTag: String? = null,
    expandContentDescription: String = title,
    content: @Composable ColumnScope.() -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = ExpressiveMotion.snappySpring(),
        label = "accordion_chevron_$title"
    )
    val rimColor by animateColorAsState(
        targetValue = if (isExpanded) accentColor else Color.Transparent,
        animationSpec = ExpressiveMotion.snappySpring(),
        label = "accordion_rim_$title"
    )

    ExpressiveGlassCard(
        tier = CardTier.STANDARD,
        cornerRadius = MasroufiTokens.CornerRadius.card,
        accentRimColor = null,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MasroufiTokens.CornerRadius.card))
                .clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggle()
                }
                .then(if (headerTestTag != null) Modifier.testTag(headerTestTag) else Modifier)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = if (isExpanded) 0.22f else 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!summaryBadge.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = summaryBadgeColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, summaryBadgeColor.copy(alpha = 0.28f))
                ) {
                    Text(
                        text = summaryBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = summaryBadgeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Icon(
                imageVector = Icons.Default.ExpandMore,
                contentDescription = expandContentDescription,
                tint = if (isExpanded) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(22.dp)
                    .rotate(chevronRotation)
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(animationSpec = ExpressiveMotion.snappySpring()) + fadeIn(),
            exit = shrinkVertically(animationSpec = ExpressiveMotion.snappySpring()) + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                content()
            }
        }
    }
}

