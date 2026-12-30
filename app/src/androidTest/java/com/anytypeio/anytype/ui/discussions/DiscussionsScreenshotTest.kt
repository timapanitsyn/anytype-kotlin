package com.anytypeio.anytype.ui.discussions

import android.app.Instrumentation
import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.testing.FragmentScenario
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.espresso.action.GeneralSwipeAction
import androidx.test.espresso.action.Press
import androidx.test.espresso.action.Swipe
import androidx.test.platform.app.InstrumentationRegistry
import com.anytypeio.anytype.R
import com.anytypeio.anytype.core_models.Command
import com.anytypeio.anytype.core_models.DVFilter
import com.anytypeio.anytype.core_models.DVSort
import com.anytypeio.anytype.core_models.Event
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_models.ObjectWrapper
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
import com.anytypeio.anytype.domain.library.StoreSearchParams
import com.anytypeio.anytype.domain.library.StorelessSubscriptionContainer
import com.anytypeio.anytype.domain.multiplayer.ParticipantSubscriptionContainer
import com.anytypeio.anytype.domain.multiplayer.UserPermissionProvider
import com.anytypeio.anytype.features.sets.dv.awaitDataviewImeWindow
import com.anytypeio.anytype.features.sets.dv.performDataviewNativeAction
import com.anytypeio.anytype.feature_discussions.presentation.DiscussionHeader
import com.anytypeio.anytype.feature_discussions.ui.DiscussionScreen
import com.anytypeio.anytype.ui.settings.typography
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import com.anytypeio.anytype.core_ui.R as CoreR

@RunWith(AndroidJUnit4::class)
class DiscussionsScreenshotTest {
    @Test
    fun captureSpaceFeed() = withFixture {
        awaitText("Входящие (4)")
        awaitText("Фильтр")
        awaitText(DiscussionsFixture.taskTitle)
        capture("discussions-01-inbox.png")

        clickText("Все")
        awaitText(DiscussionsFixture.taskTitle)
        awaitText("Ещё 3 сообщения")
        capture("discussions-02-all.png")

        clickText("Ещё 3 сообщения")
        awaitText("В женской раздевалке перепроверила нишу у входа")
        capture("discussions-06-expanded.png")

        clickText("Отправленные")
        awaitText("Передвинуть подвесы ближе к центру стойки.")
        capture("discussions-07-sent.png")
    }

    @Test
    fun historyInsertedAboveKeepsTopUntilTheReaderScrolls() = withFixture(progressiveHistory = true) { scenario ->
        val initialHeader = touchBounds(SITE_TITLE, minimumTarget = 1)
        clickText("Ещё 16 сообщений")
        awaitText("Дополнительное сообщение 2")

        scenario.onFragment { it.releaseNewerHistory() }
        val newestHeader = touchBounds(DiscussionsFixture.taskTitle, minimumTarget = 1)
        assertEquals("The newer source should replace the first source at the top", initialHeader.top, newestHeader.top)
        awaitFixture(scenario, "initial discussion history") { it.hasLoadedHistory }

        val beforeSwipe = touchBounds(SITE_TITLE, minimumTarget = 1)
        lateinit var root: View
        val viewport = Rect()
        var dragDistance = 0f
        scenario.onFragment {
            root = it.requireView()
            assertTrue(root.getGlobalVisibleRect(viewport))
            dragDistance = 72 * root.resources.displayMetrics.density
        }
        performDataviewNativeAction(root, GeneralSwipeAction(
            Swipe.SLOW,
            { floatArrayOf(viewport.exactCenterX(), viewport.exactCenterY()) },
            { floatArrayOf(viewport.exactCenterX(), viewport.exactCenterY() - dragDistance) },
            Press.FINGER
        ))
        settleScreenshotUi(InstrumentationRegistry.getInstrumentation())
        val scrolled = touchBounds(SITE_TITLE, minimumTarget = 1)
        assertTrue("The native swipe must move the feed", scrolled.top < beforeSwipe.top)

        scenario.onFragment { it.addBackgroundSource() }
        awaitFixture(scenario, "new background source") { it.hasBackgroundSource }
        settleScreenshotUi(InstrumentationRegistry.getInstrumentation())
        assertEquals("An insertion above the viewport must retain the user's offset",
            scrolled.top, touchBounds(SITE_TITLE, minimumTarget = 1).top)

        clickText("Все")
        assertEquals("A tab visited for the first time starts at the top",
            initialHeader.top, touchBounds(BACKGROUND_SOURCE_TITLE, minimumTarget = 1).top)
        clickText("Входящие (")
        awaitText("Фильтр")
        assertEquals("Returning from another tab must restore the Inbox offset",
            scrolled.top, touchBounds(SITE_TITLE, minimumTarget = 1).top)
    }

