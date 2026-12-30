package com.anytypeio.anytype.features.discussions

import android.accessibilityservice.AccessibilityServiceInfo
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
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.testing.FragmentScenario
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anytypeio.anytype.R
import com.anytypeio.anytype.core_models.Block
import com.anytypeio.anytype.core_ui.R as CoreR
import com.anytypeio.anytype.core_ui.views.BodyCalloutMedium
import com.anytypeio.anytype.core_ui.views.BodyCalloutRegular
import com.anytypeio.anytype.core_ui.views.BodyRegular
import com.anytypeio.anytype.core_ui.views.Caption1Medium
import com.anytypeio.anytype.core_ui.views.Caption1Regular
import com.anytypeio.anytype.core_ui.views.Caption2Semibold
import com.anytypeio.anytype.core_ui.views.HeadlineSubheading
import com.anytypeio.anytype.core_ui.views.HeadlineTitle
import com.anytypeio.anytype.core_ui.widgets.toolbar.ObjectTopToolbar
import com.anytypeio.anytype.feature_discussions.R as DiscussionR
import com.anytypeio.anytype.ui.discussions.DiscussionsFixture
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Design fixture for an inline section in the Android task editor. */
@RunWith(AndroidJUnit4::class)
class InlineTaskCommentsDemoTest {
    @Test
    fun captureInlineTaskComments() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val serviceInfo = automation.serviceInfo
        val originalFlags = serviceInfo.flags
        serviceInfo.flags = originalFlags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        automation.serviceInfo = serviceInfo
        val scenario = launchFragmentInContainer<InlineTaskCommentsDemoFragment>(
            themeResId = R.style.AppTheme
        )
        try {
            awaitLabel(TASK)
            awaitLabel(DiscussionsFixture.taskUpdate)
            awaitNode("inline comment composer") { it.isEditable }
            capture("inline-task-comments.png")

            click("Читать дальше")
            awaitLabel("Свернуть")
            capture("inline-task-comments-expanded.png")

            click("Ответить: " + anna.name)
            awaitLabel("Ответ на комментарий")
            awaitKeyboard(scenario)
            val editor = awaitNode("focused comment composer") { it.isEditable && it.isFocused }
            val draft = "Сверю замеры с планом после выезда."
            val text = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, draft)
            }
            assertTrue(
                "Cannot enter the local reply draft",
                editor.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, text)
            )
            awaitLabel(draft)
            awaitReplyLayout(scenario)
            capture("inline-task-reply.png")
        } finally {
            scenario.close()
            serviceInfo.flags = originalFlags
            automation.serviceInfo = serviceInfo
        }
    }

    private fun click(label: String) {
        val match = awaitLabel(label)
        var target: AccessibilityNodeInfo? = match
        while (target != null && !target.isClickable) target = target.parent
        if (target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return

        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val bounds = Rect().also(match::getBoundsInScreen)
        val downTime = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(
                downTime, SystemClock.uptimeMillis(), action, bounds.exactCenterX(), bounds.exactCenterY(), 0
            )
            try {
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                assertTrue("Cannot tap $label", automation.injectInputEvent(event, true))
            } finally {
                event.recycle()
            }
        }
    }

    private fun awaitLabel(label: String) = awaitNode(label) {
        it.text?.toString() == label || it.contentDescription?.toString() == label
    }

    private fun awaitNode(
        description: String,
        matches: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo {
        fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null) return null
            if (node.isVisibleToUser && matches(node) && !Rect().also(node::getBoundsInScreen).isEmpty) return node
            for (index in 0 until node.childCount) {
                val found = find(node.getChild(index))
                if (found != null) return found
            }
            return null
        }
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val deadline = SystemClock.uptimeMillis() + 5_000
        do {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) automation.clearCache()
            val match = automation.windows.asSequence()
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .firstNotNullOfOrNull { find(it.root) } ?: find(automation.rootInActiveWindow)
            if (match != null) return match
            SystemClock.sleep(80)
        } while (SystemClock.uptimeMillis() < deadline)
        error("No visible accessibility node for $description")
    }

    private fun awaitKeyboard(scenario: FragmentScenario<InlineTaskCommentsDemoFragment>) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        do {
            var visible = false
            scenario.onFragment { fragment ->
                visible = ViewCompat.getRootWindowInsets(fragment.requireView())
                    ?.isVisible(WindowInsetsCompat.Type.ime()) == true
            }
            if (visible) return
            SystemClock.sleep(80)
        } while (SystemClock.uptimeMillis() < deadline)
        error("The keyboard did not open for the inline reply")
    }

    private fun awaitReplyLayout(scenario: FragmentScenario<InlineTaskCommentsDemoFragment>) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        val toolbar = Rect()
        val editor = Rect()
        var statusBottom = 0
        var keyboardTop = 0
        do {
            scenario.onFragment { fragment ->
                val root = fragment.requireView()
                val decor = fragment.requireActivity().window.decorView
                val insets = requireNotNull(ViewCompat.getRootWindowInsets(root))
                statusBottom = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
                keyboardTop = decor.height - insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            }
            awaitLabel("Задача: $TASK").getBoundsInScreen(toolbar)
            awaitNode("focused comment composer") { it.isEditable && it.isFocused }
                .getBoundsInScreen(editor)
            val maximumGap = (toolbar.height() * 1.25f).toInt()
            if (toolbar.top >= statusBottom && keyboardTop - editor.bottom in 0..maximumGap) return
            SystemClock.sleep(80)
        } while (SystemClock.uptimeMillis() < deadline)
        error("Reply layout overlaps system insets. Toolbar=$toolbar, status=$statusBottom, editor=$editor, keyboard=$keyboardTop")
    }

    private fun capture(fileName: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        // The bundled Inter font is loaded asynchronously.
        SystemClock.sleep(500)
        instrumentation.waitForIdleSync()
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(instrumentation.targetContext.filesDir, fileName).outputStream().use { output ->
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
        } finally {
            screenshot.recycle()
        }
    }
}

