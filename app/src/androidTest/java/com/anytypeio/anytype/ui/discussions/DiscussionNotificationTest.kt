package com.anytypeio.anytype.ui.discussions

import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.view.WindowCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.lifecycle.ViewModelStore
import androidx.navigation.testing.TestNavHostController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anytypeio.anytype.R
import com.anytypeio.anytype.core_models.ObjectWrapper
import com.anytypeio.anytype.core_models.Relations
import com.anytypeio.anytype.device.ChatNotificationTarget
import com.anytypeio.anytype.device.takeChatNotificationTarget
import com.anytypeio.anytype.device.toIntent
import com.anytypeio.anytype.feature_discussions.presentation.DiscussionHeader
import com.anytypeio.anytype.feature_discussions.presentation.DiscussionInputMode
import com.anytypeio.anytype.feature_discussions.presentation.DiscussionView
import com.anytypeio.anytype.feature_discussions.ui.DiscussionScreen
import com.anytypeio.anytype.features.sets.dv.awaitDataviewImeWindow
import com.anytypeio.anytype.navigation.navigateToPageDiscussion
import com.anytypeio.anytype.ui.settings.typography
import com.anytypeio.anytype.ui.vault.VaultFragment
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import com.anytypeio.anytype.localization.R as LocalizationR

@RunWith(AndroidJUnit4::class)
class DiscussionNotificationTest {
    @Test
    fun coldNavigationUsesTaskDiscussionAndWarmRetargetKeepsTheTaskBelow() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            val nav = TestNavHostController(context).apply {
                setViewModelStore(ViewModelStore())
                setGraph(R.navigation.graph)
                navigate(R.id.actionOpenVaultFromSplash, VaultFragment.args(deeplink = null))
            }
            val task = ObjectWrapper.Basic(mapOf(Relations.ID to "task", Relations.NAME to TASK_TITLE))
            val cold = targetFor("original-comment").toIntent(context).takeChatNotificationTarget()!!
            nav.navigateToPageDiscussion(cold.space, cold.chat, task, cold.message)
            assertEquals(R.id.discussionScreen, nav.currentDestination?.id)
            assertEquals(R.id.pageScreen, nav.previousBackStackEntry?.destination?.id)

            val warmIntent = targetFor(TARGET_REPLY_ID).toIntent(context)
            val warm = warmIntent.takeChatNotificationTarget()!!
            nav.navigateToPageDiscussion(warm.space, warm.chat, task, warm.message, replaceCurrentDiscussion = true)
            assertEquals(R.id.discussionScreen, nav.currentDestination?.id)
            assertEquals(R.id.pageScreen, nav.previousBackStackEntry?.destination?.id)
            val arguments = requireNotNull(nav.currentBackStackEntry?.arguments)
            assertEquals(TARGET_REPLY_ID, arguments.getString("arg.discussion.start-at-message"))
            assertEquals(TASK_TITLE, arguments.getString("arg.discussion.parent-title"))
            assertNull(warmIntent.takeChatNotificationTarget())
        }
    }

    @Test
    fun notificationTargetOpensOffScreenNestedReplyWithNativeDiscussionControls() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = targetFor(TARGET_REPLY_ID).toIntent(context)
        val target = requireNotNull(intent.takeChatNotificationTarget())
        withScreenshotAccessibility {
            val scenario = launchFragmentInContainer<DiscussionNotificationTestFragment>(
                fragmentArgs = Bundle().apply { putString("message", target.message) },
                themeResId = R.style.AppTheme
            )
            try {
                awaitText(TARGET_REPLY_TEXT)
                awaitText(TASK_TITLE)
                awaitText("Back")
                awaitText("71 комментарий")
                awaitText("Оставить комментарий…")
            } finally {
                scenario.close()
            }
        }
    }

    @Test
    fun lastTaskCommentStaysAboveComposerWithKeyboardOpen() = withScreenshotAccessibility {
        val scenario = launchFragmentInContainer<DiscussionNotificationTestFragment>(
            fragmentArgs = Bundle().apply { putBoolean(QUOTE_FIXTURE, true) },
            themeResId = R.style.AppTheme
        )
        try {
            val originalHeight = Rect().also(awaitText(LAST_COMMENT)::getBoundsInScreen).height()
            val editor = awaitScreenshotNode("task comment editor", 8_000) { it.isEditable }
            val editorBounds = Rect().also(editor::getBoundsInScreen)
            tapScreenshotPoint(editorBounds.exactCenterX(), editorBounds.exactCenterY(), "Task comment editor")
            awaitDataviewImeWindow(visible = true)

            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val draft = "Reply draft"
            instrumentation.sendStringSync(draft)
            val focusedEditor = awaitScreenshotNode("focused reply draft", 8_000) {
                it.isEditable && it.isFocused && it.text?.toString() == draft
            }
            focusedEditor.getBoundsInScreen(editorBounds)
            val keyboardTop = instrumentation.uiAutomation.windows
                .filter { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
                .minOf { window -> Rect().also(window::getBoundsInScreen).top }
            assertTrue("The editor overlaps the keyboard", editorBounds.bottom <= keyboardTop)

            val commentWithKeyboard = Rect().also(awaitText(LAST_COMMENT)::getBoundsInScreen)
            val quoteWithKeyboard = Rect().also(awaitText("Reply to Reply author")::getBoundsInScreen)
            assertEquals("The last comment is clipped while typing", originalHeight, commentWithKeyboard.height())
            assertTrue("The last comment overlaps the reply banner", commentWithKeyboard.bottom <= quoteWithKeyboard.top)
            assertTrue("The quote overlaps the editor", quoteWithKeyboard.bottom <= editorBounds.top)

            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            awaitDataviewImeWindow(visible = false)
            val commentWithoutKeyboard = Rect().also(awaitText(LAST_COMMENT)::getBoundsInScreen)
            val quoteWithoutKeyboard = Rect().also(awaitText("Reply to Reply author")::getBoundsInScreen)
            assertEquals(
                "The last comment should stay anchored above its composer when the keyboard closes",
                quoteWithKeyboard.top - commentWithKeyboard.bottom,
                quoteWithoutKeyboard.top - commentWithoutKeyboard.bottom
            )
            awaitText(draft)
        } finally {
            scenario.close()
        }
    }

    @Test
    fun nativeDiscussionUsesRussianCommentCountInflection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext.russian()
        val resources = context.resources
        val expected = mapOf(
            1 to "1 комментарий",
            2 to "2 комментария",
            5 to "5 комментариев",
            11 to "11 комментариев",
            21 to "21 комментарий",
            71 to "71 комментарий"
        )
        expected.forEach { (count, label) ->
            assertEquals(label, resources.getQuantityString(LocalizationR.plurals.discussion_comments, count, count))
        }
        assertEquals("Комментариев пока нет", context.getString(LocalizationR.string.discussion_no_comments))
    }

    private fun awaitText(text: String) = awaitScreenshotNode(text, timeoutMillis = 8_000) {
        it.text?.contains(text) == true ||
            it.hintText?.contains(text) == true ||
            it.contentDescription?.contains(text) == true
    }

    private fun targetFor(message: String) = ChatNotificationTarget("space", "discussion", message)
}

class DiscussionNotificationTestFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val activity = requireActivity()
        val showQuote = arguments?.getBoolean(QUOTE_FIXTURE) == true
        if (showQuote) {
            WindowCompat.setDecorFitsSystemWindows(activity.window, false)
            activity.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        val rows = (1..70).map { index ->
            DiscussionView.Comment(
                id = "comment-$index",
                content = discussionContent("Task comment $index"),
                author = "Author",
                creator = "author",
                timestamp = index.toLong()
            )
        }.toMutableList<DiscussionView>().apply {
            add(
                24,
                DiscussionView.Reply(
                    id = TARGET_REPLY_ID,
                    content = discussionContent(TARGET_REPLY_TEXT),
                    author = "Reply author",
                    creator = "reply-author",
                    timestamp = 24,
                    depth = 2
                )
            )
        }
        return ComposeView(requireContext().russian()).apply {
            setContent {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides activity) {
                    MaterialTheme(typography = typography) {
                        var input by remember { mutableStateOf(TextFieldValue()) }
                        DiscussionScreen(
                            header = DiscussionHeader(title = TASK_TITLE, commentCount = rows.size),
                            comments = rows,
                            startAtMessage = arguments?.getString("message"),
                            inputText = input,
                            onInputValueChange = { value, _ -> input = value },
                            inputMode = if (showQuote) {
                                DiscussionInputMode.Reply(TARGET_REPLY_ID, TARGET_REPLY_TEXT, "Reply author")
                            } else {
                                DiscussionInputMode.Default
                            },
                            onBackClicked = {}
                        )
                    }
                }
            }
        }
    }

    private fun discussionContent(text: String) =
        DiscussionView.Content(text, listOf(DiscussionView.Content.Part(text)))
}

private fun Context.russian(): Context = createConfigurationContext(Configuration(resources.configuration).apply {
    setLocale(Locale.forLanguageTag("ru-RU"))
})

private const val TASK_TITLE = "Reception fit-out task"
private const val QUOTE_FIXTURE = "quote"
private const val LAST_COMMENT = "Task comment 70"
private const val TARGET_REPLY_ID = "nested-reply-24"
private const val TARGET_REPLY_TEXT = "Exact reply from the notification"
