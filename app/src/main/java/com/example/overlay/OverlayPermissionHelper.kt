package com.example.overlay

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

object OverlayPermissionHelper {

    fun canDrawOverlays(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun createOverlayPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        if (OverlayStateHub.isAccessibilityConnected.value) return true
        val expected = ComponentName(context, InstagramDetectorAccessibilityService::class.java)
            .flattenToString()
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':').any { entry ->
            entry.equals(expected, ignoreCase = true) ||
                entry.endsWith("/${InstagramDetectorAccessibilityService::class.java.name}")
        }
    }

    fun createAccessibilitySettingsIntent(): Intent {
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun isInstagramInstalled(context: Context): Boolean {
        return runCatching {
            context.packageManager.getLaunchIntentForPackage(OverlayStateHub.INSTAGRAM_PACKAGE) != null
        }.getOrDefault(false)
    }

    fun launchInstagram(context: Context): Boolean {
        val launchIntent = context.packageManager
            .getLaunchIntentForPackage(OverlayStateHub.INSTAGRAM_PACKAGE)
            ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun startOverlayService(context: Context) {
        if (!canDrawOverlays(context)) return
        val intent = Intent(context, LiquidGlassOverlayService::class.java).apply {
            action = LiquidGlassOverlayService.ACTION_START
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(context, intent)
        } else {
            context.startService(intent)
        }
    }

    fun stopOverlayService(context: Context) {
        val intent = Intent(context, LiquidGlassOverlayService::class.java).apply {
            action = LiquidGlassOverlayService.ACTION_STOP
        }
        context.stopService(intent)
    }
}
