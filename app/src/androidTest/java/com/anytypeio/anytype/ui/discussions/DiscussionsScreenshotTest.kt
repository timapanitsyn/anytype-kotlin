package com.anytypeio.anytype.ui.discussions

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.testing.FragmentScenario
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anytypeio.anytype.R
import com.anytypeio.anytype.core_models.Command
import com.anytypeio.anytype.core_models.DVFilter
import com.anytypeio.anytype.core_models.DVSort
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_models.Relations
import com.anytypeio.anytype.core_models.Struct
import com.anytypeio.anytype.core_models.UrlBuilder
import com.anytypeio.anytype.core_models.chats.Chat
import com.anytypeio.anytype.core_models.multiplayer.SpaceMemberPermissions
import com.anytypeio.anytype.core_models.primitives.SpaceId
import com.anytypeio.anytype.di.feature.search.SearchV2Dependencies
import com.anytypeio.anytype.domain.base.AppCoroutineDispatchers
import com.anytypeio.anytype.domain.block.repo.BlockRepository
import com.anytypeio.anytype.domain.chats.ChatEventChannel
import com.anytypeio.anytype.domain.chats.ChatsDetailsSubscriptionContainer
import com.anytypeio.anytype.domain.config.ConfigStorage
import com.anytypeio.anytype.domain.multiplayer.ParticipantSubscriptionContainer
import com.anytypeio.anytype.domain.multiplayer.UserPermissionProvider
import com.anytypeio.anytype.feature_discussions.presentation.DiscussionHeader
import com.anytypeio.anytype.feature_discussions.ui.DiscussionScreen
import com.anytypeio.anytype.ui.settings.typography
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import com.anytypeio.anytype.core_ui.R as CoreR

@RunWith(AndroidJUnit4::class)
class DiscussionsScreenshotTest {
    @Test
    fun captureSpaceFeedAndTaskComments() = withFixture {
        awaitText("Входящие (4)")
        awaitText("Непрочитанные")
        awaitText(DiscussionsFixture.taskTitle)
        capture("discussions-01-inbox.png")

        clickText("Все")
        awaitText("8 сообщ.")
        awaitText(DiscussionsFixture.taskTitle)
        capture("discussions-02-all.png")

        clickText(DiscussionsFixture.taskUpdate)
        awaitText(DiscussionsFixture.taskTitle)
        awaitText(DiscussionsFixture.threadReply)
        SystemClock.sleep(550) // Let the production target highlight settle.
        capture("discussions-03-task-comments.png")
    }

    @Test
    fun captureQuickReply() = withFixture { scenario ->
        awaitText(DiscussionsFixture.taskUpdate)
        clickText("Ответить")
        awaitText("Написать ответ…")
        capture("discussions-04-reply.png")

        clickText("Закрыть")
        awaitText("Ответить")
        scenario.onFragment { fragment ->
            WindowCompat.getInsetsController(fragment.requireActivity().window, fragment.requireView())
                .hide(WindowInsetsCompat.Type.ime())
        }
        val deadline = SystemClock.uptimeMillis() + 5_000
        var keyboardHidden = false
        while (!keyboardHidden && SystemClock.uptimeMillis() < deadline) {
            scenario.onFragment { fragment ->
                keyboardHidden = ViewCompat.getRootWindowInsets(fragment.requireView())
                    ?.isVisible(WindowInsetsCompat.Type.ime()) == false
            }
            if (!keyboardHidden) SystemClock.sleep(80)
        }
        assertTrue("The keyboard must be hidden after cancelling a reply", keyboardHidden)
    }

