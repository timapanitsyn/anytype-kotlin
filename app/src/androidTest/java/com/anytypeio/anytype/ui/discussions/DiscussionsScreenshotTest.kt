package com.anytypeio.anytype.ui.discussions

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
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
    fun captureSpaceFeed() = withFixture {
        awaitText("Входящие (4)")
        awaitText("Непрочитанные")
        awaitText(DiscussionsFixture.taskTitle)
        capture("discussions-01-inbox.png")

        clickText("Все")
        awaitText("8 сообщ.")
        awaitText(DiscussionsFixture.taskTitle)
        capture("discussions-02-all.png")

        clickText("Ещё 3 сообщ.")
        awaitText("В женской раздевалке перепроверила нишу у входа")
        capture("discussions-06-expanded.png")

        clickText("Отправленные")
        awaitText("2 сообщ.")
        awaitText("Передвинуть подвесы ближе к центру стойки.")
        capture("discussions-07-sent.png")
    }

    @Test
    fun captureTaskComments() = withFixture {
        clickText(DiscussionsFixture.taskUpdate)
        awaitText(DiscussionsFixture.taskTitle)
        awaitText("Завтра утром буду на объекте.")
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

    @Test
    fun captureSpaceHome() = withFixture(startOnHome = true) {
        awaitText("Фитнес-клуб")
        val discussions = Rect().also(awaitText("Обсуждения")::getBoundsInScreen)
        val bin = Rect().also(awaitText("Корзина")::getBoundsInScreen)
        assertTrue("Discussions must appear above Bin", discussions.bottom <= bin.top)
        capture("discussions-05-home.png")

        clickText("Обсуждения")
        awaitText("Входящие (4)")
    }

    private fun withFixture(
        startOnHome: Boolean = false,
        block: (FragmentScenario<DiscussionsScreenshotFragment>) -> Unit
    ) {
        val originalLocale = Locale.getDefault()
        val originalFormatLocale = Locale.getDefault(Locale.Category.FORMAT)
        val originalDisplayLocale = Locale.getDefault(Locale.Category.DISPLAY)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val serviceInfo = automation.serviceInfo
        val originalFlags = serviceInfo.flags
        serviceInfo.flags = originalFlags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        automation.serviceInfo = serviceInfo
        Locale.setDefault(russianLocale)
        try {
            val scenario = launchFragmentInContainer<DiscussionsScreenshotFragment>(
                fragmentArgs = Bundle().apply { putBoolean(START_ON_HOME, startOnHome) },
                themeResId = R.style.AppTheme
            )
            try {
                block(scenario)
            } finally {
                scenario.close()
            }
        } finally {
            Locale.setDefault(originalLocale)
            Locale.setDefault(Locale.Category.FORMAT, originalFormatLocale)
            Locale.setDefault(Locale.Category.DISPLAY, originalDisplayLocale)
            serviceInfo.flags = originalFlags
            automation.serviceInfo = serviceInfo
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
        val match = awaitText(text)
        var node: AccessibilityNodeInfo? = match
        while (node != null && !node.isClickable) node = node.parent
        if (node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return

        val bounds = Rect().also(match::getBoundsInScreen)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val downTime = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(
                downTime, SystemClock.uptimeMillis(), action,
                bounds.exactCenterX(), bounds.exactCenterY(), 0
            )
            try {
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                assertTrue("Cannot tap \"$text\"", automation.injectInputEvent(event, true))
            } finally {
                event.recycle()
            }
        }
    }

    private fun awaitText(text: String): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 8_000
        var nodes: List<AccessibilityNodeInfo>
        do {
            nodes = accessibilityNodes()
            val match = nodes.asSequence()
                .filter { it.isVisibleToUser }
                .filter {
                    it.text?.contains(text) == true ||
                        it.contentDescription?.contains(text) == true ||
                        it.hintText?.contains(text) == true
                }
                .map { it to Rect().also(it::getBoundsInScreen) }
                .filterNot { (_, bounds) -> bounds.isEmpty }
                .minByOrNull { (_, bounds) -> bounds.top }
            if (match != null) return match.first
            SystemClock.sleep(80)
        } while (SystemClock.uptimeMillis() < deadline)
        val visible = nodes.filter { it.isVisibleToUser }.mapNotNull { it.text ?: it.contentDescription }
        error("No visible node containing \"$text\". Visible labels: $visible")
    }

    private fun accessibilityNodes(): List<AccessibilityNodeInfo> = buildList {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        // The system can retain Compose nodes from the previous tab or screen.
        val cacheCleared = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            automation.clearCache()

        fun collect(node: AccessibilityNodeInfo?) {
            if (node == null || (!cacheCleared && !node.refresh())) return
            add(node)
            repeat(node.childCount) { collect(node.getChild(it)) }
        }

        val appWindows = automation.windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        // Walk virtual descendants directly. Platform text search can skip Compose nodes.
        appWindows.forEach { collect(it.root) }
        if (isEmpty()) collect(automation.rootInActiveWindow)
    }
}

class DiscussionsScreenshotFragment : Fragment() {
    private var showHome by mutableStateOf(false)
    private var openTask by mutableStateOf(false)
    private var startAtMessage by mutableStateOf<String?>(null)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val startOnHome = arguments?.getBoolean(START_ON_HOME) == true
        showHome = startOnHome
        val configuration = Configuration(resources.configuration).apply { setLocale(russianLocale) }
        val localizedContext = requireContext().createConfigurationContext(configuration)
        // Launching the host activity can reset Java's formatting locale from the device configuration.
        Locale.setDefault(Locale.Category.FORMAT, russianLocale)
        val activity = requireActivity()
        val window = activity.window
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
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides activity) {
                    MaterialTheme(typography = typography) {
                        if (showHome) {
                            DiscussionsSpaceHomePreview(
                                onDiscussionsClicked = { showHome = false }
                            )
                        } else if (openTask) {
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
                                onBack = { if (startOnHome) showHome = true else activity.finish() },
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
}

private val russianLocale = Locale.forLanguageTag("ru-RU")
private const val START_ON_HOME = "startOnHome"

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