class InlineTaskCommentsDemoFragment : Fragment() {
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val context = requireContext()
        val window = requireActivity().window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Keep the Activity stationary; Compose consumes the IME inset once in the root.
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        val background = ContextCompat.getColor(context, CoreR.color.background_primary)
        val useDarkSystemIcons = ColorUtils.calculateLuminance(background) > 0.5
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = useDarkSystemIcons
            isAppearanceLightNavigationBars = useDarkSystemIcons
        }
        return ComposeView(context).apply {
            setContent { TaskWithInlineComments() }
        }
    }
}

private const val TASK = DiscussionsFixture.taskTitle
private const val PROJECT = "Фитнес-клуб"

private data class Person(val name: String, val initials: String, val tint: Int)

private data class DemoComment(
    val author: Person,
    val time: String,
    val body: String,
    val mention: IntRange? = null
)

private val people = DiscussionsFixture.participants.associate { member ->
    val name = requireNotNull(member.name)
    val tint = when (member.identity) {
        DiscussionsFixture.account -> CoreR.color.palette_very_light_blue
        "anna" -> CoreR.color.palette_very_light_teal
        else -> CoreR.color.palette_very_light_orange
    }
    member.identity to Person(name, name.split(' ').joinToString("") { it.take(1) }, tint)
}
private val ilya = people.getValue(DiscussionsFixture.account)
private val anna = people.getValue("anna")
private val demoTime = DateTimeFormatter.ofPattern("'Сегодня,' HH:mm", Locale.forLanguageTag("ru-RU"))
private val comments = DiscussionsFixture.taskMessages.map { message ->
    val content = requireNotNull(message.content)
    DemoComment(
        author = people.getValue(message.creator),
        time = demoTime.format(Instant.ofEpochSecond(message.createdAt).atZone(ZoneId.systemDefault())),
        body = content.text,
        mention = content.marks.firstOrNull { it.type == Block.Content.Text.Mark.Type.MENTION }?.range
    )
}