    @Test
    fun tapHeadersAtTheirEdgesInCompactLayout() = withFixture(compactHeaders = true) { scenario ->
        var density = 1f
        scenario.onFragment { density = it.resources.displayMetrics.density }
        val minimumTarget = (48 * density).roundToInt()
        val edgeInset = 2 * density
        val inbox = "Входящие (4)"
        val sent = "Отправленные"
        val all = "Все"

        // Android can omit the click action for the already selected tab. Measure it once All is selected.
        awaitText(inbox)
        val filterBounds = touchBounds("Фильтр", minimumTarget)
        touchBounds("Поиск", minimumTarget)
        val sentBounds = touchBounds(sent, minimumTarget)
        touchBounds(all, minimumTarget)
        val sourceBounds = touchBounds(COMPACT_TASK_TITLE, minimumTarget)
        assertTrue("The long object title should have room to wrap", sourceBounds.height() > minimumTarget)
        capture("discussions-08-compact-headings.png")

        tapScreenshotPoint(filterBounds.exactCenterX(), filterBounds.bottom - edgeInset, "Фильтр")
        awaitText("Все входящие")
        clickText("Непрочитанные")

        tapScreenshotPoint(sentBounds.exactCenterX(), sentBounds.bottom - edgeInset, sent)
        awaitText("Передвинуть подвесы ближе к центру стойки.")
        val allBounds = touchBounds(all, minimumTarget)
        tapScreenshotPoint(allBounds.exactCenterX(), allBounds.bottom - edgeInset, all)
        awaitText("Ещё 3 сообщения")
        val inboxBounds = touchBounds(inbox, minimumTarget)
        tapScreenshotPoint(inboxBounds.exactCenterX(), inboxBounds.bottom - edgeInset, inbox)
        awaitText("Фильтр")
        val currentSource = touchBounds(COMPACT_TASK_TITLE, minimumTarget)
        tapScreenshotPoint(currentSource.right - edgeInset, currentSource.exactCenterY(), COMPACT_TASK_TITLE)
        scenario.onFragment { assertEquals(DiscussionsFixture.taskChat, it.openedSource) }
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
        val firstLine = QUICK_REPLY_DRAFT.substringBefore('\n')
        setDraft(awaitDraft(""), firstLine)
        awaitDraft(firstLine)
        settleScreenshotUi(InstrumentationRegistry.getInstrumentation())
        val singleLineField = awaitDraft(firstLine)
        val singleLineSpan = awaitComposerSpan()

        setDraft(singleLineField, QUICK_REPLY_DRAFT)
        awaitDraft(QUICK_REPLY_DRAFT)
        capture("discussions-04-reply.png")
        awaitComposerSpan(tallerThan = singleLineSpan)

        clickText("Убрать цитату")
        awaitDraft(QUICK_REPLY_DRAFT)
        capture("discussions-09-reply-detached.png")

        clickText("Отправить")
        clickText("Отправленные")
        awaitText("Сняла обмеры у входа.")
        scenario.onFragment {
            val sent = it.sentCommands.single()
            assertEquals(DiscussionsFixture.taskChat, sent.chat)
            assertNull(sent.message.replyToMessageId)
            assertEquals(QUICK_REPLY_DRAFT, sent.message.blocks.filterIsInstance<Chat.Message.MessageBlock.Text>().single().text)
        }
        clickText("Входящие (4)")
        awaitText(DiscussionsFixture.taskUpdate)
    }

    @Test
    fun tappingQuickReplyQuoteOpensExactTarget() = withFixture { scenario ->
        awaitText(DiscussionsFixture.taskUpdate)
        clickText("Ответить")
        val label = "Открыть исходное сообщение"
        val quote = awaitScreenshotNode(label, 8_000) { node ->
            node.actionList.any { it.label?.toString() == label }
        }
        val bounds = Rect().also(quote::getBoundsInScreen)
        tapScreenshotPoint(bounds.exactCenterX(), bounds.exactCenterY(), label)
        awaitText("4 комментария")
        scenario.onFragment { assertEquals(DiscussionsFixture.taskMessages.last().id, it.startAtMessage) }
    }

