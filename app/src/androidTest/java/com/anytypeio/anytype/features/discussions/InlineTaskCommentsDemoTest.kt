package com.anytypeio.anytype.features.discussions

import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anytypeio.anytype.R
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
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Design fixture for an inline section in the Android task editor. */
@RunWith(AndroidJUnit4::class)
class InlineTaskCommentsDemoTest {
    @Test
    fun captureInlineTaskComments() {
        val scenario = launchFragmentInContainer<InlineTaskCommentsDemoFragment>(
            themeResId = R.style.AppTheme
        )
        try {
            capture("inline-task-comments.png")
            scenario.onFragment { it.longCommentExpanded = true }
            capture("inline-task-comments-expanded.png")
        } finally {
            scenario.close()
        }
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
    internal var longCommentExpanded by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val context = requireContext()
        val window = requireActivity().window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val background = ContextCompat.getColor(context, CoreR.color.background_primary)
        val useDarkSystemIcons = ColorUtils.calculateLuminance(background) > 0.5
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = useDarkSystemIcons
            isAppearanceLightNavigationBars = useDarkSystemIcons
        }
        return ComposeView(context).apply {
            setContent {
                TaskWithInlineComments(
                    longCommentExpanded = longCommentExpanded,
                    toggleLongComment = { longCommentExpanded = !longCommentExpanded }
                )
            }
        }
    }
}

private const val TASK = "Уточнить обмеры раздевалок"
private const val PROJECT = "Фитнес-клуб"

private data class Person(val name: String, val initials: String, val tint: Int)

private data class DemoComment(val author: Person, val time: String, val body: String)

private val maria = Person("Мария Котова", "МК", CoreR.color.palette_very_light_orange)
private val ilya = Person("Илья Серов", "ИС", CoreR.color.palette_very_light_blue)
private val anna = Person("Анна Волкова", "АВ", CoreR.color.palette_very_light_teal)

private val comments = listOf(
    DemoComment(
        maria,
        "Сегодня, 10:42",
        "В женской раздевалке перепроверила нишу у входа — чистый размер 1240 мм."
    ),
    DemoComment(
        ilya,
        "Сегодня, 11:08",
        "Спасибо. Тогда шкафчики оставляем в два ряда. Проверь ещё глубину ниши у душевых, чтобы заложить проход."
    ),
    DemoComment(
        anna,
        "Сегодня, 11:26",
        "Завтра утром буду на объекте. Сниму глубину ниши у душевых и размеры между стенами после плитки. " +
            "Если замеры разойдутся с планом, отмечу это на поэтажке и приложу фото."
    )
)

@Composable
private fun TaskWithInlineComments(longCommentExpanded: Boolean, toggleLongComment: () -> Unit) {
    val ink = colorResource(CoreR.color.text_primary)
    var thread by remember { mutableStateOf(comments) }
    var draft by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<Person?>(null) }
    val composerFocus = remember { FocusRequester() }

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
                    title.text = TASK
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
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp)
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
            Spacer(Modifier.height(17.dp))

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
            Spacer(Modifier.height(20.dp))
            Text(
                "Сверить фактические размеры ниш и проходов в обеих раздевалках. " +
                    "Обновить обмерный план перед расстановкой шкафчиков.",
                style = BodyRegular,
                color = ink
            )
            Spacer(Modifier.height(24.dp))
            HorizontalDivider(color = colorResource(CoreR.color.shape_secondary))
            Spacer(Modifier.height(17.dp))
            Text("Комментарии", style = HeadlineSubheading, color = ink)
            Spacer(Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                thread.forEachIndexed { index, comment ->
                    InlineComment(
                        comment = comment,
                        expanded = index != comments.lastIndex || longCommentExpanded,
                        toggleBody = toggleLongComment.takeIf { index == comments.lastIndex },
                        onReply = {
                            replyTo = comment.author
                            composerFocus.requestFocus()
                        }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            CommentComposer(
                draft = draft,
                onDraftChange = { draft = it },
                replyTo = replyTo,
                clearReply = { replyTo = null },
                focusRequester = composerFocus,
                onSend = {
                    val body = draft.trim()
                    val recipient = replyTo
                    val reply = if (recipient == null) body else recipient.name + ", " + body
                    thread = thread + DemoComment(ilya, "Только что", reply)
                    draft = ""
                    replyTo = null
                }
            )
        }
    }
}

@Composable
private fun TaskProperty(label: String, icon: Int, value: @Composable () -> Unit) {
    val muted = colorResource(CoreR.color.text_secondary)
    Row(Modifier.fillMaxWidth().heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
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
            Text(
                comment.body,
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
private fun CommentComposer(
    draft: String,
    onDraftChange: (String) -> Unit,
    replyTo: Person?,
    clearReply: () -> Unit,
    focusRequester: FocusRequester,
    onSend: () -> Unit
) {
    val ink = colorResource(CoreR.color.text_primary)
    val muted = colorResource(CoreR.color.text_secondary)
    if (replyTo != null) {
        Row(
            Modifier.fillMaxWidth().padding(start = 42.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Ответ для " + replyTo.name,
                modifier = Modifier.weight(1f),
                style = Caption1Medium,
                color = muted
            )
            Icon(
                painterResource(DiscussionR.drawable.ic_chat_close_chat_box_reply),
                contentDescription = "Отменить ответ",
                modifier = Modifier.clip(CircleShape).clickable(onClick = clearReply).size(24.dp),
                tint = muted
            )
        }
    }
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
                            Text("Написать комментарий…", style = BodyCalloutRegular, color = muted)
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
