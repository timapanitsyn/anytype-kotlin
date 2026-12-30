package com.anytypeio.anytype.ui.discussions

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Divider
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.anytypeio.anytype.core_models.Block
import com.anytypeio.anytype.core_models.chats.Chat
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anytypeio.anytype.R
import com.anytypeio.anytype.core_ui.views.BodyCalloutRegular
import com.anytypeio.anytype.core_ui.views.Caption1Medium
import com.anytypeio.anytype.core_ui.views.Caption1Regular
import com.anytypeio.anytype.core_ui.views.Title1
import com.anytypeio.anytype.core_ui.widgets.ListWidgetObjectIcon
import java.text.DateFormat
import java.util.Date
import com.anytypeio.anytype.core_ui.R as CoreR
import com.anytypeio.anytype.feature_discussions.R as DiscussionR

@Composable
internal fun SpaceDiscussionsScreen(vm: SpaceDiscussionsViewModel, onBack: () -> Unit,
    onSource: (DiscussionsEntry) -> Unit, onMessage: (DiscussionsEntry) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    var filterMenu by remember { mutableStateOf(false) }
    val inboxListState = rememberLazyListState()
    val sentListState = rememberLazyListState()
    val allListState = rememberLazyListState()
    val listState = when (state.tab) {
        DiscussionsTab.INBOX -> inboxListState
        DiscussionsTab.SENT -> sentListState
        DiscussionsTab.ALL -> allListState
    }
    val filtered = remember(state.entries, state.tab, state.unreadOnly, state.query, state.replyKey) { state.filtered }
    val groups = remember(filtered) { filtered.groupBy { it.source.chat }.values.toList() }
    val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current
    val composerVisible = state.canReply && state.replyKey != null && filtered.any { it.key == state.replyKey }
    BackHandler(enabled = composerVisible) {
        // Android normally delivers the first Back to the IME. If the event reaches us while
        // the IME is visible, hide it without discarding the draft.
        if (ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.ime()) == true) {
            keyboard?.hide()
        } else {
            vm.cancelReply()
        }
    }
    Column(Modifier.fillMaxSize().background(colorResource(CoreR.color.background_primary))
        .statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Tool(CoreR.drawable.ic_back, stringResource(R.string.discussions_feed_back), onBack)
            Text(stringResource(R.string.discussions_feed_title), style = Title1,
                color = colorResource(CoreR.color.text_primary), maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
            Tool(R.drawable.ic_discussions_search, stringResource(R.string.discussions_feed_search), vm::toggleSearch, state.searching)
            if (state.tab == DiscussionsTab.INBOX) {
                Box {
                    Tool(R.drawable.ic_discussions_filter, stringResource(R.string.discussions_feed_filter), { filterMenu = true }, state.unreadOnly)
                    MaterialTheme(colors = MaterialTheme.colors.copy(surface = colorResource(CoreR.color.background_secondary))) {
                        DropdownMenu(expanded = filterMenu, onDismissRequest = { filterMenu = false }) {
                            DropdownMenuItem(onClick = { vm.filter(true); filterMenu = false },
                                modifier = Modifier.semantics { selected = state.unreadOnly }) {
                                FilterChoice(stringResource(R.string.discussions_feed_unread), state.unreadOnly)
                            }
                            DropdownMenuItem(onClick = { vm.filter(false); filterMenu = false },
                                modifier = Modifier.semantics { selected = !state.unreadOnly }) {
                                FilterChoice(stringResource(R.string.discussions_feed_all_incoming), !state.unreadOnly)
                            }
                        }
                    }
                }
                IconButton(onClick = vm::markAll, modifier = Modifier.size(48.dp),
                    enabled = !state.loading && !state.failed && state.unreadCount > 0) {
                    Icon(painterResource(R.drawable.ic_discussions_double_check), stringResource(R.string.discussions_feed_mark_all),
                        Modifier.size(24.dp), tint = colorResource(if (state.loading || state.failed || state.unreadCount == 0) CoreR.color.glyph_inactive else CoreR.color.text_primary))
                }
            }
        }
        DiscussionsTabs(state.tab, state.unreadCount, vm::tab)
        if (state.searching) {
            val focus = remember { FocusRequester() }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).heightIn(min = 48.dp)
                .background(colorResource(CoreR.color.background_secondary), CircleShape).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_discussions_search), null, Modifier.size(18.dp), colorResource(CoreR.color.glyph_active))
                Spacer(Modifier.width(8.dp))
                BasicTextField(state.query, vm::query, modifier = Modifier.weight(1f).focusRequester(focus), singleLine = true,
                    textStyle = BodyCalloutRegular.copy(color = colorResource(CoreR.color.text_primary)),
                    cursorBrush = SolidColor(colorResource(CoreR.color.control_accent)), decorationBox = { field ->
                        if (state.query.isEmpty()) Text(stringResource(R.string.discussions_feed_search_hint),
                            style = BodyCalloutRegular, color = colorResource(CoreR.color.text_secondary))
                        field()
                    })
                IconButton(onClick = { vm.query("") }, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_discussions_close), stringResource(R.string.discussions_feed_close),
                        Modifier.size(20.dp), colorResource(CoreR.color.glyph_active))
                }
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
        if (groups.isEmpty() && !state.loading && !state.failed) {
            val empty = when {
                state.query.isNotBlank() || state.tab != DiscussionsTab.INBOX -> R.string.discussions_feed_empty
                state.unreadOnly -> R.string.discussions_feed_unread_empty
                else -> R.string.discussions_feed_inbox_empty
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(stringResource(empty), style = BodyCalloutRegular, color = colorResource(CoreR.color.text_secondary))
            }
        } else {
            LazyColumn(state = listState, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 4.dp)) {
                // At the top, anchor the existing inset instead of the first source, which can move
                // down as history arrives. Once scrolled, Compose anchors the visible entry by key.
                item(key = "feed-start") { Spacer(Modifier.height(4.dp)) }
                groups.forEachIndexed { index, entries ->
                    val entry = entries.first()
                    val chat = entry.source.chat
                    val expanded = chat in state.expanded || state.query.isNotBlank()
                    item(key = "source:$chat") {
                        Column {
                            DiscussionSourceHeader(entry, state.query) { onSource(entry) }
                            Divider(color = colorResource(CoreR.color.shape_tertiary))
                        }
                    }
                    val visible = if (expanded) entries else listOf(entries.find { it.key == state.replyKey } ?: entry)
                    val hasDisclosure = entries.size > 1 && state.query.isBlank()
                    val hasFollowingGroup = index < groups.lastIndex
                    itemsIndexed(visible, key = { _, message -> "message:${message.key}" }) { messageIndex, message ->
                        Column {
                            val bottomPadding = when {
                                hasDisclosure && messageIndex == visible.lastIndex -> 0.dp
                                state.canReply && state.replyKey == message.key -> 0.dp
                                entries.size == 1 && hasFollowingGroup &&
                                    state.canReply -> 7.dp
                                else -> 10.dp
                            }
                            DiscussionFeedEntry(message, state, vm, onMessage, bottomPadding)
                            if (messageIndex < visible.lastIndex) {
                                Divider(color = colorResource(CoreR.color.shape_tertiary))
                            }
                        }
                    }
                    if (hasDisclosure) {
                        item(key = "footer:$chat") {
                            val opticalInset = when {
                                !state.canReply -> 0.dp
                                state.replyKey == visible.last().key -> 5.dp
                                else -> 7.dp
                            }
                            Row(Modifier.fillMaxWidth().height(32.dp).clickable { vm.expand(chat) }
                                .padding(bottom = opticalInset),
                                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                val hidden = entries.size - 1
                                Text(if (expanded) stringResource(R.string.discussions_feed_collapse) else
                                    pluralStringResource(R.plurals.discussions_feed_more, hidden, hidden), style = Caption1Regular,
                                    color = colorResource(CoreR.color.text_secondary))
                                Icon(painterResource(if (expanded) R.drawable.ic_discussions_up else R.drawable.ic_discussions_down),
                                    null, Modifier.size(16.dp), colorResource(CoreR.color.glyph_active))
                            }
                        }
                    }
                    if (hasFollowingGroup) {
                        item(key = "separator:$chat") {
                            Divider(color = colorResource(CoreR.color.shape_secondary))
                        }
                    }
                }
                if (state.loading) item { Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = colorResource(CoreR.color.control_accent), strokeWidth = 2.dp)
                } }
                if (state.failed) item { Text(stringResource(R.string.discussions_feed_retry), style = BodyCalloutRegular,
                    color = colorResource(CoreR.color.control_accent), modifier = Modifier.fillMaxWidth().clickable { vm.refresh() }.padding(16.dp)) }
            }
        }
        if (state.sendFailed) Text(stringResource(R.string.discussions_feed_send_error), style = Caption1Regular,
            color = colorResource(CoreR.color.text_secondary), modifier = Modifier.padding(12.dp))
    }
}

