package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.shader.LiquidGlassConfig
import com.example.shader.LiquidGlassShader
import com.example.shader.NavTab
import com.example.shader.OverlayInteractionMode
import com.example.ui.theme.IgCyan
import com.example.ui.theme.IgMagenta
import com.example.ui.theme.PureWhite
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
data class LiquidBarGeometry(
    val barRect: Rect = Rect.Zero,
    val barCornerRadiusPx: Float = 0f,
    val pillRect: Rect = Rect.Zero,
    val pillCornerRadiusPx: Float = 0f,
    val dropletBoost: Float = 0f
)

@Composable
fun LiquidGlassPreviewBar(
    selectedTab: NavTab,
    glassConfig: LiquidGlassConfig,
    viewportTopLeftInRoot: Offset,
    onSelectTab: (NavTab) -> Unit,
    onGeometryChanged: (LiquidBarGeometry) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = remember { NavTab.entries }
    val tabCount = tabs.size
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val isInteractive = glassConfig.interactionMode == OverlayInteractionMode.InteractiveBar

    var barBoundsInRoot by remember { mutableStateOf(Rect.Zero) }
    var isDragging by remember { mutableStateOf(false) }
    var rawDragIndex by remember { mutableFloatStateOf(selectedTab.index.toFloat()) }
    var lastHapticSlot by remember { mutableIntStateOf(selectedTab.index) }
    var dragVelocityStretch by remember { mutableFloatStateOf(0f) }

    val targetIndex = if (isDragging) rawDragIndex else selectedTab.index.toFloat()

    val animatedIndex by animateFloatAsState(
        targetValue = targetIndex,
        animationSpec = if (isDragging) {
            spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessHigh)
        } else {
            spring(dampingRatio = 0.62f, stiffness = 360f)
        },
        label = "preview_droplet_index"
    )

    val dropletBoost by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
        label = "preview_droplet_boost"
    )

    val stretchFactor by animateFloatAsState(
        targetValue = if (isDragging) {
            (0.14f + dragVelocityStretch.coerceIn(0f, 0.24f))
        } else {
            (abs(animatedIndex - selectedTab.index.toFloat()) * 0.26f).coerceIn(0f, 0.28f)
        },
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 340f),
        label = "preview_droplet_stretch"
    )

    val horizontalInsetPx = with(density) { 8.dp.toPx() }
    val verticalInsetPx = with(density) { 6.dp.toPx() }

    val computedGeometry = remember(
        barBoundsInRoot,
        viewportTopLeftInRoot,
        animatedIndex,
        dropletBoost,
        stretchFactor,
        glassConfig.cornerRadiusPercent,
        isInteractive
    ) {
        if (barBoundsInRoot == Rect.Zero || barBoundsInRoot.width <= 1f) {
            LiquidBarGeometry()
        } else {
            val relBar = Rect(
                left = barBoundsInRoot.left - viewportTopLeftInRoot.x,
                top = barBoundsInRoot.top - viewportTopLeftInRoot.y,
                right = barBoundsInRoot.right - viewportTopLeftInRoot.x,
                bottom = barBoundsInRoot.bottom - viewportTopLeftInRoot.y
            )
            val barCornerR = (relBar.height * (glassConfig.cornerRadiusPercent / 100f))
                .coerceAtMost(relBar.height * 0.5f)
            val innerWidth = (relBar.width - horizontalInsetPx * 2f).coerceAtLeast(1f)
            val slotWidth = innerWidth / tabCount
            val basePillWidth = (slotWidth * 0.94f).coerceAtLeast(20f)
            val stretchedWidth = (basePillWidth * (1f + stretchFactor)).coerceAtMost(innerWidth * 0.34f)
            val pillHeight = (relBar.height - verticalInsetPx * 2f) *
                (1f + dropletBoost * 0.05f - stretchFactor * 0.14f)

            val pillCenterX = (relBar.left + horizontalInsetPx + (animatedIndex + 0.5f) * slotWidth)
                .coerceIn(
                    relBar.left + horizontalInsetPx + stretchedWidth * 0.5f,
                    relBar.right - horizontalInsetPx - stretchedWidth * 0.5f
                )
            val pillRect = if (isInteractive) {
                Rect(
                    left = pillCenterX - stretchedWidth * 0.5f,
                    top = relBar.center.y - pillHeight * 0.5f,
                    right = pillCenterX + stretchedWidth * 0.5f,
                    bottom = relBar.center.y + pillHeight * 0.5f
                )
            } else {
                Rect.Zero
            }
            LiquidBarGeometry(
                barRect = relBar,
                barCornerRadiusPx = barCornerR,
                pillRect = pillRect,
                pillCornerRadiusPx = pillHeight * 0.5f,
                dropletBoost = dropletBoost
            )
        }
    }

    LaunchedEffect(computedGeometry) {
        onGeometryChanged(computedGeometry)
    }

    val barShape = RoundedCornerShape(percent = glassConfig.cornerRadiusPercent.coerceIn(20, 50))
    val useFallbackPaint = !LiquidGlassShader.isAgslSupported

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = glassConfig.horizontalMarginDp.dp)
            .height(glassConfig.barHeightDp.dp)
            .testTag("liquid_glass_preview_bar")
            .onGloballyPositioned { coords ->
                barBoundsInRoot = coords.boundsInRoot()
            }
            .clip(barShape)
            .pointerInput(tabCount) {
                detectTapGestures { offset ->
                    val slotW = size.width.toFloat() / tabCount
                    val idx = (offset.x / slotW).toInt().coerceIn(0, tabCount - 1)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectTab(tabs[idx])
                }
            }
            .pointerInput(tabCount) {
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        isDragging = true
                        val slotW = size.width.toFloat() / tabCount
                        rawDragIndex = ((startOffset.x / slotW) - 0.5f)
                            .coerceIn(0f, (tabCount - 1).toFloat())
                        lastHapticSlot = rawDragIndex.roundToInt().coerceIn(0, tabCount - 1)
                        dragVelocityStretch = 0.08f
                    },
                    onDragEnd = {
                        val snapped = rawDragIndex.roundToInt().coerceIn(0, tabCount - 1)
                        isDragging = false
                        dragVelocityStretch = 0f
                        onSelectTab(tabs[snapped])
                    },
                    onDragCancel = {
                        isDragging = false
                        dragVelocityStretch = 0f
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val slotW = (size.width.toFloat() / tabCount).coerceAtLeast(1f)
                        rawDragIndex = ((change.position.x / slotW) - 0.5f)
                            .coerceIn(0f, (tabCount - 1).toFloat())
                        dragVelocityStretch = (abs(dragAmount) / 36f).coerceIn(0f, 0.25f)
                        val nearest = rawDragIndex.roundToInt().coerceIn(0, tabCount - 1)
                        if (nearest != lastHapticSlot) {
                            lastHapticSlot = nearest
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(tabs[nearest])
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (size.height * (glassConfig.cornerRadiusPercent / 100f))
                .coerceAtMost(size.height * 0.5f)
            if (useFallbackPaint) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF282D3B).copy(alpha = (0.45f + glassConfig.tintAlpha * 0.4f).coerceIn(0.42f, 0.85f)),
                            Color(0xFF10131C).copy(alpha = (0.58f + glassConfig.tintAlpha * 0.35f).coerceIn(0.55f, 0.90f))
                        )
                    ),
                    cornerRadius = CornerRadius(radius, radius)
                )
                if (isInteractive) {
                    val innerW = size.width - horizontalInsetPx * 2f
                    val slotW = innerW / tabCount
                    val pW = (slotW * 0.94f) * (1f + stretchFactor)
                    val pH = size.height - verticalInsetPx * 2f
                    val pLeft = (horizontalInsetPx + (animatedIndex + 0.5f) * slotW - pW * 0.5f)
                        .coerceIn(horizontalInsetPx, size.width - horizontalInsetPx - pW)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.24f + dropletBoost * 0.12f),
                                Color.White.copy(alpha = 0.10f)
                            )
                        ),
                        topLeft = Offset(pLeft, verticalInsetPx),
                        size = Size(pW, pH),
                        cornerRadius = CornerRadius(pH * 0.5f, pH * 0.5f)
                    )
                }
            }

            val rimAlpha = (0.20f + 0.38f * glassConfig.specularIntensity).coerceIn(0.08f, 0.65f)
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        PureWhite.copy(alpha = rimAlpha),
                        Color.White.copy(alpha = rimAlpha * 0.22f),
                        IgCyan.copy(alpha = rimAlpha * 0.40f * glassConfig.chromaticAberration),
                        IgMagenta.copy(alpha = rimAlpha * 0.32f * glassConfig.chromaticAberration),
                        PureWhite.copy(alpha = rimAlpha * 0.64f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                ),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = 1.2.dp.toPx())
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            tabs.forEach { tab ->
                val distance = abs(animatedIndex - tab.index.toFloat())
                val focusFactor = (1f - distance).coerceIn(0f, 1f)
                val isSelected = selectedTab == tab
                val iconScale = if (isInteractive) 1f + focusFactor * (0.12f + dropletBoost * 0.14f) else 1f
                val labelText = when (tab) {
                    NavTab.Home -> stringResource(R.string.nav_home)
                    NavTab.Reels -> stringResource(R.string.nav_reels)
                    NavTab.Messages -> stringResource(R.string.nav_messages)
                    NavTab.Search -> stringResource(R.string.nav_search)
                    NavTab.Profile -> stringResource(R.string.nav_profile)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("preview_tab_${tab.id}")
                        .semantics {
                            contentDescription = labelText
                            role = Role.Tab
                            selected = isSelected
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val iconTint = PureWhite.copy(
                        alpha = if (isInteractive) 0.72f + 0.28f * focusFactor else 0.55f
                    )
                    val icon = when (tab) {
                        NavTab.Home -> if (isSelected) Icons.Rounded.Home else Icons.Outlined.Home
                        NavTab.Reels -> if (isSelected) Icons.Rounded.Movie else Icons.Outlined.Movie
                        NavTab.Messages -> if (isSelected) Icons.AutoMirrored.Rounded.Send else Icons.AutoMirrored.Outlined.Send
                        NavTab.Search -> if (isSelected) Icons.Rounded.Search else Icons.Outlined.Search
                        NavTab.Profile -> if (isSelected) Icons.Rounded.Person else Icons.Outlined.Person
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier
                            .size(25.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                                if (tab == NavTab.Messages) rotationZ = -24f
                            }
                    )
                }
            }
        }
    }
}
