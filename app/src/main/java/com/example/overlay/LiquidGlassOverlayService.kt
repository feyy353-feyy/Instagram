package com.example.overlay

import android.app.Dialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color as AndroidColor
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.WindowManager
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.R
import com.example.shader.LiquidGlassConfig
import com.example.shader.NavTab
import com.example.shader.OverlayInteractionMode
import com.example.shader.OverlayLiquidShader
import com.example.ui.theme.IgCyan
import com.example.ui.theme.IgMagenta
import com.example.ui.theme.LiquidGlassTheme
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Foreground Service hosting a precision-anchored system overlay window (Dialog with
 * TYPE_APPLICATION_OVERLAY) using Gravity.TOP|START + FLAG_LAYOUT_IN_SCREEN|FLAG_LAYOUT_NO_LIMITS
 * so it snaps pixel-for-pixel onto Instagram's real detected bottom bar bounds with ZERO
 * vertical stacking/double-bar mismatch across all Android OEMs.
 */
class LiquidGlassOverlayService : Service() {

    companion object {
        const val ACTION_START = "com.example.overlay.ACTION_START"
        const val ACTION_STOP = "com.example.overlay.ACTION_STOP"
        private const val NOTIFICATION_CHANNEL_ID = "liquid_glass_overlay_channel"
        private const val NOTIFICATION_ID = 4201
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlayDialog: Dialog? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var composeView: ComposeView? = null
    private var isTemporarilyPassingThrough = false

    private var currentWindowLeftPx = 0
    private var currentWindowTopPx = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        OverlayStateHub.setServiceRunning(true)

        serviceScope.launch {
            combine(
                OverlayStateHub.config,
                OverlayStateHub.isInstagramForeground,
                OverlayStateHub.detectedBar
            ) { config, isIgForeground, detectedBar ->
                Triple(config, isIgForeground, detectedBar)
            }.collect { (config, isIgForeground, detectedBar) ->
                val canDraw = OverlayPermissionHelper.canDrawOverlays(this@LiquidGlassOverlayService)
                val shouldShow = canDraw && when {
                    config.testOverlayEverywhere -> true
                    !config.isMasterEnabled || !isIgForeground -> false
                    config.autoAnchorToInstagram -> detectedBar != null
                    else -> true
                }

                if (shouldShow) {
                    showOrUpdateOverlay(config, detectedBar)
                } else {
                    hideOverlay()
                }
                updateNotification(config)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val current = OverlayStateHub.config.value
            OverlayStateHub.updateConfig(
                current.copy(isMasterEnabled = false, testOverlayEverywhere = false)
            )
            stopSelf()
            return START_NOT_STICKY
        }

        if (!OverlayPermissionHelper.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification(OverlayStateHub.config.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val cfg = OverlayStateHub.config.value
        val detectedBar = OverlayStateHub.detectedBar.value
        val shouldShow = when {
            cfg.testOverlayEverywhere -> true
            !cfg.isMasterEnabled || !OverlayStateHub.isInstagramForeground.value -> false
            cfg.autoAnchorToInstagram -> detectedBar != null
            else -> true
        }
        if (shouldShow) {
            showOrUpdateOverlay(cfg, detectedBar)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        hideOverlay()
        OverlayStateHub.setServiceRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun showOrUpdateOverlay(config: LiquidGlassConfig, detectedBar: DetectedInstagramBar?) {
        if (overlayDialog == null) {
            createOverlayDialog(config, detectedBar)
        } else {
            applyWindowConfiguration(overlayDialog!!, config, detectedBar)
        }
    }

    private fun createOverlayDialog(config: LiquidGlassConfig, detectedBar: DetectedInstagramBar?) {
        val themedCtx = ContextThemeWrapper(this, android.R.style.Theme_Translucent_NoTitleBar)
        val owner = OverlayLifecycleOwner()
        lifecycleOwner = owner

        val view = ComposeView(themedCtx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent {
                LiquidGlassTheme {
                    val liveConfig by OverlayStateHub.config.collectAsStateWithLifecycle()
                    val activeTab by OverlayStateHub.activeTab.collectAsStateWithLifecycle()
                    FloatingLiquidGlassPill(
                        config = liveConfig,
                        selectedTab = activeTab,
                        onSelectTab = { tab, localX, localY ->
                            OverlayStateHub.setActiveTab(tab)
                            dispatchTapThroughToInstagram(tab, localX, localY)
                        }
                    )
                }
            }
        }
        composeView = view

        val dialog = Dialog(themedCtx, android.R.style.Theme_Translucent_NoTitleBar).apply {
            setCancelable(false)
            setCanceledOnTouchOutside(false)
            setContentView(view)
        }

        dialog.window?.decorView?.apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
        }

        applyWindowConfiguration(dialog, config, detectedBar)
        owner.moveToResumed()
        runCatching { dialog.show() }
        overlayDialog = dialog
    }

    private fun applyWindowConfiguration(
        dialog: Dialog,
        config: LiquidGlassConfig,
        detectedBar: DetectedInstagramBar?
    ) {
        val window = dialog.window ?: return
        val density = resources.displayMetrics.density
        val (screenWidthPx, screenHeightPx) = getScreenDimensionsPx()
        val fineOffsetYPx = (config.fineOffsetYDp * density).roundToInt()

        val barLeftPx: Int
        val barTopPx: Int
        val barWidthPx: Int
        val barHeightPx: Int

        if (!config.testOverlayEverywhere && config.autoAnchorToInstagram && detectedBar != null) {
            // Exact pixel-lock onto Instagram's real bottom bar bounds + anti-leak edge bleed
            val bleedPx = if (config.interactionMode == OverlayInteractionMode.InteractiveBar) {
                (config.edgeBleedDp * density).roundToInt()
            } else {
                (1.5f * density).roundToInt()
            }
            val r = detectedBar.boundsInScreen
            val clampedLeft = (r.left - bleedPx).coerceAtLeast(0)
            val clampedRight = (r.right + bleedPx).coerceAtMost(screenWidthPx)
            val clampedTop = (r.top - bleedPx + fineOffsetYPx).coerceAtLeast(0)
            val clampedBottom = (r.bottom + bleedPx + fineOffsetYPx).coerceAtMost(screenHeightPx)

            barLeftPx = clampedLeft
            barTopPx = clampedTop
            barWidthPx = (clampedRight - clampedLeft).coerceAtLeast((200 * density).roundToInt())
            barHeightPx = (clampedBottom - clampedTop).coerceAtLeast((46 * density).roundToInt())
        } else {
            // Manual geometry mode (or Live Test Everywhere preview)
            val horizontalMarginPx = (config.horizontalMarginDp * density).roundToInt()
            barWidthPx = (screenWidthPx - horizontalMarginPx * 2).coerceAtLeast((220 * density).roundToInt())
            barHeightPx = (config.barHeightDp * density).roundToInt()
            val bottomOffsetPx = (config.bottomOffsetDp * density).roundToInt()
            barLeftPx = horizontalMarginPx
            barTopPx = (screenHeightPx - bottomOffsetPx - barHeightPx + fineOffsetYPx)
                .coerceIn(0, (screenHeightPx - barHeightPx).coerceAtLeast(0))
        }

        currentWindowLeftPx = barLeftPx
        currentWindowTopPx = barTopPx

        val cornerRadiusPx = (barHeightPx * (config.cornerRadiusPercent / 100f))
            .coerceAtMost(barHeightPx * 0.5f)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        window.setType(overlayType)
        window.setFormat(PixelFormat.TRANSLUCENT)
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0f)

        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        val isPassthrough = isTemporarilyPassingThrough ||
            config.interactionMode == OverlayInteractionMode.PassthroughGlass

        if (isPassthrough) {
            window.addFlags(baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            window.addFlags(baseFlags)
        }

        // Rounded pill drawable required by SurfaceFlinger to clip hardware cross-window blur strictly to pill shape
        val pillMask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerRadiusPx
            setColor(AndroidColor.argb(6, 12, 16, 26))
        }
        window.setBackgroundDrawable(pillMask)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val effectiveBlur = if (config.interactionMode == OverlayInteractionMode.InteractiveBar) {
                config.crossWindowBlurPx.coerceIn(0, 120)
            } else {
                // Keep blur crisp in Passthrough Glass Skin so native IG icons remain legible
                config.crossWindowBlurPx.coerceAtMost(28).coerceAtLeast(0)
            }
            window.setBackgroundBlurRadius(effectiveBlur)
        }

        // Absolute screen-coordinate positioning (immune to OEM nav-bar Gravity.BOTTOM shifts)
        window.setGravity(Gravity.TOP or Gravity.START)
        window.setLayout(barWidthPx, barHeightPx)

        val lp = window.attributes
        lp.x = barLeftPx
        lp.y = barTopPx
        lp.width = barWidthPx
        lp.height = barHeightPx
        window.attributes = lp
    }

    private fun dispatchTapThroughToInstagram(tab: NavTab, localX: Float, localY: Float) {
        if (!OverlayStateHub.isInstagramForeground.value) return
        val dispatcher = OverlayStateHub.onDispatchInstagramTab ?: return

        val globalX = currentWindowLeftPx + localX
        val globalY = currentWindowTopPx + localY

        serviceScope.launch {
            isTemporarilyPassingThrough = true
            overlayDialog?.let {
                applyWindowConfiguration(it, OverlayStateHub.config.value, OverlayStateHub.detectedBar.value)
            }
            delay(25)
            dispatcher.invoke(tab, globalX, globalY)
            delay(65)
            isTemporarilyPassingThrough = false
            overlayDialog?.let {
                applyWindowConfiguration(it, OverlayStateHub.config.value, OverlayStateHub.detectedBar.value)
            }
        }
    }

    private fun hideOverlay() {
        runCatching { overlayDialog?.dismiss() }
        overlayDialog = null
        composeView = null
        lifecycleOwner?.moveToDestroyed()
        lifecycleOwner = null
    }

    private fun getScreenDimensionsPx(): Pair<Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            @Suppress("DEPRECATION")
            val dm = DisplayMetrics().also { wm.defaultDisplay.getMetrics(it) }
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(config: LiquidGlassConfig): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, LiquidGlassOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val bodyText = if (config.testOverlayEverywhere) {
            getString(R.string.notif_text_test)
        } else {
            getString(R.string.notif_text_ig)
        }

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(bodyText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .build()
    }

    private fun updateNotification(config: LiquidGlassConfig) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification(config))
    }
}