@Composable
private fun DiscussionsTabs(selectedTab: DiscussionsTab, unreadCount: Int, onTabSelected: (DiscussionsTab) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup().horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DiscussionsTab.entries.forEach { tab ->
            val name = stringResource(when (tab) {
                DiscussionsTab.INBOX -> R.string.discussions_feed_inbox
                DiscussionsTab.SENT -> R.string.discussions_feed_sent
                DiscussionsTab.ALL -> R.string.discussions_feed_all
            })
            val isInbox = tab == DiscussionsTab.INBOX
            val inboxHint = if (isInbox) {
                val hint = stringResource(R.string.discussions_feed_inbox_hint)
                Modifier.semantics { stateDescription = hint }
            } else Modifier
            val selected = tab == selectedTab
            Box(
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onTabSelected(tab) })
                    .then(inboxHint).padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isInbox && unreadCount > 0) "$name ($unreadCount)" else name,
                    style = Title1,
                    maxLines = 1,
                    color = colorResource(if (selected) CoreR.color.text_primary else CoreR.color.text_secondary)
                )
            }
        }
    }
}

@Composable
private fun DiscussionSourceHeader(entry: DiscussionsEntry, query: String, onClick: () -> Unit) {
    val title = entry.source.owner.name.orEmpty().ifEmpty { stringResource(R.string.discussions_feed_untitled) }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
            .semantics { heading() }.padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ListWidgetObjectIcon(icon = entry.source.icon, modifier = Modifier.size(22.dp), iconSize = 22.dp)
        Text(
            text = HighlightedText(title, query),
            style = Title1,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = colorResource(CoreR.color.text_primary),
            modifier = Modifier.weight(1f)
        )
        Icon(painterResource(R.drawable.ic_discussions_chevron), null, modifier = Modifier.size(18.dp),
            tint = colorResource(CoreR.color.glyph_active))
    }
}

