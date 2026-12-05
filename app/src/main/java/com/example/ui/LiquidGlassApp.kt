package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.overlay.OverlayPermissionHelper
import com.example.shader.GlassPreset
import com.example.shader.LiquidGlassConfig
import com.example.shader.LiquidGlassShader
import com.example.shader.NavTab
import com.example.shader.OverlayInteractionMode
import com.example.ui.components.LiquidBarGeometry
import com.example.ui.components.LiquidGlassPreviewBar
import com.example.ui.theme.DeepCanvas
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.IgAmber
import com.example.ui.theme.IgCyan
import com.example.ui.theme.IgMagenta
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftSilver
import com.example.ui.theme.SubtleDivider
import com.example.ui.theme.SurfaceContainer
import com.example.viewmodel.CustomizerUiState
import com.example.viewmodel.LiquidGlassViewModel
import com.example.viewmodel.StudioSection
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun LiquidGlassApp(
    viewModel: LiquidGlassViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val igNotInstalledMsg = stringResource(R.string.msg_instagram_not_installed)
    val overlayRequiredMsg = stringResource(R.string.msg_overlay_permission_required)

    // Auto-refresh Overlay & Accessibility permissions whenever returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Service notification is optional; start overlay regardless of notification grant
        viewModel.setMasterOverlayEnabled(true)
    }

    fun requestEnableMasterOverlay(targetEnabled: Boolean) {
        if (!targetEnabled) {
            viewModel.setMasterOverlayEnabled(false)
            return
        }
        if (!OverlayPermissionHelper.canDrawOverlays(context)) {
            scope.launch { snackbarHostState.showSnackbar(overlayRequiredMsg) }
            context.startActivity(OverlayPermissionHelper.createOverlayPermissionIntent(context))
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.setMasterOverlayEnabled(true)
        }
    }

    Scaffold(
        containerColor = ObsidianBlack,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .statusBarsPadding(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 104.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "header") {
                    CustomizerHeader(uiState = uiState)
                }

                item(key = "live_preview_stage") {
                    LiveAgslPreviewStage(
                        config = uiState.config,
                        selectedTab = uiState.previewTab,
                        backdropIndex = uiState.previewBackdropIndex,
                        onSelectTab = viewModel::selectPreviewTab,
                        onCycleBackdrop = viewModel::cyclePreviewBackdrop
                    )
                }

                item(key = "section_tabs") {
                    SectionSegmentBar(
                        activeSection = uiState.activeSection,
                        onSelectSection = viewModel::selectSection
                    )
                }

                when (uiState.activeSection) {
                    StudioSection.Control -> {
                        item(key = "master_control_card") {
                            MasterControlCard(
                                uiState = uiState,
                                onToggleMaster = ::requestEnableMasterOverlay,
                                onToggleTestEverywhere = { enabled ->
                                    if (!viewModel.setTestOverlayEverywhere(enabled)) {
                                        scope.launch { snackbarHostState.showSnackbar(overlayRequiredMsg) }
                                        context.startActivity(
                                            OverlayPermissionHelper.createOverlayPermissionIntent(context)
                                        )
                                    }
                                },
                                onOpenInstagram = {
                                    if (uiState.hasOverlayPermission && !uiState.config.isMasterEnabled) {
                                        viewModel.setMasterOverlayEnabled(true)
                                    }
                                    val launched = OverlayPermissionHelper.launchInstagram(context)
                                    if (!launched) {
                                        scope.launch { snackbarHostState.showSnackbar(igNotInstalledMsg) }
                                    }
                                }
                            )
                        }

                        item(key = "permissions_card") {
                            PermissionsChecklistCard(
                                uiState = uiState,
                                onRequestOverlayPermission = {
                                    context.startActivity(
                                        OverlayPermissionHelper.createOverlayPermissionIntent(context)
                                    )
                                },
                                onRequestAccessibilityPermission = {
                                    context.startActivity(
                                        OverlayPermissionHelper.createAccessibilitySettingsIntent()
                                    )
                                }
                            )
                        }

                        item(key = "interaction_mode_card") {
                            InteractionModeCard(
                                selectedMode = uiState.config.interactionMode,
                                onSelectMode = viewModel::selectInteractionMode
                            )
                        }
                    }

                    StudioSection.Shader -> {
                        item(key = "shader_studio_card") {
                            ShaderPresetsAndSlidersCard(
                                config = uiState.config,
                                onSelectPreset = viewModel::selectPreset,
                                onCrossBlurChange = viewModel::updateCrossWindowBlur,
                                onRefractionChange = viewModel::updateRefraction,
                                onChromaticChange = viewModel::updateChromaticAberration,
                                onSpecularChange = viewModel::updateSpecularIntensity,
                                onTintChange = viewModel::updateTintAlpha
                            )
                        }
                    }

                    StudioSection.Calibrate -> {
                        item(key = "calibration_card") {
                            CalibrationStudioCard(
                                config = uiState.config,
                                onAutoAnchorChange = viewModel::updateAutoAnchor,
                                onFineOffsetYChange = viewModel::updateFineOffsetYDp,
                                onEdgeBleedChange = viewModel::updateEdgeBleedDp,
                                onBottomOffsetChange = viewModel::updateBottomOffsetDp,
                                onBarHeightChange = viewModel::updateBarHeightDp,
                                onHorizontalMarginChange = viewModel::updateHorizontalMarginDp,
                                onCornerRadiusChange = viewModel::updateCornerRadiusPercent,
                                onResetDefaults = viewModel::resetDefaults
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomizerHeader(uiState: CustomizerUiState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.header_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = PureWhite
            )
            Text(
                text = stringResource(R.string.header_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MutedSlate
            )
        }

        val isActive = uiState.isServiceRunning || uiState.config.isMasterEnabled
        val statusColor = when {
            uiState.config.testOverlayEverywhere && uiState.isServiceRunning -> IgCyan
            isActive -> Color(0xFF2CE67A)
            else -> MutedSlate
        }
        val statusText = when {
            uiState.config.testOverlayEverywhere && uiState.isServiceRunning ->
                stringResource(R.string.status_active_test)
            isActive -> stringResource(R.string.status_active_ig)
            else -> stringResource(R.string.status_inactive)
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(SurfaceContainer)
                .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = PureWhite
            )
        }
    }
}

@Composable
private fun LiveAgslPreviewStage(
    config: LiquidGlassConfig,
    selectedTab: NavTab,
    backdropIndex: Int,
    onSelectTab: (NavTab) -> Unit,
    onCycleBackdrop: () -> Unit
) {
    val backdrops = remember {
        listOf(
            R.drawable.img_feed_studio_talk_1796385960241,
            R.drawable.img_feed_neon_street_1796385959794,
            R.drawable.img_feed_volcanic_sunset_1796385963000,
            R.drawable.img_feed_artisan_cafe_1796385960992
        )
    }

    var viewportTopLeft by remember { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(Size.Zero) }
    var barGeometry by remember { mutableStateOf(LiquidBarGeometry()) }

    val runtimeShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LiquidGlassShader.createRuntimeShader()
        } else {
            null
        }
    }

    var shaderTime by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(runtimeShader != null) {
        if (runtimeShader != null) {
            val start = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                shaderTime = ((now - start) / 1_000_000_000f) % 628.3185f
            }
        }
    }

    val stageShape = RoundedCornerShape(26.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(214.dp)
            .clip(stageShape)
            .border(1.dp, SubtleDivider, stageShape)
    ) {
        // Real AGSL refracted backdrop stage
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInRoot()
                    viewportTopLeft = b.topLeft
                    viewportSize = b.size
                }
                .graphicsLayer {
                    renderEffect = if (
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        runtimeShader != null &&
                        barGeometry.barRect.width > 2f &&
                        viewportSize.width > 2f
                    ) {
                        LiquidGlassShader.updateAndBuildRenderEffect(
                            shader = runtimeShader,
                            viewportWidth = viewportSize.width,
                            viewportHeight = viewportSize.height,
                            barRect = barGeometry.barRect,
                            barCornerRadiusPx = barGeometry.barCornerRadiusPx,
                            pillRect = barGeometry.pillRect,
                            pillCornerRadiusPx = barGeometry.pillCornerRadiusPx,
                            config = config,
                            dropletBoost = barGeometry.dropletBoost,
                            timeSeconds = shaderTime
                        )
                    } else {
                        null
                    }
                }
        ) {
            Image(
                painter = painterResource(backdrops[backdropIndex % backdrops.size]),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent, Color.Black.copy(alpha = 0.25f))
                        )
                    )
            )
        }

        // Top preview caption + switch sample photo button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.preview_caption),
                style = MaterialTheme.typography.labelSmall,
                color = PureWhite.copy(alpha = 0.92f)
            )
            IconButton(
                onClick = onCycleBackdrop,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .testTag("cycle_preview_backdrop_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = "Ganti latar pratinjau",
                    tint = PureWhite,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Live interactive Liquid Glass bar aligned with bottom offset preview
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = (config.bottomOffsetDp * 0.45f).coerceIn(8f, 26f).dp)
        ) {
            LiquidGlassPreviewBar(
                selectedTab = selectedTab,
                glassConfig = config,
                viewportTopLeftInRoot = viewportTopLeft,
                onSelectTab = onSelectTab,
                onGeometryChanged = { barGeometry = it }
            )
        }
    }
}

