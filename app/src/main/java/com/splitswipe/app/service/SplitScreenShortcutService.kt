package com.splitswipe.app.service

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.splitswipe.app.splitscreen.SplitScreenController

class SplitScreenShortcutService : AccessibilityService() {
    private var buttonController: AccessibilityButtonController? = null
    private var buttonCallback: AccessibilityButtonController.AccessibilityButtonCallback? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        val controller = accessibilityButtonController
        val callback =
            object : AccessibilityButtonController.AccessibilityButtonCallback() {
                override fun onClicked(controller: AccessibilityButtonController) {
                    Thread { SplitScreenController.toggle(applicationContext) }.start()
                }
            }
        buttonController = controller
        buttonCallback = callback
        controller.registerAccessibilityButtonCallback(callback)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        buttonCallback?.let { callback ->
            buttonController?.unregisterAccessibilityButtonCallback(callback)
        }
        buttonCallback = null
        buttonController = null
        super.onDestroy()
    }
}