@Composable
private fun DiscussionFeedEntry(entry: DiscussionsEntry, state: DiscussionsState, vm: SpaceDiscussionsViewModel,
    onMessage: (DiscussionsEntry) -> Unit, bottomPadding: Dp) {
    val isComposing = state.canReply && state.replyKey == entry.key
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = bottomPadding, start = 10.dp, end = 10.dp)) {
        Row {
            ListWidgetObjectIcon(icon = entry.avatar, modifier = Modifier.size(30.dp), iconSize = 30.dp)
            Spacer(Modifier.width(9.dp))
            DiscussionFeedMessage(entry, state.query, onMark = { vm.mark(entry, !entry.unread) },
                onMessage = { onMessage(entry) }, onReply = { vm.reply(entry) },
                showReply = state.canReply && !isComposing, modifier = Modifier.weight(1f))
        }
        if (isComposing) QuickReply(entry, state, vm, onQuoteClicked = { onMessage(entry) })
    }
}

@Composable
private fun DiscussionFeedMessage(
    entry: DiscussionsEntry,
    query: String,
    onMark: () -> Unit,
    onMessage: () -> Unit,
    onReply: () -> Unit,
    showReply: Boolean,
    modifier: Modifier
) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(HighlightedText(entry.displayAuthor(), query), style = Caption1Medium, color = colorResource(CoreR.color.text_primary),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(remember(entry.message.createdAt) { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(entry.message.createdAt * 1000)) }, style = Caption1Regular, color = colorResource(CoreR.color.text_secondary))
            if (entry.incoming) {
                Spacer(Modifier.width(4.dp))
                Icon(painterResource(if (entry.unread) R.drawable.ic_discussions_unread else R.drawable.ic_discussions_check),
                    stringResource(if (entry.unread) R.string.discussions_feed_mark_read else R.string.discussions_feed_mark_unread),
                    Modifier.size(24.dp).clickable(onClick = onMark), tint = colorResource(
                        if (entry.unread) CoreR.color.control_accent else CoreR.color.glyph_active))
            }
        }
        entry.quoted?.let { Text(it, style = Caption1Regular, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = colorResource(CoreR.color.text_secondary), modifier = Modifier.padding(top = 3.dp).clickable(onClick = onMessage)) }
        val body = entry.text.ifBlank { entry.attachmentSummary() }
        Text(HighlightedText(body, query, if (entry.text.isBlank()) emptyList() else mentionRanges(entry.message)), style = BodyCalloutRegular,
            color = colorResource(CoreR.color.text_primary), modifier = Modifier.fillMaxWidth().clickable(onClick = onMessage).padding(vertical = 4.dp))
        if (entry.text.isNotBlank() && entry.attachmentNames.isNotEmpty()) Text(
            HighlightedText(entry.attachmentSummary(), query),
            style = Caption1Regular, color = colorResource(CoreR.color.text_secondary), modifier = Modifier.clickable(onClick = onMessage))
        if (showReply) {
            Box(Modifier.fillMaxWidth().padding(top = 5.dp).height(38.dp), contentAlignment = Alignment.CenterStart) {
                Text(stringResource(R.string.discussions_feed_reply), style = Caption1Regular,
                    color = colorResource(CoreR.color.text_secondary), modifier = Modifier.height(28.dp)
                        .background(colorResource(CoreR.color.background_secondary), CircleShape).clickable(onClick = onReply)
                        .padding(horizontal = 12.dp, vertical = 5.dp))
            }
        }
    }
}