@Composable
private fun SectionSegmentBar(
    activeSection: StudioSection,
    onSelectSection: (StudioSection) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ElevatedSurface)
            .border(1.dp, SubtleDivider, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val items = listOf(
            Triple(StudioSection.Control, R.string.tab_control, Icons.Rounded.PowerSettingsNew),
            Triple(StudioSection.Shader, R.string.tab_shader, Icons.Rounded.AutoAwesome),
            Triple(StudioSection.Calibrate, R.string.tab_calibrate, Icons.Rounded.Tune)
        )
        items.forEach { (section, labelRes, icon) ->
            val selected = activeSection == section
            Row(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("studio_tab_${section.id}")
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (selected) {
                            Brush.horizontalGradient(listOf(IgCyan, IgMagenta))
                        } else {
                            Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                    )
                    .clickable { onSelectSection(section) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) ObsidianBlack else SoftSilver,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (selected) ObsidianBlack else SoftSilver
                )
            }
        }
    }
}

@Composable
private fun MasterControlCard(
    uiState: CustomizerUiState,
    onToggleMaster: (Boolean) -> Unit,
    onToggleTestEverywhere: (Boolean) -> Unit,
    onOpenInstagram: () -> Unit
) {
    val cardShape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ElevatedSurface)
            .border(1.dp, SubtleDivider, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { onToggleMaster(!uiState.config.isMasterEnabled) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (uiState.config.isMasterEnabled) Color(0xFF232836) else IgCyan,
                    contentColor = if (uiState.config.isMasterEnabled) PureWhite else ObsidianBlack
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("toggle_master_overlay_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (uiState.config.isMasterEnabled) {
                        stringResource(R.string.action_disable_overlay)
                    } else {
                        stringResource(R.string.action_enable_overlay)
                    },
                    style = MaterialTheme.typography.titleSmall
                )
            }

            Button(
                onClick = onOpenInstagram,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = IgMagenta,
                    contentColor = PureWhite
                ),
                modifier = Modifier
                    .height(50.dp)
                    .testTag("launch_instagram_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_open_instagram),
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }

        // Real-time Test Overlay Everywhere toggle so user can test & calibrate immediately
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(DeepCanvas)
                .border(
                    1.dp,
                    if (uiState.config.testOverlayEverywhere) IgCyan.copy(alpha = 0.5f) else SubtleDivider,
                    RoundedCornerShape(16.dp)
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Visibility,
                contentDescription = null,
                tint = if (uiState.config.testOverlayEverywhere) IgCyan else MutedSlate,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.action_test_overlay),
                    style = MaterialTheme.typography.titleSmall,
                    color = PureWhite
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.action_test_overlay_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = uiState.config.testOverlayEverywhere,
                onCheckedChange = onToggleTestEverywhere,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianBlack,
                    checkedTrackColor = IgCyan
                ),
                modifier = Modifier.testTag("switch_test_everywhere")
            )
        }
    }
}