    @Test
    fun backClosesQuickReplyAfterKeyboardIsHidden() = withFixture { scenario ->
        awaitText(DiscussionsFixture.taskUpdate)
        clickText("Ответить")
        awaitText("Написать ответ…")
        val draft = QUICK_REPLY_DRAFT.substringBefore('\n')
        val field = awaitDraft("")
        val bounds = Rect().also(field::getBoundsInScreen)
        tapScreenshotPoint(bounds.exactCenterX(), bounds.exactCenterY(), "Editable quick reply")
        awaitDataviewImeWindow(visible = true)
        setDraft(awaitDraft(""), draft)
        awaitDraft(draft)

        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        awaitDataviewImeWindow(visible = false)
        awaitDraft(draft)
        settleScreenshotUi(instrumentation)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        settleScreenshotUi(instrumentation)
        awaitText(DiscussionsFixture.taskUpdate)
        awaitText("Ответить")
        scenario.onFragment { assertFalse("Back must close the quick reply", it.isComposing) }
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
        compactHeaders: Boolean = false,
        progressiveHistory: Boolean = false,
        block: (FragmentScenario<DiscussionsScreenshotFragment>) -> Unit
    ) = withScreenshotAccessibility {
        val originalLocale = Locale.getDefault()
        val originalFormatLocale = Locale.getDefault(Locale.Category.FORMAT)
        val originalDisplayLocale = Locale.getDefault(Locale.Category.DISPLAY)
        Locale.setDefault(russianLocale)
        try {
            val scenario = launchFragmentInContainer<DiscussionsScreenshotFragment>(
                fragmentArgs = Bundle().apply {
                    putBoolean(START_ON_HOME, startOnHome)
                    putBoolean(COMPACT_HEADERS, compactHeaders)
                    putBoolean(PROGRESSIVE_HISTORY, progressiveHistory)
                },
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
        }
    }

    private fun capture(name: String) = captureDiscussionScreenshot(name, ::settleScreenshotUi)

    private fun settleScreenshotUi(instrumentation: Instrumentation) {
        instrumentation.waitForIdleSync()
        instrumentation.uiAutomation.waitForIdle(150, 3_000)
    }

    private fun clickText(text: String) = clickScreenshotNode(awaitText(text), text)

    private fun awaitFixture(scenario: FragmentScenario<DiscussionsScreenshotFragment>, description: String,
        ready: (DiscussionsScreenshotFragment) -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 8_000
        do {
            var observed = false
            scenario.onFragment { observed = ready(it) }
            if (observed) return
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Expected $description")
    }

    private fun awaitDraft(text: String) = awaitScreenshotNode("editable quick reply draft '$text'", 8_000) {
        it.isEditable && it.text?.toString().orEmpty() == text
    }

    private fun awaitComposerSpan(tallerThan: Int = 0): Int {
        // The send button aligns to the row's bottom. Measure from the fixed quote above it so
        // IME panning and the text field's minimum accessibility hit area do not affect the result.
        val quoteCenter = Rect().also(awaitText("Убрать цитату")::getBoundsInScreen).centerY()
        val send = awaitScreenshotNode("quick reply composer span above $tallerThan px", 8_000) { node ->
            node.contentDescription?.toString() == "Отправить" &&
                Rect().also(node::getBoundsInScreen).centerY() - quoteCenter > tallerThan
        }
        return Rect().also(send::getBoundsInScreen).centerY() - quoteCenter
    }

    private fun setDraft(field: AccessibilityNodeInfo, text: String) {
        val arguments = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        assertTrue("The editable quick reply accepts '$text'", field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments))
    }

    private fun touchBounds(label: String, minimumTarget: Int): Rect {
        val node = generateSequence(awaitText(label)) { it.parent }.firstOrNull { it.isClickable }
            ?: error("No clickable target for '$label'")
        return Rect().also {
            node.getBoundsInScreen(it)
            assertTrue("'$label' target is ${it.width()} x ${it.height()} px, expected at least $minimumTarget px",
                it.width() >= minimumTarget && it.height() >= minimumTarget)
        }
    }

    private fun awaitText(text: String) = awaitScreenshotNode(text, 8_000, topmost = true) {
        it.text?.contains(text) == true ||
            it.contentDescription?.contains(text) == true ||
            it.hintText?.contains(text) == true
    }
}

class DiscussionsScreenshotFragment : Fragment() {
    private lateinit var fixtureViewModel: SpaceDiscussionsViewModel
    internal val isComposing: Boolean get() = fixtureViewModel.state.value.replyKey != null
    internal var openedSource: Id? = null
        private set
    private var showHome by mutableStateOf(false)
    private var openTask by mutableStateOf(false)
    internal var startAtMessage by mutableStateOf<String?>(null)
        private set
    private val sourceObjects = MutableStateFlow(DiscussionsFixture.objects)
    private val postedCommands = MutableStateFlow<List<Command.ChatCommand.AddMessage>>(emptyList())
    internal val sentCommands: List<Command.ChatCommand.AddMessage> get() = postedCommands.value
    private val newerHistoryGate = CompletableDeferred<Unit>()
    internal val hasLoadedHistory: Boolean get() = !fixtureViewModel.state.value.loading
    internal val hasBackgroundSource: Boolean
        get() = fixtureViewModel.state.value.entries.any { it.source.chat == BACKGROUND_SOURCE_CHAT }