@Composable
private fun TaskWithInlineComments() {
    val ink = colorResource(CoreR.color.text_primary)
    var thread by remember { mutableStateOf(comments) }
    var draft by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<DemoComment?>(null) }
    var longCommentExpanded by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val composerFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val selectedComment = replyTo
    val clearReply = {
        focusManager.clearFocus()
        keyboard?.hide()
        replyTo = null
    }
    val send = {
        val body = draft.trim()
        val recipient = replyTo?.author?.name
        val reply = if (recipient == null) body else "$recipient, $body"
        thread = thread + DemoComment(ilya, "Только что", reply)
        draft = ""
        if (replyTo != null) clearReply()
    }

    LaunchedEffect(selectedComment) {
        if (selectedComment != null) {
            composerFocus.requestFocus()
            keyboard?.show()
        }
    }
    LaunchedEffect(selectedComment, scroll.maxValue) {
        if (selectedComment != null) scroll.scrollTo(scroll.maxValue)
    }

    Column(
        Modifier.fillMaxSize()
            .background(colorResource(CoreR.color.background_primary))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        AndroidView(
            factory = { context ->
                ObjectTopToolbar(context).apply {
                    title.text = "Обмеры раздевалок"
                    title.contentDescription = "Задача: $TASK"
                    status.setImageResource(CoreR.drawable.ic_synced_8)
                    back.contentDescription = "Назад"
                    menu.contentDescription = "Меню объекта"
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp).height(44.dp)
        )

        Column(
            Modifier.fillMaxWidth()
                .weight(1f, fill = selectedComment != null)
                .verticalScroll(scroll)
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Image(
                    painterResource(CoreR.drawable.ic_todo_title_checkbox),
                    contentDescription = "Задача не выполнена",
                    modifier = Modifier.padding(top = 3.dp).size(28.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(TASK, style = HeadlineTitle, color = ink)
            }
            Spacer(Modifier.height(12.dp))

            TaskProperty("Проект", CoreR.drawable.ic_relation_format_object_small) {
                Text(PROJECT, style = BodyCalloutRegular, color = ink)
            }
            TaskProperty("Статус", CoreR.drawable.ic_relation_format_status_small) {
                Text(
                    "В работе",
                    modifier = Modifier
                        .background(
                            colorResource(CoreR.color.palette_very_light_orange),
                            RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    style = Caption1Medium,
                    color = ink
                )
            }
            TaskProperty("Ответственная", CoreR.drawable.ic_layout_profile) {
                PersonAvatar(anna, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(anna.name, style = BodyCalloutRegular, color = ink)
            }
            TaskProperty("Срок", CoreR.drawable.ic_relation_format_date_small) {
                Text("14 января", style = BodyCalloutRegular, color = ink)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Сверить размеры ниш и проходов в раздевалках. Обновить обмерный план.",
                style = BodyRegular,
                color = ink
            )
            Spacer(Modifier.height(17.dp))
            HorizontalDivider(color = colorResource(CoreR.color.shape_secondary))
            Spacer(Modifier.height(14.dp))
            Text("Комментарии", style = HeadlineSubheading, color = ink)
            Spacer(Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                thread.forEach { comment ->
                    val canExpand = comment.body == DiscussionsFixture.threadReply
                    InlineComment(
                        comment = comment,
                        expanded = !canExpand || longCommentExpanded,
                        toggleBody = if (canExpand) {
                            { longCommentExpanded = !longCommentExpanded }
                        } else null,
                        onReply = { replyTo = comment }
                    )
                }
            }
            if (selectedComment == null) {
                Spacer(Modifier.height(12.dp))
                CommentComposer(
                    draft = draft,
                    onDraftChange = { draft = it },
                    focusRequester = composerFocus,
                    onSend = send
                )
            }
        }
        if (selectedComment != null) {
            HorizontalDivider(color = colorResource(CoreR.color.shape_secondary))
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                ReplyTarget(selectedComment, onClear = clearReply)
                CommentComposer(
                    draft = draft,
                    onDraftChange = { draft = it },
                    focusRequester = composerFocus,
                    onSend = send,
                    placeholder = "Написать ответ…"
                )
            }
        }
    }
}

@Composable
private fun TaskProperty(label: String, icon: Int, value: @Composable () -> Unit) {
    val muted = colorResource(CoreR.color.text_secondary)
    Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.width(148.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(16.dp), tint = muted)
            Spacer(Modifier.width(8.dp))
            Text(label, style = Caption1Regular, color = muted)
        }
        value()
    }
}

