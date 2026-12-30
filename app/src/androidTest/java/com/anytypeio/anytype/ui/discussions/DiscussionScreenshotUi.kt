package com.anytypeio.anytype.ui.discussions

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue

internal fun withScreenshotAccessibility(block: () -> Unit) {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val serviceInfo = automation.serviceInfo
    val originalFlags = serviceInfo.flags
    serviceInfo.flags = originalFlags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
    automation.serviceInfo = serviceInfo
    try {
        block()
    } finally {
        serviceInfo.flags = originalFlags
        automation.serviceInfo = serviceInfo
    }
}

internal fun captureDiscussionScreenshot(name: String, settle: (Instrumentation) -> Unit) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.waitForIdleSync()
    settle(instrumentation)
    val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
    try {
        File(instrumentation.targetContext.filesDir, name).outputStream().use { output ->
            assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
        }
    } finally {
        screenshot.recycle()
    }
}

internal fun clickScreenshotNode(match: AccessibilityNodeInfo, label: String) {
    var node: AccessibilityNodeInfo? = match
    while (node != null && !node.isClickable) node = node.parent
    if (node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return

    val bounds = Rect().also(match::getBoundsInScreen)
    tapScreenshotPoint(bounds.exactCenterX(), bounds.exactCenterY(), label)
}

internal fun tapScreenshotPoint(x: Float, y: Float, label: String) {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val downTime = SystemClock.uptimeMillis()
    for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
        val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
        try {
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            assertTrue("Cannot tap \"$label\"", automation.injectInputEvent(event, true))
        } finally {
            event.recycle()
        }
    }
}

internal fun awaitScreenshotNode(
    description: String,
    timeoutMillis: Long,
    topmost: Boolean = false,
    matches: (AccessibilityNodeInfo) -> Boolean
): AccessibilityNodeInfo {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val deadline = SystemClock.uptimeMillis() + timeoutMillis
    var visible: List<AccessibilityNodeInfo>
    do {
        val cacheCleared = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            automation.clearCache()
        val nodes = mutableListOf<AccessibilityNodeInfo>()
        // Walk virtual descendants directly. Platform text search can skip Compose nodes.
        fun collect(node: AccessibilityNodeInfo?) {
            if (node == null || (!cacheCleared && !node.refresh())) return
            if (node.isVisibleToUser) nodes.add(node)
            repeat(node.childCount) { collect(node.getChild(it)) }
        }
        fun find(): AccessibilityNodeInfo? {
            val candidates = nodes.asSequence()
                .filter(matches)
                .map { it to Rect().also(it::getBoundsInScreen) }
                .filterNot { (_, bounds) -> bounds.isEmpty }
            return (if (topmost) candidates.minByOrNull { it.second.top } else candidates.firstOrNull())?.first
        }
        automation.windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .forEach { collect(it.root) }
        find()?.let { return it }
        nodes.clear()
        collect(automation.rootInActiveWindow)
        find()?.let { return it }
        visible = nodes
        SystemClock.sleep(80)
    } while (SystemClock.uptimeMillis() < deadline)
    val labels = visible.mapNotNull { it.text ?: it.contentDescription }
    error("No visible accessibility node for $description. Visible labels: $labels")
}