@Composable
private fun PermissionsChecklistCard(
    uiState: CustomizerUiState,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibilityPermission: () -> Unit
) {
    val cardShape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ElevatedSurface)
            .border(1.dp, SubtleDivider, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.section_permissions),
            style = MaterialTheme.typography.titleMedium,
            color = PureWhite
        )

        PermissionRow(
            icon = Icons.Rounded.Layers,
            title = stringResource(R.string.perm_overlay_title),
            description = stringResource(R.string.perm_overlay_desc),
            granted = uiState.hasOverlayPermission,
            testTagName = "grant_overlay_permission_row",
            onClick = onRequestOverlayPermission
        )

        PermissionRow(
            icon = Icons.Rounded.AccessibilityNew,
            title = stringResource(R.string.perm_accessibility_title),
            description = stringResource(R.string.perm_accessibility_desc),
            granted = uiState.hasAccessibilityPermission,
            testTagName = "grant_accessibility_permission_row",
            onClick = onRequestAccessibilityPermission
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DeepCanvas)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (uiState.isInstagramInstalled) Color(0xFF2CE67A) else IgAmber,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.perm_ig_installed_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = PureWhite
                )
                Text(
                    text = if (uiState.isInstagramInstalled) {
                        stringResource(R.string.perm_ig_installed_yes)
                    } else {
                        stringResource(R.string.perm_ig_installed_no)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    testTagName: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTagName)
            .clip(RoundedCornerShape(14.dp))
            .background(DeepCanvas)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) Color(0xFF2CE67A) else IgCyan,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = PureWhite
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MutedSlate
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (granted) Color(0x282CE67A) else IgCyan)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (granted) {
                    stringResource(R.string.badge_granted)
                } else {
                    stringResource(R.string.badge_grant_action)
                },
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (granted) Color(0xFF2CE67A) else ObsidianBlack
            )
        }
    }
}

