package com.splitswipe.app.splitscreen

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import com.splitswipe.app.service.SplitScreenShortcutService
import com.splitswipe.app.shizuku.ShizukuShell
import com.splitswipe.app.util.HapticFeedback

object SplitScreenController {
    private const val GESTURE_TARGETS = "accessibility_gesture_targets"
    private const val ENABLED_SERVICES = "enabled_accessibility_services"
    private const val WM_SHELL = "dumpsys activity service SystemUIService WMShell"

    private val systemTargetKeys =
        listOf(
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "accessibility_button_targets",
            GESTURE_TARGETS,
            "accessibility_shortcut_target_service",
            "accessibility_qs_targets",
        )

    // The accessibility split-screen global action is rejected on modern Android, so this drives WMShell directly.
    private const val TOGGLE_SCRIPT =
        "t=\$(dumpsys activity activities | grep -m1 topResumedActivity | sed -E 's/.* t([0-9]+)\\}.*/\\1/'); " +
            "[ -n \"\$t\" ] || exit 0; " +
            "if $WM_SHELL | grep -q 'isSplitVisible=true'; " +
            "then $WM_SHELL splitscreen exitSplitScreen \$t; " +
            "else $WM_SHELL splitscreen moveToSideStage \$t 0; fi >/dev/null 2>&1"

    fun toggle(context: Context): Boolean {
        HapticFeedback.performSplitToggle(context)
        return ShizukuShell.runCommand(TOGGLE_SCRIPT)
    }

    fun isGestureEnabled(context: Context): Boolean? {
        val raw =
            if (ShizukuShell.hasPermission()) {
                readSecureViaShell(GESTURE_TARGETS)
            } else {
                runCatching { Settings.Secure.getString(context.contentResolver, GESTURE_TARGETS) }.getOrNull()
            }
        val component = gestureComponent(context)
        val targets = raw?.split(':').orEmpty()
        return component.flattenToString() in targets || component.flattenToShortString() in targets
    }

    // The two-finger swipe from the bottom is the system accessibility gesture; binding our shortcut service to it is all that is needed.
    fun setGestureEnabled(
        context: Context,
        enabled: Boolean,
    ): Boolean {
        if (!ShizukuShell.hasPermission()) return false

        val component = gestureComponent(context)
        if (enabled && setServiceComponentVisible(context, component, true)) {
            SystemClock.sleep(500)
        }

        val flat = component.flattenToString()
        val services = readSecureViaShell(ENABLED_SERVICES).withComponent(flat, enabled)
        val targets = readSecureViaShell(GESTURE_TARGETS).withComponent(flat, enabled)
        val commands =
            buildList {
                add("settings put secure $ENABLED_SERVICES '$services'")
                add("settings put secure $GESTURE_TARGETS '$targets'")
                if (enabled) add("settings put secure accessibility_enabled 1")
            }

        val ok = ShizukuShell.runCommand(commands.joinToString("; "))
        if (!enabled) {
            syncServiceVisibility(context, component)
        }
        return ok
    }

    private fun gestureComponent(context: Context): ComponentName =
        ComponentName(context, SplitScreenShortcutService::class.java)

    private fun readSecureViaShell(key: String): String? =
        ShizukuShell
            .runCommandWithOutput("settings get secure $key")
            ?.takeIf { it != "null" }

    private fun String?.withComponent(
        component: String,
        include: Boolean,
    ): String {
        val others = orEmpty().split(':').filter { it.isNotBlank() && it != component }
        return (if (include) others + component else others).joinToString(":")
    }

    private fun syncServiceVisibility(
        context: Context,
        component: ComponentName,
    ) {
        val used =
            systemTargetKeys.flatMapTo(HashSet()) { key ->
                runCatching { Settings.Secure.getString(context.contentResolver, key) }
                    .getOrNull()
                    ?.split(':')
                    .orEmpty()
            }
        val stillReferenced = component.flattenToString() in used || component.flattenToShortString() in used
        setServiceComponentVisible(context, component, stillReferenced)
    }

    private fun setServiceComponentVisible(
        context: Context,
        component: ComponentName,
        visible: Boolean,
    ): Boolean {
        val state =
            if (visible) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
        return runCatching {
            val changed = context.packageManager.getComponentEnabledSetting(component) != state
            if (changed) {
                context.packageManager.setComponentEnabledSetting(
                    component,
                    state,
                    PackageManager.DONT_KILL_APP,
                )
            }
            changed
        }.getOrDefault(false)
    }
}