@Composable
private fun InlineComment(
    comment: DemoComment,
    expanded: Boolean,
    toggleBody: (() -> Unit)?,
    onReply: () -> Unit
) {
    val ink = colorResource(CoreR.color.text_primary)
    val muted = colorResource(CoreR.color.text_secondary)
    Row(Modifier.fillMaxWidth()) {
        PersonAvatar(comment.author)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(comment.author.name, style = BodyCalloutMedium, color = ink)
                Spacer(Modifier.width(9.dp))
                Text(comment.time, style = Caption1Regular, color = muted)
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier.size(34.dp, 24.dp)
                        .clip(RoundedCornerShape(5.dp)).clickable(onClick = onReply),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painterResource(CoreR.drawable.ic_dropdown_menu_reply),
                        contentDescription = "Ответить: " + comment.author.name,
                        modifier = Modifier.size(16.dp),
                        tint = muted
                    )
                }
            }
            val accent = colorResource(CoreR.color.control_accent)
            val body = buildAnnotatedString {
                append(comment.body)
                comment.mention?.let { addStyle(SpanStyle(color = accent), it.first, it.last) }
            }
            Text(
                body,
                style = BodyCalloutRegular,
                color = ink,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis
            )
            if (toggleBody != null) {
                Text(
                    if (expanded) "Свернуть" else "Читать дальше",
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = toggleBody)
                        .padding(vertical = 3.dp),
                    style = Caption1Medium,
                    color = muted
                )
            }
        }
    }
}

@Composable
private fun ReplyTarget(comment: DemoComment, onClear: () -> Unit) {
    val muted = colorResource(CoreR.color.text_secondary)
    val ink = colorResource(CoreR.color.text_primary)
    Row(
        Modifier.fillMaxWidth().padding(start = 42.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Ответ на комментарий", style = Caption1Regular, color = muted)
            Text(comment.author.name, style = Caption1Medium, color = ink)
            Text(
                comment.body,
                style = Caption1Regular,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            painterResource(DiscussionR.drawable.ic_chat_close_chat_box_reply),
            contentDescription = "Отменить ответ",
            modifier = Modifier.clip(CircleShape).clickable(onClick = onClear).size(24.dp),
            tint = muted
        )
    }
}

@Composable
private fun CommentComposer(
    draft: String,
    onDraftChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onSend: () -> Unit,
    placeholder: String = "Написать комментарий…"
) {
    val ink = colorResource(CoreR.color.text_primary)
    val muted = colorResource(CoreR.color.text_secondary)
    Row(verticalAlignment = Alignment.CenterVertically) {
        PersonAvatar(ilya)
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = draft,
            onValueChange = onDraftChange,
            textStyle = BodyCalloutRegular.copy(color = ink),
            cursorBrush = SolidColor(ink),
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
            maxLines = 4,
            decorationBox = { input ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp)
                        .background(
                            colorResource(CoreR.color.shape_transparent_secondary),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(start = 12.dp, end = 7.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f)) {
                        if (draft.isEmpty()) {
                            Text(placeholder, style = BodyCalloutRegular, color = muted)
                        }
                        input()
                    }
                    Spacer(Modifier.width(6.dp))
                    Image(
                        painterResource(DiscussionR.drawable.ic_send_message),
                        contentDescription = "Отправить комментарий",
                        modifier = Modifier.size(28.dp).alpha(if (draft.isBlank()) .24f else 1f)
                            .clip(CircleShape).clickable(enabled = draft.isNotBlank(), onClick = onSend)
                    )
                }
            }
        )
    }
}

@Composable
private fun PersonAvatar(person: Person, modifier: Modifier = Modifier.size(32.dp)) {
    Box(modifier.background(colorResource(person.tint), CircleShape), contentAlignment = Alignment.Center) {
        Text(person.initials, style = Caption2Semibold, color = colorResource(CoreR.color.text_primary))
    }
}