@Composable
private fun QuickReply(entry: DiscussionsEntry, state: DiscussionsState, vm: SpaceDiscussionsViewModel, onQuoteClicked: () -> Unit) {
    val focus = remember { FocusRequester() }
    val attached = state.replyToMessageId != null
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (attached) QuickReplyQuote(entry, onQuoteClicked, vm::detachReply, enabled = !state.sending)
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .border(1.dp, colorResource(CoreR.color.shape_primary), RoundedCornerShape(24.dp)).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(state.draft, vm::draft, modifier = Modifier.weight(1f).focusRequester(focus).padding(vertical = 11.dp),
                minLines = 1, maxLines = 4, enabled = !state.sending,
                textStyle = BodyCalloutRegular.copy(color = colorResource(CoreR.color.text_primary)),
                cursorBrush = SolidColor(colorResource(CoreR.color.control_accent)),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), decorationBox = { field ->
                    if (state.draft.isEmpty()) Text(
                        stringResource(if (attached) R.string.discussions_feed_reply_hint else R.string.discussions_feed_comment_hint),
                        style = BodyCalloutRegular, color = colorResource(CoreR.color.text_secondary)
                    )
                    field()
                })
            IconButton(onClick = vm::send, modifier = Modifier.size(48.dp).align(Alignment.Bottom),
                enabled = state.draft.isNotBlank() && !state.sending) {
                Image(painterResource(DiscussionR.drawable.ic_send_message), stringResource(R.string.discussions_feed_send),
                    Modifier.size(32.dp), alpha = if (state.draft.isNotBlank() && !state.sending) 1f else 0.4f)
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun QuickReplyQuote(entry: DiscussionsEntry, onQuoteClicked: () -> Unit, onDetach: () -> Unit, enabled: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).clickable(
                enabled = enabled,
                onClickLabel = stringResource(R.string.discussions_feed_open_quote),
                role = Role.Button,
                onClick = onQuoteClicked
            ).padding(end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(2.dp).height(32.dp).clip(CircleShape).background(colorResource(CoreR.color.control_accent)))
            Column {
                Text(entry.displayAuthor(), style = Caption1Medium, color = colorResource(CoreR.color.text_primary),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(entry.text.ifBlank { entry.attachmentSummary() }, style = Caption1Regular,
                    color = colorResource(CoreR.color.text_secondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconButton(onClick = onDetach, modifier = Modifier.size(48.dp), enabled = enabled) {
            Icon(painterResource(R.drawable.ic_discussions_close), stringResource(R.string.discussions_feed_detach_quote),
                Modifier.size(18.dp), tint = colorResource(if (enabled) CoreR.color.glyph_active else CoreR.color.glyph_inactive))
        }
    }
}

@Composable
private fun DiscussionsEntry.displayAuthor(): String = if (mine) stringResource(R.string.discussions_feed_you)
    else author.ifEmpty { stringResource(R.string.discussions_feed_unknown) }

@Composable
private fun DiscussionsEntry.attachmentSummary(): String = attachmentNames.filter(String::isNotBlank).joinToString()
    .ifBlank { stringResource(R.string.discussions_feed_attachment) }

private fun mentionRanges(message: Chat.Message): List<IntRange> {
    val content = message.content
    if (!content?.text.isNullOrBlank()) return content?.marks.orEmpty()
        .filter { it.type == Block.Content.Text.Mark.Type.MENTION }.map { it.range }
    var offset = 0
    return buildList {
        message.blocks.filterIsInstance<Chat.Message.MessageBlock.Text>().forEach { block ->
            addAll(block.marks.filter { it.type == Block.Content.Text.Mark.Type.MENTION }.map {
                (it.range.first + offset)..(it.range.last + offset)
            })
            offset += block.text.length + 1
        }
    }
}

@Composable
private fun HighlightedText(text: String, query: String, mentions: List<IntRange> = emptyList()): AnnotatedString {
    val accent = colorResource(CoreR.color.control_accent)
    val highlight = colorResource(CoreR.color.palette_light_ice)
    return remember(text, query, mentions, accent, highlight) {
        buildAnnotatedString {
            append(text)
            mentions.forEach { range ->
                val start = range.first.coerceIn(0, text.length)
                val end = range.last.coerceIn(start, text.length)
                if (end > start) addStyle(SpanStyle(color = accent), start, end)
            }
            val needle = query.trim()
            if (needle.isNotEmpty()) {
                var index = text.indexOf(needle, ignoreCase = true)
                while (index >= 0) {
                    val end = index + needle.length
                    addStyle(SpanStyle(background = highlight), index, end)
                    index = text.indexOf(needle, startIndex = end, ignoreCase = true)
                }
            }
        }
    }
}

@Composable
private fun FilterChoice(label: String, selected: Boolean) {
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        if (selected) Icon(painterResource(R.drawable.ic_discussions_check), null,
            Modifier.size(20.dp), colorResource(CoreR.color.control_accent))
    }
    Spacer(Modifier.width(8.dp))
    Text(label, style = BodyCalloutRegular, color = colorResource(CoreR.color.text_primary))
}

@Composable
private fun Tool(icon: Int, label: String, onClick: () -> Unit, active: Boolean = false) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(painterResource(icon), label, Modifier.size(22.dp), colorResource(if (active) CoreR.color.control_accent else CoreR.color.glyph_active))
    }
}