@Composable
private fun InteractionModeCard(
    selectedMode: OverlayInteractionMode,
    onSelectMode: (OverlayInteractionMode) -> Unit
) {
    val cardShape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ElevatedSurface)
            .border(1.dp, SubtleDivider, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.section_interaction_mode),
            style = MaterialTheme.typography.titleMedium,
            color = PureWhite
        )

        ModeChoiceTile(
            title = stringResource(R.string.mode_passthrough_title),
            description = stringResource(R.string.mode_passthrough_desc),
            selected = selectedMode == OverlayInteractionMode.PassthroughGlass,
            testTagName = "mode_passthrough_option",
            onClick = { onSelectMode(OverlayInteractionMode.PassthroughGlass) }
        )
        ModeChoiceTile(
            title = stringResource(R.string.mode_interactive_title),
            description = stringResource(R.string.mode_interactive_desc),
            selected = selectedMode == OverlayInteractionMode.InteractiveBar,
            testTagName = "mode_interactive_option",
            onClick = { onSelectMode(OverlayInteractionMode.InteractiveBar) }
        )
    }
}

@Composable
private fun ModeChoiceTile(
    title: String,
    description: String,
    selected: Boolean,
    testTagName: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTagName)
            .clip(RoundedCornerShape(14.dp))
            .background(DeepCanvas)
            .border(
                width = 1.2.dp,
                color = if (selected) IgCyan else SubtleDivider,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.TouchApp,
            contentDescription = null,
            tint = if (selected) IgCyan else MutedSlate,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = PureWhite
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MutedSlate
            )
        }
    }
}

@Composable
private fun ShaderPresetsAndSlidersCard(
    config: LiquidGlassConfig,
    onSelectPreset: (GlassPreset) -> Unit,
    onCrossBlurChange: (Int) -> Unit,
    onRefractionChange: (Float) -> Unit,
    onChromaticChange: (Float) -> Unit,
    onSpecularChange: (Float) -> Unit,
    onTintChange: (Float) -> Unit
) {
    val cardShape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ElevatedSurface)
            .border(1.dp, SubtleDivider, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.section_shader_presets),
            style = MaterialTheme.typography.titleMedium,
            color = PureWhite
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassPreset.entries.forEach { preset ->
                val active = config.presetId == preset.id
                Box(
                    modifier = Modifier
                        .testTag("preset_chip_${preset.id}")
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (active) {
                                Brush.horizontalGradient(listOf(IgCyan, IgMagenta))
                            } else {
                                Brush.horizontalGradient(listOf(SurfaceContainer, SurfaceContainer))
                            }
                        )
                        .clickable { onSelectPreset(preset) }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (active) ObsidianBlack else PureWhite
                    )
                }
            }
        }

        StudioSliderRow(
            label = stringResource(R.string.param_cross_blur),
            valueText = "${config.crossWindowBlurPx} px",
            value = config.crossWindowBlurPx.toFloat(),
            valueRange = 0f..110f,
            accent = IgCyan,
            testTagName = "slider_cross_blur",
            onValueChange = { onCrossBlurChange(it.roundToInt()) }
        )
        StudioSliderRow(
            label = stringResource(R.string.param_refraction),
            valueText = "${(config.refraction * 100f).roundToInt()}%",
            value = config.refraction,
            valueRange = 0f..1f,
            accent = Color(0xFF7B9CFF),
            testTagName = "slider_refraction",
            onValueChange = onRefractionChange
        )
        StudioSliderRow(
            label = stringResource(R.string.param_chromatic),
            valueText = "${(config.chromaticAberration * 100f).roundToInt()}%",
            value = config.chromaticAberration,
            valueRange = 0f..1f,
            accent = IgMagenta,
            testTagName = "slider_chromatic",
            onValueChange = onChromaticChange
        )
        StudioSliderRow(
            label = stringResource(R.string.param_specular),
            valueText = "${(config.specularIntensity * 100f).roundToInt()}%",
            value = config.specularIntensity,
            valueRange = 0f..1f,
            accent = PureWhite,
            testTagName = "slider_specular",
            onValueChange = onSpecularChange
        )
        StudioSliderRow(
            label = stringResource(R.string.param_tint),
            valueText = "${(config.tintAlpha * 100f).roundToInt()}%",
            value = config.tintAlpha,
            valueRange = 0f..0.95f,
            accent = SoftSilver,
            testTagName = "slider_tint",
            onValueChange = onTintChange
        )
    }
}