    internal fun releaseNewerHistory() { newerHistoryGate.complete(Unit) }

    internal fun addBackgroundSource() {
        sourceObjects.value = sourceObjects.value + fixtureSource(BACKGROUND_SOURCE_CHAT, BACKGROUND_SOURCE_TITLE)
    }

    internal fun assignTaskTo(ids: List<Id>) {
        sourceObjects.value = DiscussionsFixture.objects.map { obj ->
            if (obj[Relations.DISCUSSION_ID] == DiscussionsFixture.taskChat) obj + ("assignee" to ids)
            else obj
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val startOnHome = arguments?.getBoolean(START_ON_HOME) == true
        val compactHeaders = arguments?.getBoolean(COMPACT_HEADERS) == true
        val progressiveHistory = arguments?.getBoolean(PROGRESSIVE_HISTORY) == true
        val taskTitle = if (compactHeaders) COMPACT_TASK_TITLE else DiscussionsFixture.taskTitle
        if (compactHeaders) {
            sourceObjects.value = DiscussionsFixture.objects.map { obj ->
                if (obj[Relations.DISCUSSION_ID] == DiscussionsFixture.taskChat) obj + (Relations.NAME to taskTitle)
                else obj
            }
        }
        if (progressiveHistory) {
            sourceObjects.value = DiscussionsFixture.objects + EXTRA_SOURCE_CHATS.mapIndexed { index, chat ->
                fixtureSource(chat, "Старая группа ${index + 1}")
            }
        }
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
                return requireNotNull(modelClass.cast(createFixtureViewModel(
                    context, sourceObjects, postedCommands, arguments?.getBoolean(MEMBERSHIP_FIXTURE) == true,
                    newerHistoryGate.takeIf { progressiveHistory }
                )))
            }
        }
        fixtureViewModel = ViewModelProvider(this, factory)[SpaceDiscussionsViewModel::class.java]
        return ComposeView(localizedContext).apply {
            setContent {
                CompositionLocalProvider(
                    LocalActivityResultRegistryOwner provides activity,
                    LocalOnBackPressedDispatcherOwner provides activity
                ) {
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
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                Box(if (compactHeaders) Modifier.widthIn(max = 360.dp) else Modifier) {
                                    SpaceDiscussionsScreen(
                                        vm = fixtureViewModel,
                                        onBack = { if (startOnHome) showHome = true else activity.finish() },
                                        onSource = { entry -> openedSource = entry.source.chat },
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
    }
}

private val russianLocale = Locale.forLanguageTag("ru-RU")
private const val START_ON_HOME = "startOnHome"
private const val COMPACT_HEADERS = "compactHeaders"
private const val PROGRESSIVE_HISTORY = "progressiveHistory"
private const val SITE_CHAT = "site-chat"
private const val SITE_TITLE = "Выезд на объект"
private const val BACKGROUND_SOURCE_CHAT = "background-discussion-chat"
private const val BACKGROUND_SOURCE_TITLE = "Новая группа после прокрутки"
private val EXTRA_SOURCE_CHATS = List(12) { "older-discussion-chat-$it" }
private const val COMPACT_TASK_TITLE = "Уточнить обмеры раздевалок и проверить размеры ниш у входа"
private const val QUICK_REPLY_DRAFT = "Сняла обмеры у входа.\nПлан обновлю завтра."
internal const val MEMBERSHIP_FIXTURE = "membershipFixture"
internal const val ASSIGNED_COMMENT = "Прикрепила ведомость замеров"

private fun fixtureSource(chat: Id, title: String): Struct = DiscussionsFixture.objects.first() + mapOf(
    Relations.ID to "object-$chat",
    Relations.NAME to title,
    Relations.DISCUSSION_ID to chat
)

private fun createFixtureViewModel(
    context: Context,
    sourceObjects: MutableStateFlow<List<Struct>>,
    postedCommands: MutableStateFlow<List<Command.ChatCommand.AddMessage>>,
    membershipFixture: Boolean,
    newerHistoryGate: CompletableDeferred<Unit>?
): SpaceDiscussionsViewModel {
    val fixture = DiscussionsFixture
    val messages = if (membershipFixture) {
        val latest = fixture.taskMessages.last()
        val assigned = latest.copy(
            id = "assigned-comment",
            order = "assigned-comment",
            createdAt = latest.createdAt + 1,
            content = Chat.Message.Content(text = ASSIGNED_COMMENT)
        )
        val deleted = assigned.copy(id = "deleted-comment", createdAt = assigned.createdAt + 1, deleted = true)
        fixture.messages + (fixture.taskChat to (fixture.taskMessages + assigned + deleted))
    } else if (newerHistoryGate != null) {
        val siteHistory = fixture.messages.getValue(SITE_CHAT)
        val siteMention = siteHistory.last()
        val siteContent = requireNotNull(siteMention.content)
        val extraSiteHistory = List(16) { index ->
            val id = "site-fixture-$index"
            siteMention.copy(id = id, order = id, createdAt = siteMention.createdAt - index - 1,
                content = siteContent.copy(text = "Дополнительное сообщение ${index + 1}"))
        }
        val latest = fixture.taskMessages.last()
        val background = latest.copy(id = "background-fixture", order = "background-fixture", createdAt = latest.createdAt + 1)
        val olderHistory = EXTRA_SOURCE_CHATS.mapIndexed { index, chat ->
            val id = "older-message-$index"
            chat to listOf(siteMention.copy(id = id, order = id, createdAt = siteMention.createdAt - 60L - index))
        }.toMap()
        fixture.messages + olderHistory + mapOf(SITE_CHAT to siteHistory + extraSiteHistory, BACKGROUND_SOURCE_CHAT to listOf(background))
    } else fixture.messages
    val repo = object : BlockRepository by mock<BlockRepository>() {
        private val postedMessages = mutableMapOf<Id, Chat.Message>()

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
                Relations.DISCUSSION_ID -> sourceObjects.value
                Relations.LAYOUT -> fixture.chats
                else -> emptyList()
            }
        }

        override suspend fun getChatMessages(command: Command.ChatCommand.GetMessages): Command.ChatCommand.GetMessages.Response {
            if (command.chat == fixture.taskChat) newerHistoryGate?.await()
            return Command.ChatCommand.GetMessages.Response(messages.getValue(command.chat))
        }

        override suspend fun addChatMessage(command: Command.ChatCommand.AddMessage): Pair<Id, List<Event.Command.Chats>> {
            postedCommands.update { it + command }
            val id = "fixture-sent-${postedCommands.value.size}"
            postedMessages[id] = command.message.copy(id = id, order = id, creator = fixture.account,
                createdAt = fixture.taskMessages.last().createdAt + postedCommands.value.size)
            return id to emptyList()
        }

        override suspend fun getChatMessagesByIds(command: Command.ChatCommand.GetMessagesByIds): List<Chat.Message> =
            command.messages.mapNotNull(postedMessages::get)
    }
    val participants = mock<ParticipantSubscriptionContainer>()
    whenever(participants.get()).thenReturn(fixture.participants)
    whenever(participants.observe()).thenReturn(flowOf(fixture.participants))
    val chats = mock<ChatsDetailsSubscriptionContainer>()
    whenever(chats.get()).thenReturn(emptyList())
    val events = mock<ChatEventChannel>()
    messages.keys.forEach { whenever(events.observe(it)).thenReturn(emptyFlow()) }
    val permissions = mock<UserPermissionProvider>()
    whenever(permissions.observe(fixture.space)).thenReturn(flowOf(SpaceMemberPermissions.WRITER))
    val config = mock<ConfigStorage>()
    whenever(config.getAccountId()).thenReturn(fixture.account)
    val dependencies = mock<SearchV2Dependencies>()
    val sourceSubscription = mock<StorelessSubscriptionContainer>()
    whenever(sourceSubscription.subscribe(any<StoreSearchParams>())).thenAnswer {
        val params = it.getArgument<StoreSearchParams>(0)
        check(params.space == fixture.space)
        check(params.keys.containsAll(listOf("createdBy", Relations.CREATOR, "assignee")))
        sourceObjects.map { records -> records.map { record -> ObjectWrapper.Basic(record) } }
    }
    whenever(dependencies.repo()).thenReturn(repo)
    whenever(dependencies.storelessSubscriptionContainer()).thenReturn(sourceSubscription)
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
