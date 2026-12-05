package com.example.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.example.shader.NavTab

/**
 * Lightweight AccessibilityService dedicated strictly to:
 * 1. Detecting when the official Instagram app (com.instagram.android) enters or leaves foreground.
 * 2. Reading the exact screen pixel bounds of Instagram's bottom navigation bar (and auto-hiding
 *    whenever Instagram itself hides its bottom bar on Stories, DMs, Comments, Camera, or Keyboard).
 * 3. Dispatching tab clicks cleanly to Instagram's real bottom navigation tabs.
 */
class InstagramDetectorAccessibilityService : AccessibilityService() {

    private val ignoredSystemPackages = setOf(
        "com.android.systemui",
        "android",
        "com.google.android.inputmethod.latin",
        "com.samsung.android.honeyboard",
        "com.swiftkey.swiftkeyconfigurator"
    )

    private var lastScanUptimeMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        OverlayStateHub.setAccessibilityConnected(true)
        OverlayStateHub.onDispatchInstagramTab = { tab, tapX, tapY ->
            dispatchTabToInstagram(tab, tapX, tapY)
        }
        scanActiveInstagramWindow(force = true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val type = event.eventType
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            return
        }

        val pkg = event.packageName?.toString()
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !pkg.isNullOrBlank()) {
            if (pkg == packageName) return
            if (pkg in ignoredSystemPackages) {
                // Re-check IME visibility when system/keyboard window changes
                if (OverlayStateHub.isInstagramForeground.value) {
                    scanActiveInstagramWindow(force = true)
                }
                return
            }

            val isInstagram = pkg == OverlayStateHub.INSTAGRAM_PACKAGE
            OverlayStateHub.setInstagramForeground(isInstagram)

            if (isInstagram && OverlayStateHub.config.value.isMasterEnabled &&
                !OverlayStateHub.isServiceRunning.value &&
                OverlayPermissionHelper.canDrawOverlays(this)
            ) {
                OverlayPermissionHelper.startOverlayService(this)
            }
            if (isInstagram) {
                scanActiveInstagramWindow(force = true)
            }
            return
        }

        // Throttled live scan on Instagram UI updates (Stories, Comments, DM, Tab switches)
        if (OverlayStateHub.isInstagramForeground.value &&
            (pkg == null || pkg == OverlayStateHub.INSTAGRAM_PACKAGE)
        ) {
            scanActiveInstagramWindow(force = false)
        }
    }

    override fun onInterrupt() {
        // No continuous feedback stream to interrupt
    }

    override fun onDestroy() {
        OverlayStateHub.onDispatchInstagramTab = null
        OverlayStateHub.setAccessibilityConnected(false)
        OverlayStateHub.setInstagramForeground(false)
        super.onDestroy()
    }

    private fun scanActiveInstagramWindow(force: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastScanUptimeMs < 110L) return
        lastScanUptimeMs = now

        if (isSoftKeyboardOpen()) {
            OverlayStateHub.setDetectedBar(null)
            return
        }

        val root = findInstagramRootNode()
        if (root == null) {
            if (force) {
                val activePkg = rootInActiveWindow?.packageName?.toString()
                if (activePkg != null && activePkg != OverlayStateHub.INSTAGRAM_PACKAGE &&
                    activePkg != packageName && activePkg !in ignoredSystemPackages
                ) {
                    OverlayStateHub.setInstagramForeground(false)
                }
            }
            return
        }

        OverlayStateHub.setInstagramForeground(true)
        val detected = detectInstagramBottomBar(root)
        OverlayStateHub.setDetectedBar(detected)
    }

    private fun isSoftKeyboardOpen(): Boolean {
        return runCatching {
            windows?.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } == true
        }.getOrDefault(false)
    }

    private fun findInstagramRootNode(): AccessibilityNodeInfo? {
        val activeRoot = rootInActiveWindow
        if (activeRoot != null && activeRoot.packageName?.toString() == OverlayStateHub.INSTAGRAM_PACKAGE) {
            return activeRoot
        }
        return runCatching {
            windows?.firstOrNull { win ->
                win.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                    win.root?.packageName?.toString() == OverlayStateHub.INSTAGRAM_PACKAGE
            }?.root
        }.getOrNull()
    }

    private fun detectInstagramBottomBar(root: AccessibilityNodeInfo): DetectedInstagramBar? {
        val (screenW, screenH) = getScreenDimensions()
        val density = resources.displayMetrics.density
        val minBarH = (38f * density).toInt()
        val maxBarH = (106f * density).toInt()
        val minBarW = (screenW * 0.68f).toInt()
        val bottomZoneTop = (screenH * 0.74f).toInt()

        val tabCenters = mutableMapOf<NavTab, PointF>()
        var selectedTab: NavTab? = null
        val matchedTabNodes = mutableListOf<AccessibilityNodeInfo>()

        // Tier 1: Look up Instagram's known tab view IDs
        val idMapping = listOf(
            NavTab.Home to listOf("feed_tab", "home_tab"),
            NavTab.Reels to listOf("clips_tab", "reels_tab"),
            NavTab.Messages to listOf("direct_tab", "share_tab", "messages_tab", "creation_tab"),
            NavTab.Search to listOf("search_tab", "explore_tab"),
            NavTab.Profile to listOf("profile_tab")
        )
        for ((tab, ids) in idMapping) {
            for (idName in ids) {
                val nodes = root.findAccessibilityNodeInfosByViewId(
                    "${OverlayStateHub.INSTAGRAM_PACKAGE}:id/$idName"
                )
                val visibleNode = nodes?.firstOrNull { node ->
                    if (!node.isVisibleToUser) return@firstOrNull false
                    val r = Rect()
                    node.getBoundsInScreen(r)
                    r.width() > 20 && r.height() > 20 && r.top >= bottomZoneTop && r.bottom <= screenH + 20
                }
                if (visibleNode != null) {
                    val r = Rect()
                    visibleNode.getBoundsInScreen(r)
                    tabCenters[tab] = PointF(r.exactCenterX(), r.exactCenterY())
                    if (visibleNode.isSelected) selectedTab = tab
                    matchedTabNodes.add(visibleNode)
                    break
                }
            }
        }

        // Tier 1b: Check Instagram's official tab_bar container directly
        val tabBarNodes = root.findAccessibilityNodeInfosByViewId(
            "${OverlayStateHub.INSTAGRAM_PACKAGE}:id/tab_bar"
        )
        val directContainer = tabBarNodes?.firstOrNull { node ->
            if (!node.isVisibleToUser) return@firstOrNull false
            val r = Rect()
            node.getBoundsInScreen(r)
            r.width() >= minBarW && r.height() in minBarH..maxBarH && r.top >= bottomZoneTop
        }
        if (directContainer != null) {
            val r = Rect()
            directContainer.getBoundsInScreen(r)
            return DetectedInstagramBar(r, tabCenters, selectedTab)
        }

        // If Tier 1 found >= 3 bottom tabs, compute their exact container/union bounds
        if (matchedTabNodes.size >= 3) {
            val union = computeBestContainerBounds(matchedTabNodes, minBarW, minBarH, maxBarH, screenW, screenH)
            if (union != null) {
                return DetectedInstagramBar(union, tabCenters, selectedTab)
            }
        }

        // Tier 2: Semantic label scan (Indonesian + English) inside bottom 26% of screen
        val semanticMatches = mutableListOf<AccessibilityNodeInfo>()
        collectSemanticBottomTabs(
            node = root,
            bottomZoneTop = bottomZoneTop,
            screenH = screenH,
            tabCenters = tabCenters,
            matched = semanticMatches,
            onSelectedTab = { if (selectedTab == null) selectedTab = it }
        )
        if (semanticMatches.size >= 3) {
            val union = computeBestContainerBounds(semanticMatches, minBarW, minBarH, maxBarH, screenW, screenH)
            if (union != null) {
                return DetectedInstagramBar(union, tabCenters, selectedTab)
            }
        }

        // Tier 3: Geometric bottom pill/bar row heuristic (4-6 clickable sibling tabs, no EditText)
        val geometricRect = findGeometricBottomBar(
            node = root,
            bottomZoneTop = (screenH * 0.80f).toInt(),
            screenW = screenW,
            screenH = screenH,
            minBarW = minBarW,
            minBarH = minBarH,
            maxBarH = maxBarH
        )
        return geometricRect?.let { DetectedInstagramBar(it, tabCenters, selectedTab) }
    }

    private fun computeBestContainerBounds(
        tabNodes: List<AccessibilityNodeInfo>,
        minBarW: Int,
        minBarH: Int,
        maxBarH: Int,
        screenW: Int,
        screenH: Int
    ): Rect? {
        // Prefer the immediate parent pill container if it cleanly frames all tabs
        val parent = tabNodes.firstOrNull()?.parent
        if (parent != null) {
            val pRect = Rect()
            parent.getBoundsInScreen(pRect)
            if (pRect.width() >= minBarW && pRect.height() in minBarH..maxBarH &&
                pRect.left >= 0 && pRect.right <= screenW && pRect.bottom <= screenH + 16
            ) {
                return pRect
            }
        }
        val union = Rect()
        tabNodes.forEach { node ->
            val r = Rect()
            node.getBoundsInScreen(r)
            if (r.width() > 0 && r.height() > 0) union.union(r)
        }
        if (union.width() >= (screenW * 0.55f).toInt() && union.height() in minBarH..maxBarH) {
            return union
        }
        return null
    }

    private fun collectSemanticBottomTabs(
        node: AccessibilityNodeInfo,
        bottomZoneTop: Int,
        screenH: Int,
        tabCenters: MutableMap<NavTab, PointF>,
        matched: MutableList<AccessibilityNodeInfo>,
        onSelectedTab: (NavTab) -> Unit
    ) {
        if (!node.isVisibleToUser) return
        val r = Rect()
        node.getBoundsInScreen(r)
        if (r.bottom < bottomZoneTop || r.top > screenH) return

        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        val matchedTab = when {
            desc == "home" || desc == "beranda" || desc.startsWith("home ") || desc.startsWith("beranda ") -> NavTab.Home
            desc == "reels" || desc == "reel" || desc.startsWith("reels ") -> NavTab.Reels
            desc == "direct" || desc == "messages" || desc == "pesan" || desc == "share" || desc == "kirim" ||
                desc.startsWith("pesan") || desc.startsWith("message") || desc.startsWith("direct") -> NavTab.Messages
            desc == "search" || desc == "explore" || desc == "cari" || desc == "jelajahi" ||
                desc.startsWith("search") || desc.startsWith("cari") -> NavTab.Search
            desc == "profile" || desc == "profil" || desc.startsWith("profile") || desc.startsWith("profil") -> NavTab.Profile
            else -> null
        }

        if (matchedTab != null && r.height() in 24..(screenH / 7) && r.width() in 24..(screenH / 3)) {
            if (!tabCenters.containsKey(matchedTab)) {
                tabCenters[matchedTab] = PointF(r.exactCenterX(), r.exactCenterY())
                matched.add(node)
                if (node.isSelected) onSelectedTab(matchedTab)
            }
            return
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectSemanticBottomTabs(child, bottomZoneTop, screenH, tabCenters, matched, onSelectedTab)
        }
    }

    private fun findGeometricBottomBar(
        node: AccessibilityNodeInfo,
        bottomZoneTop: Int,
        screenW: Int,
        screenH: Int,
        minBarW: Int,
        minBarH: Int,
        maxBarH: Int
    ): Rect? {
        if (!node.isVisibleToUser) return null
        val r = Rect()
        node.getBoundsInScreen(r)
        if (r.bottom < bottomZoneTop) return null

        if (r.width() >= minBarW && r.height() in minBarH..maxBarH &&
            r.top >= bottomZoneTop && r.bottom <= screenH + 16 &&
            node.childCount in 4..6 && !containsEditableInput(node)
        ) {
            var clickableTabs = 0
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                val cr = Rect()
                child.getBoundsInScreen(cr)
                if (child.isVisibleToUser && cr.width() > 24 && cr.height() > 24) {
                    clickableTabs++
                }
            }
            if (clickableTabs in 4..6) {
                return r
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findGeometricBottomBar(
                child, bottomZoneTop, screenW, screenH, minBarW, minBarH, maxBarH
            )
            if (found != null) return found
        }
        return null
    }

    private fun containsEditableInput(node: AccessibilityNodeInfo): Boolean {
        if (node.isEditable) return true
        val cls = node.className?.toString().orEmpty()
        if (cls.contains("EditText", ignoreCase = true)) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (containsEditableInput(child)) return true
        }
        return false
    }

    private fun dispatchTabToInstagram(tab: NavTab, fallbackX: Float, fallbackY: Float): Boolean {
        val root = findInstagramRootNode()
        if (root != null) {
            if (clickMatchingInstagramTabNode(root, tab)) return true
        }
        val detectedCenter = OverlayStateHub.detectedBar.value?.tabCenters?.get(tab)
        val tapX = detectedCenter?.x ?: fallbackX
        val tapY = detectedCenter?.y ?: fallbackY
        if (tapX > 1f && tapY > 1f) {
            return performTapGesture(tapX, tapY)
        }
        return false
    }

    private fun clickMatchingInstagramTabNode(root: AccessibilityNodeInfo, tab: NavTab): Boolean {
        val idHints = when (tab) {
            NavTab.Home -> listOf("feed_tab", "home_tab")
            NavTab.Reels -> listOf("clips_tab", "reels_tab")
            NavTab.Messages -> listOf("direct_tab", "share_tab", "messages_tab", "creation_tab")
            NavTab.Search -> listOf("search_tab", "explore_tab")
            NavTab.Profile -> listOf("profile_tab")
        }

        for (idSuffix in idHints) {
            val nodes = root.findAccessibilityNodeInfosByViewId(
                "${OverlayStateHub.INSTAGRAM_PACKAGE}:id/$idSuffix"
            )
            val clickable = nodes?.firstOrNull { it.isClickable || it.parent?.isClickable == true }
            if (clickable != null) {
                val target = if (clickable.isClickable) clickable else clickable.parent
                if (target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) {
                    return true
                }
            }
        }

        val labelHints = when (tab) {
            NavTab.Home -> listOf("home", "beranda")
            NavTab.Reels -> listOf("reels", "reel")
            NavTab.Messages -> listOf("direct", "message", "pesan", "kirim", "share")
            NavTab.Search -> listOf("search", "explore", "cari", "jelajahi")
            NavTab.Profile -> listOf("profile", "profil")
        }

        return traverseAndClickTab(root, labelHints)
    }

    private fun traverseAndClickTab(
        node: AccessibilityNodeInfo,
        labelHints: List<String>
    ): Boolean {
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        val text = node.text?.toString()?.lowercase().orEmpty()
        val matches = labelHints.any { hint ->
            desc == hint || desc.startsWith("$hint ") || text == hint
        }
        if (matches) {
            var target: AccessibilityNodeInfo? = node
            while (target != null && !target.isClickable) {
                target = target.parent
            }
            if (target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) {
                return true
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (traverseAndClickTab(child, labelHints)) {
                return true
            }
        }
        return false
    }

    private fun performTapGesture(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 45L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun getScreenDimensions(): Pair<Int, Int> {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            @Suppress("DEPRECATION")
            val dm = DisplayMetrics().also { wm.defaultDisplay.getMetrics(it) }
            dm.widthPixels to dm.heightPixels
        }
    }
}