@Composable
private fun CalibrationStudioCard(
    config: LiquidGlassConfig,
    onAutoAnchorChange: (Boolean) -> Unit,
    onFineOffsetYChange: (Float) -> Unit,
    onEdgeBleedChange: (Float) -> Unit,
    onBottomOffsetChange: (Float) -> Unit,
    onBarHeightChange: (Float) -> Unit,
    onHorizontalMarginChange: (Float) -> Unit,
    onCornerRadiusChange: (Int) -> Unit,
    onResetDefaults: () -> Unit
) {
    val cardShape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ElevatedSurface)
            .border(1.dp, SubtleDivider, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.section_calibration),
            style = MaterialTheme.typography.titleMedium,
            color = PureWhite
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DeepCanvas)
                .border(
                    1.dp,
                    if (config.autoAnchorToInstagram) IgCyan.copy(alpha = 0.55f) else SubtleDivider,
                    RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.calib_auto_anchor_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = PureWhite
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.calib_auto_anchor_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = config.autoAnchorToInstagram,
                onCheckedChange = onAutoAnchorChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianBlack,
                    checkedTrackColor = IgCyan
                ),
                modifier = Modifier.testTag("switch_auto_anchor")
            )
        }

        StudioSliderRow(
            label = stringResource(R.string.calib_fine_offset_y),
            valueText = "${config.fineOffsetYDp.roundToInt()} dp",
            value = config.fineOffsetYDp,
            valueRange = -24f..24f,
            accent = IgCyan,
            testTagName = "slider_fine_offset_y",
            onValueChange = onFineOffsetYChange
        )
        StudioSliderRow(
            label = stringResource(R.string.calib_edge_bleed),
            valueText = "+${config.edgeBleedDp.roundToInt()} dp",
            value = config.edgeBleedDp,
            valueRange = 0f..10f,
            accent = IgMagenta,
            testTagName = "slider_edge_bleed",
            onValueChange = onEdgeBleedChange
        )
        StudioSliderRow(
            label = stringResource(R.string.calib_corner_radius),
            valueText = "${config.cornerRadiusPercent}%",
            value = config.cornerRadiusPercent.toFloat(),
            valueRange = 20f..50f,
            accent = PureWhite,
            testTagName = "slider_corner_radius",
            onValueChange = { onCornerRadiusChange(it.roundToInt()) }
        )

        if (!config.autoAnchorToInstagram) {
            StudioSliderRow(
                label = stringResource(R.string.calib_bottom_offset),
                valueText = "${config.bottomOffsetDp.roundToInt()} dp",
                value = config.bottomOffsetDp,
                valueRange = 0f..64f,
                accent = IgCyan,
                testTagName = "slider_bottom_offset",
                onValueChange = onBottomOffsetChange
            )
            StudioSliderRow(
                label = stringResource(R.string.calib_bar_height),
                valueText = "${config.barHeightDp.roundToInt()} dp",
                value = config.barHeightDp,
                valueRange = 50f..78f,
                accent = IgMagenta,
                testTagName = "slider_bar_height",
                onValueChange = onBarHeightChange
            )
            StudioSliderRow(
                label = stringResource(R.string.calib_horizontal_margin),
                valueText = "${config.horizontalMarginDp.roundToInt()} dp",
                value = config.horizontalMarginDp,
                valueRange = 8f..36f,
                accent = IgAmber,
                testTagName = "slider_horizontal_margin",
                onValueChange = onHorizontalMarginChange
            )
        }

        OutlinedButton(
            onClick = onResetDefaults,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("reset_defaults_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = SoftSilver,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.action_reset_defaults),
                style = MaterialTheme.typography.titleSmall,
                color = SoftSilver
            )
        }
    }
}

@Composable
private fun StudioSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    testTagName: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = SoftSilver
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = PureWhite,
                activeTrackColor = accent,
                inactiveTrackColor = SurfaceContainer
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .testTag(testTagName)
        )
    }
}
