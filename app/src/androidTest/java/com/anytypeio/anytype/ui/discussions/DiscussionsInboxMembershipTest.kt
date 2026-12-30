package com.anytypeio.anytype.ui.discussions

import android.content.res.Configuration
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.os.bundleOf
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anytypeio.anytype.R
import com.anytypeio.anytype.domain.multiplayer.GetCurrentParticipantId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DiscussionsInboxMembershipTest {
    @Test
    fun assignmentChangesInboxRowsAndBadgeOnTheOpenFeed() = withScreenshotAccessibility {
        val scenario = launchFragmentInContainer<DiscussionsScreenshotFragment>(
            fragmentArgs = bundleOf(MEMBERSHIP_FIXTURE to true),
            themeResId = R.style.AppTheme
        )
        try {
            await("Входящие (4)")
            await("Ещё 1 сообщение")
            clickScreenshotNode(await("Ещё 1 сообщение"), "Expand task")
            await("Завтра утром буду на объекте.")
            clickScreenshotNode(await("Свернуть"), "Collapse task")
            await("Ещё 1 сообщение")

            scenario.onFragment { fragment ->
                fragment.assignTaskTo(listOf("another-account", GetCurrentParticipantId.participantId(
                    DiscussionsFixture.space, DiscussionsFixture.account
                )))
            }
            await("Входящие (5)")
            await(ASSIGNED_COMMENT)
            await("Ещё 2 сообщения")

            scenario.onFragment { it.assignTaskTo(listOf("another-account")) }
            await("Входящие (4)")
            await(DiscussionsFixture.taskUpdate)
            await("Ещё 1 сообщение")

            clickScreenshotNode(await("Отправленные"), "Open Sent")
            await("2 сообщ.")
            await("Передвинуть подвесы ближе к центру стойки.")
            val root = InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow
            assertFalse("Single-message groups have no disclosure button", hasDisclosure(root))
        } finally {
            scenario.close()
        }
    }

    @Test
    fun russianDisclosureUsesMessagePluralForms() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val config = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("ru-RU"))
        }
        val resources = context.createConfigurationContext(config).resources
        assertEquals("Ещё 1 сообщение", resources.getQuantityString(R.plurals.discussions_feed_more, 1, 1))
        assertEquals("Ещё 2 сообщения", resources.getQuantityString(R.plurals.discussions_feed_more, 2, 2))
        assertEquals("Ещё 5 сообщений", resources.getQuantityString(R.plurals.discussions_feed_more, 5, 5))
    }

    private fun hasDisclosure(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        if (node.isVisibleToUser && node.text?.startsWith("Ещё ") == true) return true
        return (0 until node.childCount).any { hasDisclosure(node.getChild(it)) }
    }

    private fun await(text: String) = awaitScreenshotNode(text, 8_000, topmost = true) {
        it.text?.contains(text) == true || it.contentDescription?.contains(text) == true
    }
}
