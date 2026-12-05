package com.example.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.shader.NavTab

/**
 * Lightweight AccessibilityService dedicated strictly to:
 * 1. Detecting when the official Instagram app (com.instagram.android) enters or leaves foreground
 *    so the Liquid Glass overlay appears automatically over Instagram and hides everywhere else.
 * 2. Dispatching tab clicks to Instagram's real bottom navigation bar when Interactive Bar mode is used.
 */
class InstagramDetectorAccessibilityService : AccessibilityService() {

    private val ignoredSystemPackages = setOf(
        "com.android.systemui",
        "android",
        "com.google.android.inputmethod.latin",
        "com.samsung.android.honeyboard",
        "com.swiftkey.swiftkeyconfigurator"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        OverlayStateHub.setAccessibilityConnected(true)
        OverlayStateHub.onDispatchInstagramTab = { tab, tapX, tapY ->
            dispatchTabToInstagram(tab, tapX, tapY)
        }

        // Check active window immediately in case Instagram is already open
        val activePkg = rootInActiveWindow?.packageName?.toString()
        if (activePkg == OverlayStateHub.INSTAGRAM_PACKAGE) {
            OverlayStateHub.setInstagramForeground(true)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return
        }
        val pkg = event.packageName?.toString() ?: return

        // Ignore our own overlay window & soft keyboards/system volume panels so overlay never flickers
        if (pkg == packageName || pkg in ignoredSystemPackages) {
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

    private fun dispatchTabToInstagram(tab: NavTab, fallbackX: Float, fallbackY: Float): Boolean {
        val root = rootInActiveWindow
        if (root != null && root.packageName?.toString() == OverlayStateHub.INSTAGRAM_PACKAGE) {
            val clicked = clickMatchingInstagramTabNode(root, tab)
            if (clicked) return true
        }
        if (fallbackX > 1f && fallbackY > 1f) {
            return performTapGesture(fallbackX, fallbackY)
        }
        return false
    }

    private fun clickMatchingInstagramTabNode(root: AccessibilityNodeInfo, tab: NavTab): Boolean {
        val idHints = when (tab) {
            NavTab.Home -> listOf("feed_tab", "home_tab")
            NavTab.Reels -> listOf("clips_tab", "reels_tab")
            NavTab.Messages -> listOf("direct_tab", "share_tab", "messages_tab")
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
}
