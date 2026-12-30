package com.anytypeio.anytype.ui.discussions

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ComposeView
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
import com.anytypeio.anytype.feature_discussions.presentation.DiscussionView
import com.anytypeio.anytype.feature_discussions.ui.DiscussionScreen
import com.anytypeio.anytype.navigation.navigateToPageDiscussion
import com.anytypeio.anytype.ui.settings.typography
import com.anytypeio.anytype.ui.vault.VaultFragment
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
                        DiscussionScreen(
                            header = DiscussionHeader(title = TASK_TITLE, commentCount = rows.size),
                            comments = rows,
                            startAtMessage = arguments?.getString("message"),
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
private const val TARGET_REPLY_ID = "nested-reply-24"
private const val TARGET_REPLY_TEXT = "Exact reply from the notification"