@Composable
private fun FloatingLiquidGlassPill(
    config: LiquidGlassConfig,
    selectedTab: NavTab,
    onSelectTab: (tab: NavTab, localX: Float, localY: Float) -> Unit
) {
    val tabs = remember { NavTab.entries }
    val tabCount = tabs.size
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val isInteractive = config.interactionMode == OverlayInteractionMode.InteractiveBar

    var isDragging by remember { mutableStateOf(false) }
    var rawDragIndex by remember { mutableFloatStateOf(selectedTab.index.toFloat()) }
    var lastHapticSlot by remember { mutableIntStateOf(selectedTab.index) }
    var velocityStretch by remember { mutableFloatStateOf(0f) }

    val targetIndex = if (isDragging) rawDragIndex else selectedTab.index.toFloat()

    val animatedIndex by animateFloatAsState(
        targetValue = targetIndex,
        animationSpec = if (isDragging) {
            spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessHigh)
        } else {
            spring(dampingRatio = 0.60f, stiffness = 360f)
        },
        label = "overlay_droplet_index"
    )

    val dropletBoost by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
        label = "overlay_droplet_boost"
    )

    val stretchFactor by animateFloatAsState(
        targetValue = if (isDragging) {
            0.14f + velocityStretch.coerceIn(0f, 0.24f)
        } else {
            (abs(animatedIndex - selectedTab.index.toFloat()) * 0.25f).coerceIn(0f, 0.28f)
        },
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 340f),
        label = "overlay_droplet_stretch"
    )

    val agslShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            OverlayLiquidShader.createShader()
        } else {
            null
        }
    }

    var shaderTime by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(agslShader != null) {
        if (agslShader != null) {
            val start = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                shaderTime = ((now - start) / 1_000_000_000f) % 628.3185f
            }
        }
    }

    val shape = RoundedCornerShape(percent = config.cornerRadiusPercent.coerceIn(15, 50))
    val horizontalInsetPx = with(density) { 8.dp.toPx() }
    val verticalInsetPx = with(density) { 6.dp.toPx() }

    // Effective tint: keep translucent in Passthrough Glass Skin so native IG icons stay crystal clear
    val effectiveConfig = remember(config, isInteractive) {
        if (isInteractive) config else config.copy(tintAlpha = config.tintAlpha.coerceAtMost(0.22f))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .then(
                if (isInteractive) {
                    Modifier
                        .pointerInput(tabCount) {
                            detectTapGestures { offset ->
                                val slotW = size.width.toFloat() / tabCount
                                val idx = (offset.x / slotW).toInt().coerceIn(0, tabCount - 1)
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectTab(tabs[idx], offset.x, offset.y)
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
                                    velocityStretch = 0.1f
                                },
                                onDragEnd = {
                                    val snapped = rawDragIndex.roundToInt().coerceIn(0, tabCount - 1)
                                    isDragging = false
                                    velocityStretch = 0f
                                    val slotW = size.width.toFloat() / tabCount
                                    onSelectTab(tabs[snapped], (snapped + 0.5f) * slotW, size.height * 0.5f)
                                },
                                onDragCancel = {
                                    isDragging = false
                                    velocityStretch = 0f
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    val slotW = (size.width.toFloat() / tabCount).coerceAtLeast(1f)
                                    rawDragIndex = ((change.position.x / slotW) - 0.5f)
                                        .coerceIn(0f, (tabCount - 1).toFloat())
                                    velocityStretch = (abs(dragAmount) / 36f).coerceIn(0f, 0.25f)
                                    val nearest = rawDragIndex.roundToInt().coerceIn(0, tabCount - 1)
                                    if (nearest != lastHapticSlot) {
                                        lastHapticSlot = nearest
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        OverlayStateHub.setActiveTab(tabs[nearest])
                                    }
                                }
                            )
                        }
                } else {
                    Modifier
                }
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val barCornerR = (size.height * (effectiveConfig.cornerRadiusPercent / 100f))
                .coerceAtMost(size.height * 0.5f)
            val innerW = (size.width - horizontalInsetPx * 2f).coerceAtLeast(1f)
            val slotW = innerW / tabCount
            val basePillW = (slotW * 0.92f).coerceAtLeast(20f)
            val stretchedW = (basePillW * (1f + stretchFactor)).coerceAtMost(innerW * 0.36f)
            val pillH = (size.height - verticalInsetPx * 2f) *
                (1f + dropletBoost * 0.05f - stretchFactor * 0.12f)
            val pillCenterX = (horizontalInsetPx + (animatedIndex + 0.5f) * slotW)
                .coerceIn(
                    horizontalInsetPx + stretchedW * 0.5f,
                    size.width - horizontalInsetPx - stretchedW * 0.5f
                )
            val pillRect = Rect(
                left = pillCenterX - stretchedW * 0.5f,
                top = (size.height - pillH) * 0.5f,
                right = pillCenterX + stretchedW * 0.5f,
                bottom = (size.height + pillH) * 0.5f
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader != null) {
                val shaderBrush = OverlayLiquidShader.updateAndBuildBrush(
                    shader = agslShader,
                    width = size.width,
                    height = size.height,
                    barCornerRadiusPx = barCornerR,
                    pillRect = pillRect,
                    pillCornerRadiusPx = pillH * 0.5f,
                    config = effectiveConfig,
                    dropletBoost = dropletBoost,
                    showDroplet = isInteractive,
                    timeSeconds = shaderTime
                )
                drawRect(brush = shaderBrush)
            } else {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF1D2230).copy(alpha = (effectiveConfig.tintAlpha + 0.10f).coerceIn(0.14f, 0.94f)),
                            Color(0xFF0C0F18).copy(alpha = (effectiveConfig.tintAlpha + 0.16f).coerceIn(0.18f, 0.96f))
                        )
                    ),
                    cornerRadius = CornerRadius(barCornerR, barCornerR)
                )
                if (isInteractive) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                PureWhite.copy(alpha = 0.24f + dropletBoost * 0.12f),
                                PureWhite.copy(alpha = 0.09f)
                            )
                        ),
                        topLeft = Offset(pillRect.left, pillRect.top),
                        size = Size(pillRect.width, pillRect.height),
                        cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f)
                    )
                }
                val rimAlpha = (0.24f + 0.42f * effectiveConfig.specularIntensity).coerceIn(0.15f, 0.72f)
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            PureWhite.copy(alpha = rimAlpha),
                            IgCyan.copy(alpha = rimAlpha * 0.45f * effectiveConfig.chromaticAberration),
                            IgMagenta.copy(alpha = rimAlpha * 0.35f * effectiveConfig.chromaticAberration),
                            PureWhite.copy(alpha = rimAlpha * 0.65f)
                        )
                    ),
                    cornerRadius = CornerRadius(barCornerR, barCornerR),
                    style = Stroke(width = 1.25.dp.toPx())
                )
            }
        }

        if (isInteractive) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                tabs.forEach { tab ->
                    val focus = (1f - abs(animatedIndex - tab.index.toFloat())).coerceIn(0f, 1f)
                    val isSelected = selectedTab == tab
                    val iconScale = 1f + focus * (0.12f + dropletBoost * 0.14f)
                    val tint = PureWhite.copy(alpha = 0.74f + 0.26f * focus)

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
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
                            tint = tint,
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
}