    private fun withFixture(block: (FragmentScenario<DiscussionsScreenshotFragment>) -> Unit) {
        val originalLocale = Locale.getDefault()
        Locale.setDefault(russianLocale)
        try {
            val scenario = launchFragmentInContainer<DiscussionsScreenshotFragment>(
                themeResId = R.style.AppTheme
            )
            try {
                block(scenario)
            } finally {
                scenario.close()
            }
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    private fun capture(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        instrumentation.uiAutomation.waitForIdle(150, 3_000)
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(instrumentation.targetContext.filesDir, name).outputStream().use { output ->
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
        } finally {
            screenshot.recycle()
        }
    }

    private fun clickText(text: String) {
        var node: AccessibilityNodeInfo? = awaitText(text)
        while (node != null && !node.isClickable) node = node.parent
        assertTrue("Cannot click \"$text\"", node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
    }

    private fun awaitText(text: String): AccessibilityNodeInfo {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val deadline = SystemClock.uptimeMillis() + 8_000
        while (SystemClock.uptimeMillis() < deadline) {
            val node = automation.rootInActiveWindow?.findAccessibilityNodeInfosByText(text)
                ?.filter {
                    it.isVisibleToUser && (
                        it.text?.toString()?.contains(text) == true ||
                            it.contentDescription?.toString() == text
                        )
                }
                ?.minByOrNull { Rect().also(it::getBoundsInScreen).top }
            if (node != null) return node
            SystemClock.sleep(80)
        }
        error("No visible node with text \"$text\"")
    }
}

class DiscussionsScreenshotFragment : Fragment() {
    private var openTask by mutableStateOf(false)
    private var startAtMessage by mutableStateOf<String?>(null)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val configuration = Configuration(resources.configuration).apply { setLocale(russianLocale) }
        val localizedContext = requireContext().createConfigurationContext(configuration)
        val window = requireActivity().window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val surface = ContextCompat.getColor(localizedContext, CoreR.color.background_primary)
        val useDarkSystemIcons = ColorUtils.calculateLuminance(surface) > 0.5
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = useDarkSystemIcons
            isAppearanceLightNavigationBars = useDarkSystemIcons
        }
        val context = requireContext()
        val factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return requireNotNull(modelClass.cast(createFixtureViewModel(context)))
            }
        }
        val viewModel = ViewModelProvider(this, factory)[SpaceDiscussionsViewModel::class.java]
        return ComposeView(localizedContext).apply {
            setContent {
                MaterialTheme(typography = typography) {
                    if (openTask) {
                        DiscussionScreen(
                            header = DiscussionHeader(
                                title = DiscussionsFixture.taskTitle,
                                commentCount = DiscussionsFixture.taskMessages.size
                            ),
                            comments = DiscussionsFixture.taskComments,
                            startAtMessage = startAtMessage,
                            onBackClicked = { openTask = false }
                        )
                    } else {
                        SpaceDiscussionsScreen(
                            vm = viewModel,
                            onBack = { requireActivity().finish() },
                            onSource = {},
                            onMessage = { entry ->
                                if (entry.source.chat == DiscussionsFixture.taskChat) {
                                    startAtMessage = entry.message.id
                                    openTask = true
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

private val russianLocale = Locale.forLanguageTag("ru-RU")

private fun createFixtureViewModel(context: Context): SpaceDiscussionsViewModel {
    val fixture = DiscussionsFixture
    val repo = object : BlockRepository by mock<BlockRepository>() {
        override suspend fun searchObjects(
            space: SpaceId,
            sorts: List<DVSort>,
            filters: List<DVFilter>,
            fulltext: String,
            offset: Int,
            limit: Int,
            keys: List<Id>
        ): List<Struct> {
            check(space == fixture.space)
            return when (filters.single().relation) {
                Relations.DISCUSSION_ID -> fixture.objects
                Relations.LAYOUT -> fixture.chats
                else -> emptyList()
            }
        }

        override suspend fun getChatMessages(command: Command.ChatCommand.GetMessages) =
            Command.ChatCommand.GetMessages.Response(fixture.messages.getValue(command.chat))
    }
    val participants = mock<ParticipantSubscriptionContainer>()
    whenever(participants.get()).thenReturn(fixture.participants)
    whenever(participants.observe()).thenReturn(flowOf(fixture.participants))
    val chats = mock<ChatsDetailsSubscriptionContainer>()
    whenever(chats.get()).thenReturn(emptyList())
    val events = mock<ChatEventChannel>()
    fixture.messages.keys.forEach { whenever(events.observe(it)).thenReturn(emptyFlow()) }
    val permissions = mock<UserPermissionProvider>()
    whenever(permissions.observe(fixture.space)).thenReturn(flowOf(SpaceMemberPermissions.WRITER))
    val config = mock<ConfigStorage>()
    whenever(config.getAccountId()).thenReturn(fixture.account)
    val dependencies = mock<SearchV2Dependencies>()
    whenever(dependencies.repo()).thenReturn(repo)
    whenever(dependencies.configStorage()).thenReturn(config)
    whenever(dependencies.dispatchers()).thenReturn(
        AppCoroutineDispatchers(Dispatchers.IO, Dispatchers.Default, Dispatchers.Main)
    )
    val urlBuilder = mock<UrlBuilder>()
    whenever(dependencies.urlBuilder()).thenReturn(urlBuilder)
    whenever(dependencies.participants()).thenReturn(participants)
    whenever(dependencies.chatsDetails()).thenReturn(chats)
    whenever(dependencies.chatEventChannel()).thenReturn(events)
    whenever(dependencies.userPermissionProvider()).thenReturn(permissions)
    return SpaceDiscussionsViewModel(context, fixture.space, dependencies)
}
